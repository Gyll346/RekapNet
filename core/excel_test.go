package core

import (
	"encoding/json"
	"path/filepath"
	"testing"
	"time"
)

func TestImportRealExcel2026(t *testing.T) {
	tmpDir := t.TempDir()
	dbPath := filepath.Join(tmpDir, "rekapnet_test.db")
	eng, err := Open(dbPath)
	if err != nil {
		t.Fatalf("Open: %v", err)
	}
	defer eng.Close()

	excelPath := filepath.Join("..", "Tagihan wifi.xlsx")
	raw, err := eng.ImportExcelFile(excelPath)
	if err != nil {
		t.Fatalf("ImportExcelFile: %v", err)
	}
	var sum ImportSummary
	if err := json.Unmarshal([]byte(raw), &sum); err != nil {
		t.Fatalf("unmarshal summary: %v", err)
	}

	if sum.Customers != 50 {
		t.Fatalf("expected 50 customers, got %d", sum.Customers)
	}
	if sum.MonthlyTotal != 67130000 {
		t.Fatalf("expected monthly total 67130000, got %d", sum.MonthlyTotal)
	}
	if sum.ExpenseTotal != 55542000 {
		t.Fatalf("expected expense total 55542000, got %d", sum.ExpenseTotal)
	}
	if sum.VoucherTotal != 36800000 {
		t.Fatalf("expected voucher total 36800000, got %d", sum.VoucherTotal)
	}
	if sum.MonthNotes < 1 {
		t.Fatalf("expected month note (token citra 450), got %d", sum.MonthNotes)
	}

	// Verify #49 NIA BINI RODI and #50 DANIL are inactive
	custJSON, err := eng.GetCustomers(2026, 11, "", "inactive")
	if err != nil {
		t.Fatalf("GetCustomers inactive: %v", err)
	}
	var inactive []CustomerRowDTO
	if err := json.Unmarshal([]byte(custJSON), &inactive); err != nil {
		t.Fatalf("unmarshal inactive: %v", err)
	}
	if len(inactive) != 2 {
		t.Fatalf("expected 2 inactive customers in Nov 2026, got %d (%+v)", len(inactive), inactive)
	}

	// Verify Jan 2026 note preserved
	cfJSON, err := eng.GetCashflow(2026, 1, "semua")
	if err != nil {
		t.Fatalf("GetCashflow Jan: %v", err)
	}
	var cfJan CashflowDTO
	if err := json.Unmarshal([]byte(cfJSON), &cfJan); err != nil {
		t.Fatalf("unmarshal cfJan: %v", err)
	}
	if cfJan.MonthNote != "token citra 450" {
		t.Fatalf("expected note 'token citra 450', got %q", cfJan.MonthNote)
	}

	// Verify June 2026 deficit on monthly-only vs surplus combined
	cfJunJSON, err := eng.GetCashflow(2026, 6, "semua")
	if err != nil {
		t.Fatalf("GetCashflow Jun: %v", err)
	}
	var cfJun CashflowDTO
	_ = json.Unmarshal([]byte(cfJunJSON), &cfJun)
	totalJunOut := cfJun.ExpenseOps + cfJun.ExpenseHom + cfJun.ExpenseOth
	if cfJun.MonthlyIn-totalJunOut != -360000 {
		t.Fatalf("expected June monthly net -360000, got %d", cfJun.MonthlyIn-totalJunOut)
	}
	if (cfJun.MonthlyIn+cfJun.VoucherIn)-totalJunOut != 2360000 {
		t.Fatalf("expected June combined net 2360000, got %d", (cfJun.MonthlyIn+cfJun.VoucherIn)-totalJunOut)
	}

	// Verify April 2026 unnamed columns kept empty and total preserved (Rp3.320.000)
	vAprJSON, err := eng.GetVoucherOverview(2026, 4)
	if err != nil {
		t.Fatalf("GetVoucherOverview Apr: %v", err)
	}
	var vApr VoucherOverviewDTO
	_ = json.Unmarshal([]byte(vAprJSON), &vApr)
	if vApr.MonthTotal != 3320000 {
		t.Fatalf("expected April voucher total 3320000, got %d", vApr.MonthTotal)
	}
	emptyNamed := 0
	for _, a := range vApr.Agents {
		if a.Name == "" {
			emptyNamed++
		}
	}
	if emptyNamed != 2 {
		t.Fatalf("expected 2 empty-named agents in April 2026, got %d", emptyNamed)
	}

	// Verify Nov 2026 Teknisi formula split into 6 items summing to 3.290.000
	cfNovJSON, err := eng.GetCashflow(2026, 11, "operasional")
	if err != nil {
		t.Fatalf("GetCashflow Nov: %v", err)
	}
	var cfNov CashflowDTO
	_ = json.Unmarshal([]byte(cfNovJSON), &cfNov)
	foundTeknisi := false
	for _, g := range cfNov.Groups {
		if g.CategoryName == "Upah Teknisi" {
			foundTeknisi = true
			if g.Total != 3290000 || len(g.Items) != 6 {
				t.Fatalf("expected Upah Teknisi 6 items / 3290000, got %d / %d", len(g.Items), g.Total)
			}
		}
	}
	if !foundTeknisi {
		t.Fatalf("Upah Teknisi group not found")
	}

	// Verify Export roundtrip produces non-empty xlsx bytes
	exported, err := eng.ExportExcelBytes(2026)
	if err != nil || len(exported) < 2000 {
		t.Fatalf("ExportExcelBytes failed: len=%d err=%v", len(exported), err)
	}

	// Verify due reminder summary works for Dec 29, 2026
	remMsg, err := eng.GetDueRemindersSummary("2026-12-29")
	if err != nil {
		t.Fatalf("GetDueRemindersSummary: %v", err)
	}
	if remMsg == "" {
		t.Fatalf("expected non-empty reminder summary for 2026-12-29")
	}

	// Verify SaveMonthlyBill does not overwrite other months
	cJSON, _ := eng.GetCustomers(2026, 12, "OKTA", "")
	var oktaList []CustomerRowDTO
	_ = json.Unmarshal([]byte(cJSON), &oktaList)
	if len(oktaList) != 1 {
		t.Fatalf("expected OKTA in list")
	}
	if err := eng.SaveMonthlyBill(oktaList[0].ID, 2026, 12, 250000, "2026-12-29", "paid", "Bayar tunai"); err != nil {
		t.Fatalf("SaveMonthlyBill: %v", err)
	}
	histJSON, _ := eng.GetCustomerHistory(oktaList[0].ID, 2026)
	var hist []BillHistoryItem
	_ = json.Unmarshal([]byte(histJSON), &hist)
	if len(hist) != 12 {
		t.Fatalf("expected 12 monthly bills for OKTA after adding Dec, got %d", len(hist))
	}
	if hist[10].PaidDate == hist[11].PaidDate && hist[10].PaidDate != "" {
		t.Fatalf("Nov paid date was overwritten by Dec! Nov=%s Dec=%s", hist[10].PaidDate, hist[11].PaidDate)
	}

	// Verify reminder check suppresses when disabled
	_ = eng.SaveSettings(false, false, false, "08:00", "dark")
	remEmpty, err := eng.GetDueRemindersSummary(time.Date(2026, 12, 29, 8, 0, 0, 0, time.Local).Format("2006-01-02"))
	if err != nil || remEmpty != "" {
		t.Fatalf("expected empty reminder when disabled, got %q (err=%v)", remEmpty, err)
	}

	// Verify re-import is idempotent (exact same totals)
	raw2, err := eng.ImportExcelFile(excelPath)
	if err != nil {
		t.Fatalf("re-import: %v", err)
	}
	var sum2 ImportSummary
	_ = json.Unmarshal([]byte(raw2), &sum2)
	if sum2.MonthlyTotal != 67130000 || sum2.VoucherTotal != 36800000 || sum2.ExpenseTotal != 55542000 {
		t.Fatalf("re-import totals changed: %+v", sum2)
	}

	// Verify year, month, and week period summaries
	yrJSON, err := eng.GetPeriodDashboard("year", 2026, 12, "")
	if err != nil {
		t.Fatalf("GetPeriodDashboard year: %v", err)
	}
	var yr PeriodDashboardDTO
	if err := json.Unmarshal([]byte(yrJSON), &yr); err != nil {
		t.Fatalf("unmarshal year: %v", err)
	}
	if yr.MonthlyIn != 67130000 || yr.VoucherIn != 36800000 || yr.ExpenseTotal != 55542000 || len(yr.Breakdown) != 12 {
		t.Fatalf("unexpected year summary: monthly=%d voucher=%d exp=%d bars=%d", yr.MonthlyIn, yr.VoucherIn, yr.ExpenseTotal, len(yr.Breakdown))
	}

	moJSON, err := eng.GetPeriodDashboard("month", 2026, 11, "")
	if err != nil {
		t.Fatalf("GetPeriodDashboard month: %v", err)
	}
	var mo PeriodDashboardDTO
	_ = json.Unmarshal([]byte(moJSON), &mo)
	if mo.MonthlyIn != 7350000 || mo.VoucherIn != 3560000 || mo.ExpenseTotal != 6930000 || len(mo.Breakdown) != 5 {
		t.Fatalf("unexpected Nov month summary: monthly=%d voucher=%d exp=%d bars=%d", mo.MonthlyIn, mo.VoucherIn, mo.ExpenseTotal, len(mo.Breakdown))
	}

	wkJSON, err := eng.GetPeriodDashboard("week", 2026, 12, "2026-12-29")
	if err != nil {
		t.Fatalf("GetPeriodDashboard week: %v", err)
	}
	var wk PeriodDashboardDTO
	_ = json.Unmarshal([]byte(wkJSON), &wk)
	if wk.StartDate != "2026-12-28" || wk.EndDate != "2027-01-03" || len(wk.Breakdown) != 7 {
		t.Fatalf("unexpected week summary: start=%s end=%s bars=%d", wk.StartDate, wk.EndDate, len(wk.Breakdown))
	}
	// 29 Dec 2026 has 4 deposits of 80k = 320k
	if wk.VoucherIn != 320000 {
		t.Fatalf("expected week 2026-12-28..2027-01-03 voucherIn 320000, got %d", wk.VoucherIn)
	}
}
