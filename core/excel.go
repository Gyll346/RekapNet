package core

import (
	"bytes"
	"database/sql"
	"fmt"
	"math"
	"regexp"
	"strconv"
	"strings"
	"time"

	"github.com/xuri/excelize/v2"
)

var (
	digitsRe   = regexp.MustCompile(`\d+`)
	sumOnlyRe  = regexp.MustCompile(`^=?\s*\d+(?:\s*\+\s*\d+)*\s*$`)
	multiSpace = regexp.MustCompile(`\s+`)
)

// ImportSummary reports imported totals after reading Tagihan wifi.xlsx (2026 only).
type ImportSummary struct {
	Customers      int   `json:"customers"`
	MonthlyBills   int   `json:"monthlyBills"`
	MonthlyTotal   int64 `json:"monthlyTotal"`
	VoucherAgents  int   `json:"voucherAgents"`
	VoucherEntries int   `json:"voucherEntries"`
	VoucherTotal   int64 `json:"voucherTotal"`
	ExpenseEntries int   `json:"expenseEntries"`
	ExpenseTotal   int64 `json:"expenseTotal"`
	MonthNotes     int   `json:"monthNotes"`
}

func normalizeSheetName(s string) string {
	return strings.ToUpper(strings.TrimSpace(multiSpace.ReplaceAllString(s, " ")))
}

func voucherSheetMonth2026(sheetName string) (int, bool) {
	switch normalizeSheetName(sheetName) {
	case "JANUARI 2026":
		return 1, true
	case "FEBRUARI 2026", "FEBRUARY 2026":
		return 2, true
	case "MARET 2026":
		return 3, true
	case "APRIL", "APRIL 2026":
		return 4, true
	case "MEI", "MEI 2026":
		return 5, true
	case "JUNI 2026":
		return 6, true
	case "JULI 2026":
		return 7, true
	case "AGUSTUS 2026":
		return 8, true
	case "SEPTEMBER 2026":
		return 9, true
	case "OKTOBER 2026":
		return 10, true
	case "NOPEMBER 2026", "NOVEMBER 2026":
		return 11, true
	case "DESEMBER 2026":
		return 12, true
	default:
		return 0, false
	}
}

func parseMoney(s string) int64 {
	s = strings.TrimSpace(s)
	if s == "" {
		return 0
	}
	if v, err := strconv.ParseFloat(strings.ReplaceAll(s, ",", ""), 64); err == nil {
		return int64(math.Round(v))
	}
	// Fallback: strip currency symbols and separators (Rp250,000 or Rp250.000)
	cleaned := strings.ReplaceAll(s, "Rp", "")
	cleaned = strings.ReplaceAll(cleaned, "rp", "")
	cleaned = strings.ReplaceAll(cleaned, " ", "")
	if strings.Contains(cleaned, ",") && strings.Contains(cleaned, ".") {
		if strings.LastIndex(cleaned, ".") > strings.LastIndex(cleaned, ",") {
			cleaned = strings.ReplaceAll(cleaned, ",", "")
		} else {
			cleaned = strings.ReplaceAll(cleaned, ".", "")
			cleaned = strings.ReplaceAll(cleaned, ",", ".")
		}
	} else {
		cleaned = strings.ReplaceAll(cleaned, ",", "")
		if strings.Count(cleaned, ".") > 1 {
			cleaned = strings.ReplaceAll(cleaned, ".", "")
		}
	}
	if v, err := strconv.ParseFloat(cleaned, 64); err == nil {
		return int64(math.Round(v))
	}
	return 0
}

func parseDayOfMonth(raw string, formatted string) int {
	raw = strings.TrimSpace(raw)
	if raw != "" {
		if num, err := strconv.ParseFloat(raw, 64); err == nil && num > 1 && num < 80000 {
			if t, err := excelize.ExcelDateToTime(num, false); err == nil {
				return t.Day()
			}
		}
	}
	text := strings.TrimSpace(formatted)
	if text == "" {
		text = raw
	}
	if m := digitsRe.FindString(text); m != "" {
		if d, err := strconv.Atoi(m); err == nil && d >= 1 && d <= 31 {
			return d
		}
	}
	return 0
}

func clampDate(year, month, day int) string {
	if day <= 0 {
		day = 1
	}
	last := time.Date(year, time.Month(month+1), 0, 0, 0, 0, 0, time.UTC).Day()
	if day > last {
		day = last
	}
	return fmt.Sprintf("%04d-%02d-%02d", year, month, day)
}

func splitSumFormula(formula string) []int64 {
	if formula == "" || !sumOnlyRe.MatchString(formula) {
		return nil
	}
	matches := digitsRe.FindAllString(formula, -1)
	out := make([]int64, 0, len(matches))
	for _, tok := range matches {
		v, err := strconv.ParseInt(tok, 10, 64)
		if err == nil && v > 0 {
			out = append(out, v)
		}
	}
	return out
}

func importExcel2026(db *sql.DB, data []byte) (*ImportSummary, error) {
	f, err := excelize.OpenReader(bytes.NewReader(data))
	if err != nil {
		return nil, fmt.Errorf("buka file Excel: %w", err)
	}
	defer f.Close()

	// Find TAGIHAN 2026 sheet
	tagihanSheet := ""
	for _, name := range f.GetSheetList() {
		if normalizeSheetName(name) == "TAGIHAN 2026" {
			tagihanSheet = name
			break
		}
	}
	if tagihanSheet == "" {
		return nil, fmt.Errorf("sheet TAGIHAN 2026 tidak ditemukan")
	}

	tx, err := db.Begin()
	if err != nil {
		return nil, err
	}
	defer func() { _ = tx.Rollback() }()

	// Wipe and re-import cleanly so re-importing never duplicates rows.
	for _, q := range []string{
		"DELETE FROM monthly_bills",
		"DELETE FROM customers",
		"DELETE FROM voucher_deposits",
		"DELETE FROM voucher_agents",
		"DELETE FROM expenses",
		"DELETE FROM month_notes",
	} {
		if _, err := tx.Exec(q); err != nil {
			return nil, fmt.Errorf("bersihkan data lama: %w", err)
		}
	}

	// Ensure default categories exist and map their IDs.
	catID := map[string]int64{}
	rows, err := tx.Query(`SELECT id, name FROM expense_categories`)
	if err != nil {
		return nil, err
	}
	for rows.Next() {
		var id int64
		var name string
		if err := rows.Scan(&id, &name); err != nil {
			rows.Close()
			return nil, err
		}
		catID[name] = id
	}
	err = rows.Err()
	rows.Close()
	if err != nil {
		return nil, err
	}

	summary := &ImportSummary{}
	rawOpt := excelize.Options{RawCellValue: true}

	// 1. Customers & Monthly Bills from TAGIHAN 2026 (rows 5..54)
	for r := 5; r <= 60; r++ {
		noCell, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("A%d", r))
		if strings.HasPrefix(strings.ToUpper(strings.TrimSpace(noCell)), "TOTAL") {
			break
		}
		sortOrder, err := strconv.Atoi(strings.TrimSpace(noCell))
		if err != nil || sortOrder <= 0 {
			continue
		}
		name, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("B%d", r))
		name = strings.TrimSpace(name)
		if name == "" {
			continue
		}

		dueRaw, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("C%d", r), rawOpt)
		dueFmt, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("C%d", r))
		dueDay := parseDayOfMonth(dueRaw, dueFmt)

		upperName := strings.ToUpper(name)
		status := "active"
		custNote := ""
		if upperName == "NIA BINI RODI" || upperName == "DANIL" {
			status = "inactive"
			custNote = "Ditandai nonaktif sesuai konfirmasi import Excel 2026"
		}

		// Collect monthly amounts (D..O => month 1..12)
		var defaultAmt int64
		type billItem struct {
			month int
			amt   int64
		}
		var bills []billItem
		for m := 1; m <= 12; m++ {
			col, _ := excelize.ColumnNumberToName(3 + m) // 4=D .. 15=O
			valRaw, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("%s%d", col, r), rawOpt)
			amt := parseMoney(valRaw)
			if amt > 0 {
				defaultAmt = amt
				bills = append(bills, billItem{month: m, amt: amt})
			}
		}

		res, err := tx.Exec(
			`INSERT INTO customers(sort_order, name, default_amount, due_day, status, notes) VALUES(?, ?, ?, ?, ?, ?)`,
			sortOrder, name, defaultAmt, dueDay, status, custNote,
		)
		if err != nil {
			return nil, fmt.Errorf("simpan pelanggan %s: %w", name, err)
		}
		custID, _ := res.LastInsertId()
		summary.Customers++

		for _, b := range bills {
			paidDate := ""
			if dueDay > 0 {
				paidDate = clampDate(2026, b.month, dueDay)
			}
			if _, err := tx.Exec(
				`INSERT INTO monthly_bills(customer_id, year, month, amount_due, amount_paid, paid_date, status, notes)
				 VALUES(?, 2026, ?, ?, ?, ?, 'paid', 'Import Excel 2026')`,
				custID, b.month, b.amt, b.amt, paidDate,
			); err != nil {
				return nil, fmt.Errorf("simpan tagihan %s bulan %d: %w", name, b.month, err)
			}
			summary.MonthlyBills++
			summary.MonthlyTotal += b.amt
		}
	}

	// 2. Expenses 2026 (rows 63..74 of TAGIHAN 2026)
	expCols := []struct {
		col string
		cat string
	}{
		{"D", "Bayar ISP"},
		{"E", "Bayar VPN"},
		{"F", "Alat"},
		{"G", "Upah Teknisi"},
		{"H", "Rumah"},
		{"I", "PDAM"},
		{"J", "Listrik"},
	}

	for m := 1; m <= 12; m++ {
		r := 62 + m // row 63 = Jan .. row 74 = Des
		expDate := fmt.Sprintf("2026-%02d-01", m)
		for _, ec := range expCols {
			cell := fmt.Sprintf("%s%d", ec.col, r)
			formula, _ := f.GetCellFormula(tagihanSheet, cell)
			parts := splitSumFormula(formula)
			if len(parts) > 1 {
				for idx, amt := range parts {
					note := fmt.Sprintf("Item %d/%d (import Excel)", idx+1, len(parts))
					if _, err := tx.Exec(
						`INSERT INTO expenses(category_id, expense_date, year, month, amount, notes) VALUES(?, ?, 2026, ?, ?, ?)`,
						catID[ec.cat], expDate, m, amt, note,
					); err != nil {
						return nil, fmt.Errorf("simpan pengeluaran %s bulan %d: %w", ec.cat, m, err)
					}
					summary.ExpenseEntries++
					summary.ExpenseTotal += amt
				}
				continue
			}

			valRaw, _ := f.GetCellValue(tagihanSheet, cell, rawOpt)
			amt := parseMoney(valRaw)
			if amt > 0 {
				if _, err := tx.Exec(
					`INSERT INTO expenses(category_id, expense_date, year, month, amount, notes) VALUES(?, ?, 2026, ?, ?, 'Import Excel 2026')`,
					catID[ec.cat], expDate, m, amt,
				); err != nil {
					return nil, fmt.Errorf("simpan pengeluaran %s bulan %d: %w", ec.cat, m, err)
				}
				summary.ExpenseEntries++
				summary.ExpenseTotal += amt
			}
		}

		// Notes in columns N..O (merged N63:O63 returns identical text for both cells, so deduplicate).
		var noteParts []string
		seenNote := map[string]bool{}
		for _, nc := range []string{"N", "O"} {
			nt, _ := f.GetCellValue(tagihanSheet, fmt.Sprintf("%s%d", nc, r))
			nt = strings.TrimSpace(nt)
			if nt != "" && !seenNote[nt] {
				seenNote[nt] = true
				noteParts = append(noteParts, nt)
			}
		}
		if len(noteParts) > 0 {
			joined := strings.Join(noteParts, " · ")
			if _, err := tx.Exec(
				`INSERT INTO month_notes(year, month, note) VALUES(2026, ?, ?) ON CONFLICT(year, month) DO UPDATE SET note = excluded.note`,
				m, joined,
			); err != nil {
				return nil, fmt.Errorf("simpan catatan bulan %d: %w", m, err)
			}
			summary.MonthNotes++
		}
	}

	// 3. Voucheran 2026 (12 monthly sheets)
	agentIDByKey := map[string]int64{}
	activeInDec := map[string]bool{}

	type monthSheetPair struct {
		month int
		name  string
	}
	var voucherSheets []monthSheetPair
	for _, s := range f.GetSheetList() {
		if m, ok := voucherSheetMonth2026(s); ok {
			voucherSheets = append(voucherSheets, monthSheetPair{month: m, name: s})
		}
	}

	// Ensure agent helper
	ensureAgent := func(colKey, displayName, notes string, active bool) (int64, error) {
		if id, ok := agentIDByKey[colKey]; ok {
			return id, nil
		}
		actInt := 0
		if active {
			actInt = 1
		}
		res, err := tx.Exec(
			`INSERT INTO voucher_agents(name, col_key, is_active, notes) VALUES(?, ?, ?, ?)`,
			displayName, colKey, actInt, notes,
		)
		if err != nil {
			return 0, fmt.Errorf("simpan agen %s: %w", colKey, err)
		}
		id, _ := res.LastInsertId()
		agentIDByKey[colKey] = id
		summary.VoucherAgents++
		return id, nil
	}

	for _, vs := range voucherSheets {
		// Find header row containing "TGL SETOR" and "JUMLAH"
		headerRow := 5
		jumlahCol := 0
		for probe := 3; probe <= 7; probe++ {
			bVal, _ := f.GetCellValue(vs.name, fmt.Sprintf("B%d", probe))
			if strings.Contains(strings.ToUpper(bVal), "TGL") {
				headerRow = probe
				break
			}
		}
		for c := 3; c <= 20; c++ {
			colName, _ := excelize.ColumnNumberToName(c)
			h, _ := f.GetCellValue(vs.name, fmt.Sprintf("%s%d", colName, headerRow))
			if strings.ToUpper(strings.TrimSpace(h)) == "JUMLAH" {
				jumlahCol = c
				break
			}
		}
		if jumlahCol <= 3 {
			continue
		}

		// Collect deposits per column first so completely empty unnamed columns are skipped.
		type rawDeposit struct {
			day int
			amt int64
		}
		for c := 3; c < jumlahCol; c++ {
			colName, _ := excelize.ColumnNumberToName(c)
			hdr, _ := f.GetCellValue(vs.name, fmt.Sprintf("%s%d", colName, headerRow))
			hdr = strings.TrimSpace(hdr)

			var deps []rawDeposit
			for r := headerRow + 1; r <= headerRow+45; r++ {
				aVal, _ := f.GetCellValue(vs.name, fmt.Sprintf("A%d", r))
				if strings.HasPrefix(strings.ToUpper(strings.TrimSpace(aVal)), "TOTAL") {
					break
				}
				valRaw, _ := f.GetCellValue(vs.name, fmt.Sprintf("%s%d", colName, r), rawOpt)
				amt := parseMoney(valRaw)
				if amt <= 0 {
					continue
				}
				dateRaw, _ := f.GetCellValue(vs.name, fmt.Sprintf("B%d", r), rawOpt)
				dateFmt, _ := f.GetCellValue(vs.name, fmt.Sprintf("B%d", r))
				day := parseDayOfMonth(dateRaw, dateFmt)
				deps = append(deps, rawDeposit{day: day, amt: amt})
			}

			// Skip empty unnamed columns with zero deposits.
			if hdr == "" && len(deps) == 0 {
				continue
			}

			var colKey, dispName, agentNote string
			if hdr == "" {
				// Keep unnamed column empty per user instruction while keeping exact totals.
				colKey = fmt.Sprintf("__EMPTY_M%02d_%s", vs.month, colName)
				dispName = ""
				agentNote = fmt.Sprintf("Kolom %s tanpa nama di %s", colName, strings.TrimSpace(vs.name))
			} else {
				colKey = strings.ToUpper(hdr)
				dispName = strings.ToUpper(hdr)
				if vs.month == 12 {
					activeInDec[colKey] = true
				}
			}

			agentID, err := ensureAgent(colKey, dispName, agentNote, hdr != "")
			if err != nil {
				return nil, err
			}

			for _, d := range deps {
				depDate := clampDate(2026, vs.month, d.day)
				if _, err := tx.Exec(
					`INSERT INTO voucher_deposits(agent_id, deposit_date, year, month, amount, notes) VALUES(?, ?, 2026, ?, ?, '')`,
					agentID, depDate, vs.month, d.amt,
				); err != nil {
					return nil, fmt.Errorf("simpan setoran %s bulan %d: %w", colKey, vs.month, err)
				}
				summary.VoucherEntries++
				summary.VoucherTotal += d.amt
			}
		}
	}

	// Mark agents absent in December 2026 (e.g., Selvi, Aufa, unnamed April cols) inactive while preserving history.
	if len(activeInDec) > 0 {
		for key, id := range agentIDByKey {
			if !activeInDec[key] {
				if _, err := tx.Exec(`UPDATE voucher_agents SET is_active = 0 WHERE id = ?`, id); err != nil {
					return nil, err
				}
			}
		}
	}

	if _, err := tx.Exec(`INSERT OR REPLACE INTO settings(key, value) VALUES('seeded_2026', '1')`); err != nil {
		return nil, err
	}

	if err := tx.Commit(); err != nil {
		return nil, fmt.Errorf("commit import: %w", err)
	}
	return summary, nil
}

func exportExcel2026(db *sql.DB, year int) ([]byte, error) {
	f := excelize.NewFile()
	defer f.Close()

	months := []string{"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Ags", "Sep", "Okt", "Nov", "Des"}

	// Sheet 1: Tagihan Bulanan
	sBill := "Tagihan " + strconv.Itoa(year)
	f.SetSheetName("Sheet1", sBill)
	f.SetCellValue(sBill, "A1", "NO")
	f.SetCellValue(sBill, "B1", "NAMA PELANGGAN")
	f.SetCellValue(sBill, "C1", "TGL JATUH TEMPO")
	f.SetCellValue(sBill, "D1", "STATUS")
	for i, m := range months {
		col, _ := excelize.ColumnNumberToName(5 + i)
		f.SetCellValue(sBill, col+"1", m)
	}

	cRows, err := db.Query(`SELECT id, sort_order, name, due_day, status FROM customers ORDER BY sort_order, id`)
	if err != nil {
		return nil, err
	}
	type cRec struct {
		id     int64
		order  int
		name   string
		dueDay int
		status string
	}
	var custs []cRec
	for cRows.Next() {
		var c cRec
		if err := cRows.Scan(&c.id, &c.order, &c.name, &c.dueDay, &c.status); err != nil {
			cRows.Close()
			return nil, err
		}
		custs = append(custs, c)
	}
	err = cRows.Err()
	cRows.Close()
	if err != nil {
		return nil, err
	}

	paidMap := map[int64]map[int]int64{}
	bRows, err := db.Query(`SELECT customer_id, month, amount_paid FROM monthly_bills WHERE year = ? AND status = 'paid'`, year)
	if err != nil {
		return nil, err
	}
	for bRows.Next() {
		var cid int64
		var m int
		var amt int64
		if err := bRows.Scan(&cid, &m, &amt); err != nil {
			bRows.Close()
			return nil, err
		}
		if paidMap[cid] == nil {
			paidMap[cid] = map[int]int64{}
		}
		paidMap[cid][m] = amt
	}
	err = bRows.Err()
	bRows.Close()
	if err != nil {
		return nil, err
	}

	for i, c := range custs {
		r := i + 2
		f.SetCellValue(sBill, fmt.Sprintf("A%d", r), c.order)
		f.SetCellValue(sBill, fmt.Sprintf("B%d", r), c.name)
		if c.dueDay > 0 {
			f.SetCellValue(sBill, fmt.Sprintf("C%d", r), c.dueDay)
		}
		f.SetCellValue(sBill, fmt.Sprintf("D%d", r), c.status)
		for m := 1; m <= 12; m++ {
			if amt := paidMap[c.id][m]; amt > 0 {
				col, _ := excelize.ColumnNumberToName(4 + m)
				f.SetCellValue(sBill, fmt.Sprintf("%s%d", col, r), amt)
			}
		}
	}

	// Sheet 2: Arus Kas Gabungan
	sKas := "Arus Kas " + strconv.Itoa(year)
	f.NewSheet(sKas)
	headers := []string{"BULAN", "BULANAN", "VOUCHERAN", "TOTAL MASUK", "OPERASIONAL", "RUMAH", "TOTAL KELUAR", "NETTO", "CATATAN"}
	for i, h := range headers {
		col, _ := excelize.ColumnNumberToName(i + 1)
		f.SetCellValue(sKas, col+"1", h)
	}
	for m := 1; m <= 12; m++ {
		r := m + 1
		var bln, vcr, op, home, oth int64
		_ = db.QueryRow(`SELECT COALESCE(SUM(amount_paid),0) FROM monthly_bills WHERE year=? AND month=? AND status='paid'`, year, m).Scan(&bln)
		_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM voucher_deposits WHERE year=? AND month=?`, year, m).Scan(&vcr)
		_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND e.month=? AND c.group_type='operasional'`, year, m).Scan(&op)
		_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND e.month=? AND c.group_type='rumah'`, year, m).Scan(&home)
		_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND e.month=? AND c.group_type='lainnya'`, year, m).Scan(&oth)
		var note string
		_ = db.QueryRow(`SELECT note FROM month_notes WHERE year=? AND month=?`, year, m).Scan(&note)
		totalIn := bln + vcr
		totalOut := op + home + oth
		f.SetCellValue(sKas, fmt.Sprintf("A%d", r), months[m-1])
		f.SetCellValue(sKas, fmt.Sprintf("B%d", r), bln)
		f.SetCellValue(sKas, fmt.Sprintf("C%d", r), vcr)
		f.SetCellValue(sKas, fmt.Sprintf("D%d", r), totalIn)
		f.SetCellValue(sKas, fmt.Sprintf("E%d", r), op)
		f.SetCellValue(sKas, fmt.Sprintf("F%d", r), home+oth)
		f.SetCellValue(sKas, fmt.Sprintf("G%d", r), totalOut)
		f.SetCellValue(sKas, fmt.Sprintf("H%d", r), totalIn-totalOut)
		f.SetCellValue(sKas, fmt.Sprintf("I%d", r), note)
	}

	// Sheet 3: Rekap Voucher Tahunan
	sVcr := "Voucher " + strconv.Itoa(year)
	f.NewSheet(sVcr)
	f.SetCellValue(sVcr, "A1", "TANGGAL")
	f.SetCellValue(sVcr, "B1", "AGEN")
	f.SetCellValue(sVcr, "C1", "NOMINAL")
	f.SetCellValue(sVcr, "D1", "CATATAN")
	vRows, err := db.Query(`SELECT d.deposit_date, a.name, a.notes, d.amount, d.notes FROM voucher_deposits d JOIN voucher_agents a ON d.agent_id=a.id WHERE d.year=? ORDER BY d.deposit_date, d.id`, year)
	if err != nil {
		return nil, err
	}
	r := 2
	for vRows.Next() {
		var dt, agName, agNote, dn string
		var amt int64
		if err := vRows.Scan(&dt, &agName, &agNote, &amt, &dn); err != nil {
			vRows.Close()
			return nil, err
		}
		if agName == "" {
			agName = agNote
		}
		f.SetCellValue(sVcr, fmt.Sprintf("A%d", r), dt)
		f.SetCellValue(sVcr, fmt.Sprintf("B%d", r), agName)
		f.SetCellValue(sVcr, fmt.Sprintf("C%d", r), amt)
		f.SetCellValue(sVcr, fmt.Sprintf("D%d", r), dn)
		r++
	}
	err = vRows.Err()
	vRows.Close()
	if err != nil {
		return nil, err
	}

	var buf bytes.Buffer
	if err := f.Write(&buf); err != nil {
		return nil, err
	}
	return buf.Bytes(), nil
}
