package core

import (
	"database/sql"
	"fmt"
	"strings"
	"time"
)

type DueItem struct {
	CustomerID int64  `json:"customerId"`
	Name       string `json:"name"`
	DueDay     int    `json:"dueDay"`
	Amount     int64  `json:"amount"`
	DaysDiff   int    `json:"daysDiff"` // negative = overdue, 0 = due today, positive = upcoming
	Status     string `json:"status"`   // overdue | due_today | upcoming
}

type DashboardDTO struct {
	Year            int       `json:"year"`
	Month           int       `json:"month"`
	MonthlyIn       int64     `json:"monthlyIn"`
	VoucherIn       int64     `json:"voucherIn"`
	ExpenseTotal    int64     `json:"expenseTotal"`
	ExpenseOps      int64     `json:"expenseOps"`
	ExpenseHome     int64     `json:"expenseHome"`
	PaidCount       int       `json:"paidCount"`
	UnpaidCount     int       `json:"unpaidCount"`
	InactiveCount   int       `json:"inactiveCount"`
	CustomerCount   int       `json:"customerCount"`
	DepositCount    int       `json:"depositCount"`
	MonthNote       string    `json:"monthNote"`
	DueReminders    []DueItem `json:"dueReminders"`
	HasAnyData      bool      `json:"hasAnyData"`
}

type CustomerRowDTO struct {
	ID            int64  `json:"id"`
	SortOrder     int    `json:"sortOrder"`
	Name          string `json:"name"`
	DefaultAmount int64  `json:"defaultAmount"`
	DueDay        int    `json:"dueDay"`
	CustomerState string `json:"customerState"` // active | paused | inactive
	BillStatus    string `json:"billStatus"`    // paid | overdue | due_today | unpaid | paused | inactive
	Amount        int64  `json:"amount"`
	PaidDate      string `json:"paidDate"`
	Notes         string `json:"notes"`
	BillNotes     string `json:"billNotes"`
}

type BillHistoryItem struct {
	Year       int    `json:"year"`
	Month      int    `json:"month"`
	AmountDue  int64  `json:"amountDue"`
	AmountPaid int64  `json:"amountPaid"`
	PaidDate   string `json:"paidDate"`
	Status     string `json:"status"`
	Notes      string `json:"notes"`
}

type AgentSummaryDTO struct {
	ID       int64  `json:"id"`
	Name     string `json:"name"`
	IsActive bool   `json:"isActive"`
	Notes    string `json:"notes"`
	Count    int    `json:"count"`
	Total    int64  `json:"total"`
}

type DepositDTO struct {
	ID        int64  `json:"id"`
	AgentID   int64  `json:"agentId"`
	AgentName string `json:"agentName"`
	Date      string `json:"date"`
	Amount    int64  `json:"amount"`
	Notes     string `json:"notes"`
}

type MonthTotalDTO struct {
	Month int   `json:"month"`
	Total int64 `json:"total"`
}

type VoucherOverviewDTO struct {
	Year         int               `json:"year"`
	Month        int               `json:"month"`
	MonthTotal   int64             `json:"monthTotal"`
	DepositDays  int               `json:"depositDays"`
	YearTotal    int64             `json:"yearTotal"`
	Agents       []AgentSummaryDTO `json:"agents"`
	Deposits     []DepositDTO      `json:"deposits"`
	MonthlyChart []MonthTotalDTO   `json:"monthlyChart"`
}

type ExpenseCategoryDTO struct {
	ID        int64  `json:"id"`
	Name      string `json:"name"`
	GroupType string `json:"groupType"`
}

type ExpenseItemDTO struct {
	ID      int64  `json:"id"`
	Date    string `json:"date"`
	Amount  int64  `json:"amount"`
	Notes   string `json:"notes"`
	CatID   int64  `json:"categoryId"`
	CatName string `json:"categoryName"`
	Group   string `json:"groupType"`
}

type ExpenseGroupDTO struct {
	CategoryID   int64            `json:"categoryId"`
	CategoryName string           `json:"categoryName"`
	GroupType    string           `json:"groupType"`
	Total        int64            `json:"total"`
	Items        []ExpenseItemDTO `json:"items"`
}

type CashflowDTO struct {
	Year       int                  `json:"year"`
	Month      int                  `json:"month"`
	MonthlyIn  int64                `json:"monthlyIn"`
	VoucherIn  int64                `json:"voucherIn"`
	ExpenseOps int64                `json:"expenseOps"`
	ExpenseHom int64                `json:"expenseHome"`
	ExpenseOth int64                `json:"expenseOther"`
	MonthNote  string               `json:"monthNote"`
	Categories []ExpenseCategoryDTO `json:"categories"`
	Groups     []ExpenseGroupDTO    `json:"groups"`
}

type SettingsDTO struct {
	ReminderH3   bool   `json:"reminderH3"`
	ReminderH0   bool   `json:"reminderH0"`
	ReminderH1   bool   `json:"reminderH1"`
	ReminderTime string `json:"reminderTime"`
	Theme        string `json:"theme"`
}

func dueStatusFor(year, month, dueDay int, now time.Time) (string, int) {
	if dueDay <= 0 {
		return "unpaid", 999
	}
	last := time.Date(year, time.Month(month+1), 0, 0, 0, 0, 0, time.Local).Day()
	d := dueDay
	if d > last {
		d = last
	}
	dueDate := time.Date(year, time.Month(month), d, 0, 0, 0, 0, time.Local)
	today := time.Date(now.Year(), now.Month(), now.Day(), 0, 0, 0, 0, time.Local)
	diff := int(dueDate.Sub(today).Hours() / 24)
	if diff < 0 {
		return "overdue", diff
	}
	if diff == 0 {
		return "due_today", 0
	}
	return "upcoming", diff
}

func getCustomersForPeriod(db *sql.DB, year, month int, query, statusFilter string, now time.Time) ([]CustomerRowDTO, error) {
	rows, err := db.Query(`
		SELECT c.id, c.sort_order, c.name, c.default_amount, c.due_day, c.status, c.notes,
		       COALESCE(b.status, ''), COALESCE(b.amount_paid, 0), COALESCE(b.amount_due, 0),
		       COALESCE(b.paid_date, ''), COALESCE(b.notes, '')
		FROM customers c
		LEFT JOIN monthly_bills b ON b.customer_id = c.id AND b.year = ? AND b.month = ?
		ORDER BY c.sort_order ASC, c.id ASC
	`, year, month)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	q := strings.ToLower(strings.TrimSpace(query))
	out := make([]CustomerRowDTO, 0)
	for rows.Next() {
		var r CustomerRowDTO
		var billStatus string
		var paidAmt, dueAmt int64
		if err := rows.Scan(
			&r.ID, &r.SortOrder, &r.Name, &r.DefaultAmount, &r.DueDay, &r.CustomerState, &r.Notes,
			&billStatus, &paidAmt, &dueAmt, &r.PaidDate, &r.BillNotes,
		); err != nil {
			return nil, err
		}

		if billStatus == "paid" {
			r.BillStatus = "paid"
			r.Amount = paidAmt
		} else if billStatus == "paused" || r.CustomerState == "paused" {
			r.BillStatus = "paused"
			r.Amount = r.DefaultAmount
		} else if r.CustomerState == "inactive" {
			r.BillStatus = "inactive"
			r.Amount = r.DefaultAmount
		} else {
			ds, _ := dueStatusFor(year, month, r.DueDay, now)
			r.BillStatus = ds
			if dueAmt > 0 {
				r.Amount = dueAmt
			} else {
				r.Amount = r.DefaultAmount
			}
		}

		if q != "" && !strings.Contains(strings.ToLower(r.Name), q) {
			continue
		}
		switch statusFilter {
		case "paid":
			if r.BillStatus != "paid" {
				continue
			}
		case "unpaid":
			if r.BillStatus != "overdue" && r.BillStatus != "due_today" && r.BillStatus != "upcoming" && r.BillStatus != "unpaid" {
				continue
			}
		case "inactive":
			if r.BillStatus != "inactive" && r.BillStatus != "paused" {
				continue
			}
		}
		out = append(out, r)
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	return out, nil
}

type PeriodBarDTO struct {
	Key    string `json:"key"`    // e.g. "2026-01", "2026-12-28", "2026-12-29"
	Label  string `json:"label"`  // short label ("J", "M1", "Sen")
	Detail string `json:"detail"` // readable label ("Jan 2026", "1-6 Des", "28 Des")
	Income int64  `json:"income"`
	Out    int64  `json:"out"`
}

type PeriodDashboardDTO struct {
	Mode           string         `json:"mode"` // year | month | week
	Year           int            `json:"year"`
	Month          int            `json:"month"`
	StartDate      string         `json:"startDate"`
	EndDate        string         `json:"endDate"`
	Label          string         `json:"label"`
	MonthlyIn      int64          `json:"monthlyIn"`
	VoucherIn      int64          `json:"voucherIn"`
	ExpenseTotal   int64          `json:"expenseTotal"`
	ExpenseOps     int64          `json:"expenseOps"`
	ExpenseHome    int64          `json:"expenseHome"`
	PaidCount      int            `json:"paidCount"`
	UnpaidCount    int            `json:"unpaidCount"`
	InactiveCount  int            `json:"inactiveCount"`
	CustomerCount  int            `json:"customerCount"`
	DepositCount   int            `json:"depositCount"`
	MonthNote      string         `json:"monthNote"`
	DueReminders   []DueItem      `json:"dueReminders"`
	HasAnyData     bool           `json:"hasAnyData"`
	AvailableYears []int          `json:"availableYears"`
	Breakdown      []PeriodBarDTO `json:"breakdown"`
}

func mondayOf(t time.Time) time.Time {
	d := time.Date(t.Year(), t.Month(), t.Day(), 0, 0, 0, 0, time.Local)
	wd := int(d.Weekday())
	// Go: Sunday=0, Monday=1..Saturday=6 -> offset to Monday
	offset := wd - 1
	if wd == 0 {
		offset = 6
	}
	return d.AddDate(0, 0, -offset)
}

func getAvailableYears(db *sql.DB, includeYear int) ([]int, error) {
	seen := map[int]bool{includeYear: true, time.Now().Year(): true}
	for _, q := range []string{
		`SELECT DISTINCT year FROM monthly_bills`,
		`SELECT DISTINCT year FROM voucher_deposits`,
		`SELECT DISTINCT year FROM expenses`,
	} {
		rows, err := db.Query(q)
		if err != nil {
			continue
		}
		for rows.Next() {
			var y int
			if err := rows.Scan(&y); err == nil && y >= 2000 && y <= 2100 {
				seen[y] = true
			}
		}
		err = rows.Err()
		rows.Close()
		if err != nil {
			return nil, err
		}
	}
	years := make([]int, 0, len(seen))
	for y := range seen {
		years = append(years, y)
	}
	// Simple insertion sort ascending (few items)
	for i := 1; i < len(years); i++ {
		cur := years[i]
		j := i - 1
		for j >= 0 && years[j] > cur {
			years[j+1] = years[j]
			j--
		}
		years[j+1] = cur
	}
	return years, nil
}

func sumRange(db *sql.DB, startDate, endDate string) (monthlyIn, voucherIn, expTotal, expOps, expHome int64, paidCnt, depDays int) {
	_ = db.QueryRow(
		`SELECT COALESCE(SUM(amount_paid),0), COUNT(CASE WHEN status='paid' THEN 1 END) FROM monthly_bills WHERE status='paid' AND paid_date >= ? AND paid_date <= ?`,
		startDate, endDate,
	).Scan(&monthlyIn, &paidCnt)
	_ = db.QueryRow(
		`SELECT COALESCE(SUM(amount),0), COUNT(DISTINCT deposit_date) FROM voucher_deposits WHERE deposit_date >= ? AND deposit_date <= ?`,
		startDate, endDate,
	).Scan(&voucherIn, &depDays)
	_ = db.QueryRow(
		`SELECT COALESCE(SUM(amount),0) FROM expenses WHERE expense_date >= ? AND expense_date <= ?`,
		startDate, endDate,
	).Scan(&expTotal)
	_ = db.QueryRow(
		`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.expense_date >= ? AND e.expense_date <= ? AND c.group_type='operasional'`,
		startDate, endDate,
	).Scan(&expOps)
	_ = db.QueryRow(
		`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.expense_date >= ? AND e.expense_date <= ? AND c.group_type IN ('rumah','lainnya')`,
		startDate, endDate,
	).Scan(&expHome)
	return
}

var shortMonthsID = []string{"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Ags", "Sep", "Okt", "Nov", "Des"}
var fullMonthsID = []string{"Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"}
var shortDaysID = []string{"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"}

func getPeriodDashboard(db *sql.DB, mode string, year, month int, refDate string, now time.Time) (*PeriodDashboardDTO, error) {
	if mode != "year" && mode != "week" {
		mode = "month"
	}
	if month < 1 || month > 12 {
		month = int(now.Month())
	}
	if year < 2000 {
		year = now.Year()
	}

	years, err := getAvailableYears(db, year)
	if err != nil {
		return nil, err
	}
	out := &PeriodDashboardDTO{
		Mode:           mode,
		Year:           year,
		Month:          month,
		DueReminders:   []DueItem{},
		Breakdown:      []PeriodBarDTO{},
		AvailableYears: years,
	}

	var totalCust, totalDep, totalExp int
	_ = db.QueryRow(`SELECT COUNT(*) FROM customers`).Scan(&totalCust)
	_ = db.QueryRow(`SELECT COUNT(*) FROM voucher_deposits`).Scan(&totalDep)
	_ = db.QueryRow(`SELECT COUNT(*) FROM expenses`).Scan(&totalExp)
	out.CustomerCount = totalCust
	out.HasAnyData = totalCust > 0 || totalDep > 0 || totalExp > 0

	// Always attach active month's due-date reminders in month/week mode (or current month if in year mode).
	remYear, remMonth := year, month
	if mode == "year" && year == now.Year() {
		remMonth = int(now.Month())
	}
	remDash, err := getDashboardData(db, remYear, remMonth, now)
	if err == nil {
		out.DueReminders = remDash.DueReminders
		out.UnpaidCount = remDash.UnpaidCount
		out.InactiveCount = remDash.InactiveCount
	}

	switch mode {
	case "year":
		out.StartDate = fmt.Sprintf("%04d-01-01", year)
		out.EndDate = fmt.Sprintf("%04d-12-31", year)
		out.Label = fmt.Sprintf("Tahun %d", year)
		_ = db.QueryRow(`SELECT COALESCE(SUM(amount_paid),0), COUNT(CASE WHEN status='paid' THEN 1 END) FROM monthly_bills WHERE year=? AND status='paid'`, year).Scan(&out.MonthlyIn, &out.PaidCount)
		_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0), COUNT(DISTINCT deposit_date) FROM voucher_deposits WHERE year=?`, year).Scan(&out.VoucherIn, &out.DepositCount)
		_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM expenses WHERE year=?`, year).Scan(&out.ExpenseTotal)
		_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND c.group_type='operasional'`, year).Scan(&out.ExpenseOps)
		_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND c.group_type IN ('rumah','lainnya')`, year).Scan(&out.ExpenseHome)
		for m := 1; m <= 12; m++ {
			var mi, vi, ex int64
			_ = db.QueryRow(`SELECT COALESCE(SUM(amount_paid),0) FROM monthly_bills WHERE year=? AND month=? AND status='paid'`, year, m).Scan(&mi)
			_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM voucher_deposits WHERE year=? AND month=?`, year, m).Scan(&vi)
			_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM expenses WHERE year=? AND month=?`, year, m).Scan(&ex)
			out.Breakdown = append(out.Breakdown, PeriodBarDTO{
				Key:    fmt.Sprintf("%04d-%02d", year, m),
				Label:  shortMonthsID[m-1][:1],
				Detail: fmt.Sprintf("%s %d", shortMonthsID[m-1], year),
				Income: mi + vi,
				Out:    ex,
			})
		}

	case "week":
		ref := time.Date(year, time.Month(month), 1, 0, 0, 0, 0, time.Local)
		if strings.TrimSpace(refDate) != "" {
			if parsed, err := time.Parse("2006-01-02", strings.TrimSpace(refDate)); err == nil {
				ref = parsed
			}
		} else if year == now.Year() && month == int(now.Month()) {
			ref = now
		}
		start := mondayOf(ref)
		end := start.AddDate(0, 0, 6)
		out.StartDate = start.Format("2006-01-02")
		out.EndDate = end.Format("2006-01-02")
		out.Year = ref.Year()
		out.Month = int(ref.Month())
		if start.Month() == end.Month() {
			out.Label = fmt.Sprintf("%d-%d %s %d", start.Day(), end.Day(), shortMonthsID[start.Month()-1], end.Year())
		} else {
			out.Label = fmt.Sprintf("%d %s - %d %s %d", start.Day(), shortMonthsID[start.Month()-1], end.Day(), shortMonthsID[end.Month()-1], end.Year())
		}
		out.MonthlyIn, out.VoucherIn, out.ExpenseTotal, out.ExpenseOps, out.ExpenseHome, out.PaidCount, out.DepositCount = sumRange(db, out.StartDate, out.EndDate)
		out.MonthNote = "Pengeluaran hasil import Excel tercatat pada tanggal 1 setiap bulan."
		for i := 0; i < 7; i++ {
			d := start.AddDate(0, 0, i)
			ds := d.Format("2006-01-02")
			mi, vi, ex, _, _, _, _ := sumRange(db, ds, ds)
			out.Breakdown = append(out.Breakdown, PeriodBarDTO{
				Key:    ds,
				Label:  shortDaysID[i],
				Detail: fmt.Sprintf("%d %s", d.Day(), shortMonthsID[d.Month()-1]),
				Income: mi + vi,
				Out:    ex,
			})
		}

	default: // month
		lastDay := time.Date(year, time.Month(month+1), 0, 0, 0, 0, 0, time.Local).Day()
		out.StartDate = fmt.Sprintf("%04d-%02d-01", year, month)
		out.EndDate = fmt.Sprintf("%04d-%02d-%02d", year, month, lastDay)
		out.Label = fmt.Sprintf("%s %d", fullMonthsID[month-1], year)
		if remDash != nil {
			out.MonthlyIn = remDash.MonthlyIn
			out.VoucherIn = remDash.VoucherIn
			out.ExpenseTotal = remDash.ExpenseTotal
			out.ExpenseOps = remDash.ExpenseOps
			out.ExpenseHome = remDash.ExpenseHome
			out.PaidCount = remDash.PaidCount
			out.DepositCount = remDash.DepositCount
			out.MonthNote = remDash.MonthNote
		}
		// Calendar week buckets inside this month (1..7, 8..14, ...)
		weekNum := 1
		for d := 1; d <= lastDay; d += 7 {
			dEnd := d + 6
			if dEnd > lastDay {
				dEnd = lastDay
			}
			s := fmt.Sprintf("%04d-%02d-%02d", year, month, d)
			e := fmt.Sprintf("%04d-%02d-%02d", year, month, dEnd)
			mi, vi, ex, _, _, _, _ := sumRange(db, s, e)
			out.Breakdown = append(out.Breakdown, PeriodBarDTO{
				Key:    s,
				Label:  fmt.Sprintf("M%d", weekNum),
				Detail: fmt.Sprintf("%d-%d %s", d, dEnd, shortMonthsID[month-1]),
				Income: mi + vi,
				Out:    ex,
			})
			weekNum++
		}
	}

	return out, nil
}

func getDashboardData(db *sql.DB, year, month int, now time.Time) (*DashboardDTO, error) {
	d := &DashboardDTO{Year: year, Month: month, DueReminders: []DueItem{}}
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount_paid),0), COUNT(CASE WHEN status='paid' THEN 1 END) FROM monthly_bills WHERE year=? AND month=?`, year, month).Scan(&d.MonthlyIn, &d.PaidCount)
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0), COUNT(DISTINCT deposit_date) FROM voucher_deposits WHERE year=? AND month=?`, year, month).Scan(&d.VoucherIn, &d.DepositCount)
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM expenses WHERE year=? AND month=?`, year, month).Scan(&d.ExpenseTotal)
	_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND e.month=? AND c.group_type='operasional'`, year, month).Scan(&d.ExpenseOps)
	_ = db.QueryRow(`SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN expense_categories c ON e.category_id=c.id WHERE e.year=? AND e.month=? AND c.group_type IN ('rumah','lainnya')`, year, month).Scan(&d.ExpenseHome)
	_ = db.QueryRow(`SELECT note FROM month_notes WHERE year=? AND month=?`, year, month).Scan(&d.MonthNote)

	var totalCust, totalDep, totalExp int
	_ = db.QueryRow(`SELECT COUNT(*) FROM customers`).Scan(&totalCust)
	_ = db.QueryRow(`SELECT COUNT(*) FROM voucher_deposits`).Scan(&totalDep)
	_ = db.QueryRow(`SELECT COUNT(*) FROM expenses`).Scan(&totalExp)
	d.CustomerCount = totalCust
	d.HasAnyData = totalCust > 0 || totalDep > 0 || totalExp > 0

	custs, err := getCustomersForPeriod(db, year, month, "", "", now)
	if err != nil {
		return nil, err
	}
	for _, c := range custs {
		switch c.BillStatus {
		case "inactive", "paused":
			d.InactiveCount++
		case "paid":
			// already counted
		default:
			d.UnpaidCount++
			if c.DueDay > 0 {
				st, diff := dueStatusFor(year, month, c.DueDay, now)
				if diff <= 3 {
					d.DueReminders = append(d.DueReminders, DueItem{
						CustomerID: c.ID,
						Name:       c.Name,
						DueDay:     c.DueDay,
						Amount:     c.Amount,
						DaysDiff:   diff,
						Status:     st,
					})
				}
			}
		}
	}
	return d, nil
}

func getVoucherOverview(db *sql.DB, year, month int) (*VoucherOverviewDTO, error) {
	out := &VoucherOverviewDTO{
		Year:         year,
		Month:        month,
		Agents:       []AgentSummaryDTO{},
		Deposits:     []DepositDTO{},
		MonthlyChart: make([]MonthTotalDTO, 12),
	}
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0), COUNT(DISTINCT deposit_date) FROM voucher_deposits WHERE year=? AND month=?`, year, month).Scan(&out.MonthTotal, &out.DepositDays)

	// Per-agent summary for selected month (show active agents OR agents with deposits that month)
	aRows, err := db.Query(`
		SELECT a.id, a.name, a.is_active, a.notes,
		       COUNT(d.id) AS cnt, COALESCE(SUM(d.amount),0) AS tot
		FROM voucher_agents a
		LEFT JOIN voucher_deposits d ON d.agent_id = a.id AND d.year = ? AND d.month = ?
		GROUP BY a.id
		HAVING a.is_active = 1 OR tot > 0
		ORDER BY tot DESC, a.name ASC, a.id ASC
	`, year, month)
	if err != nil {
		return nil, err
	}
	for aRows.Next() {
		var a AgentSummaryDTO
		var act int
		if err := aRows.Scan(&a.ID, &a.Name, &act, &a.Notes, &a.Count, &a.Total); err != nil {
			aRows.Close()
			return nil, err
		}
		a.IsActive = act == 1
		out.Agents = append(out.Agents, a)
	}
	err = aRows.Err()
	aRows.Close()
	if err != nil {
		return nil, err
	}

	// Deposit history for selected month
	dRows, err := db.Query(`
		SELECT d.id, d.agent_id, a.name, a.notes, d.deposit_date, d.amount, d.notes
		FROM voucher_deposits d
		JOIN voucher_agents a ON a.id = d.agent_id
		WHERE d.year = ? AND d.month = ?
		ORDER BY d.deposit_date DESC, d.id DESC
	`, year, month)
	if err != nil {
		return nil, err
	}
	for dRows.Next() {
		var d DepositDTO
		var agNote string
		if err := dRows.Scan(&d.ID, &d.AgentID, &d.AgentName, &agNote, &d.Date, &d.Amount, &d.Notes); err != nil {
			dRows.Close()
			return nil, err
		}
		if d.AgentName == "" {
			d.AgentName = agNote
		}
		out.Deposits = append(out.Deposits, d)
	}
	err = dRows.Err()
	dRows.Close()
	if err != nil {
		return nil, err
	}

	// Yearly 12-month chart
	for i := 0; i < 12; i++ {
		out.MonthlyChart[i] = MonthTotalDTO{Month: i + 1}
	}
	yRows, err := db.Query(`SELECT month, COALESCE(SUM(amount),0) FROM voucher_deposits WHERE year=? GROUP BY month`, year)
	if err != nil {
		return nil, err
	}
	for yRows.Next() {
		var m int
		var tot int64
		if err := yRows.Scan(&m, &tot); err != nil {
			yRows.Close()
			return nil, err
		}
		if m >= 1 && m <= 12 {
			out.MonthlyChart[m-1].Total = tot
			out.YearTotal += tot
		}
	}
	err = yRows.Err()
	yRows.Close()
	if err != nil {
		return nil, err
	}

	return out, nil
}

func getCashflowData(db *sql.DB, year, month int, expenseGroup string) (*CashflowDTO, error) {
	out := &CashflowDTO{
		Year:       year,
		Month:      month,
		Categories: []ExpenseCategoryDTO{},
		Groups:     []ExpenseGroupDTO{},
	}
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount_paid),0) FROM monthly_bills WHERE year=? AND month=? AND status='paid'`, year, month).Scan(&out.MonthlyIn)
	_ = db.QueryRow(`SELECT COALESCE(SUM(amount),0) FROM voucher_deposits WHERE year=? AND month=?`, year, month).Scan(&out.VoucherIn)
	_ = db.QueryRow(`SELECT note FROM month_notes WHERE year=? AND month=?`, year, month).Scan(&out.MonthNote)

	cRows, err := db.Query(`SELECT id, name, group_type FROM expense_categories ORDER BY sort_order, id`)
	if err != nil {
		return nil, err
	}
	for cRows.Next() {
		var c ExpenseCategoryDTO
		if err := cRows.Scan(&c.ID, &c.Name, &c.GroupType); err != nil {
			cRows.Close()
			return nil, err
		}
		out.Categories = append(out.Categories, c)
	}
	err = cRows.Err()
	cRows.Close()
	if err != nil {
		return nil, err
	}

	eRows, err := db.Query(`
		SELECT e.id, e.expense_date, e.amount, e.notes, c.id, c.name, c.group_type
		FROM expenses e
		JOIN expense_categories c ON c.id = e.category_id
		WHERE e.year = ? AND e.month = ?
		ORDER BY c.sort_order ASC, e.expense_date DESC, e.id DESC
	`, year, month)
	if err != nil {
		return nil, err
	}
	groupIdx := map[int64]int{}
	for eRows.Next() {
		var it ExpenseItemDTO
		if err := eRows.Scan(&it.ID, &it.Date, &it.Amount, &it.Notes, &it.CatID, &it.CatName, &it.Group); err != nil {
			eRows.Close()
			return nil, err
		}
		switch it.Group {
		case "operasional":
			out.ExpenseOps += it.Amount
		case "rumah":
			out.ExpenseHom += it.Amount
		default:
			out.ExpenseOth += it.Amount
		}

		if expenseGroup == "operasional" && it.Group != "operasional" {
			continue
		}
		if expenseGroup == "rumah" && it.Group == "operasional" {
			continue
		}
		idx, ok := groupIdx[it.CatID]
		if !ok {
			idx = len(out.Groups)
			groupIdx[it.CatID] = idx
			out.Groups = append(out.Groups, ExpenseGroupDTO{
				CategoryID:   it.CatID,
				CategoryName: it.CatName,
				GroupType:    it.Group,
				Items:        []ExpenseItemDTO{},
			})
		}
		out.Groups[idx].Total += it.Amount
		out.Groups[idx].Items = append(out.Groups[idx].Items, it)
	}
	err = eRows.Err()
	eRows.Close()
	if err != nil {
		return nil, err
	}
	return out, nil
}
