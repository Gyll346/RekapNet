package core

import (
	"database/sql"
	"encoding/json"
	"fmt"
	"os"
	"strconv"
	"strings"
	"time"
)

// Engine is the gomobile-exported entry point for RekapNet on Android.
// All complex payloads are returned as JSON strings to avoid gobind type friction.
type Engine struct {
	db     *sql.DB
	dbPath string
}

// Open opens or initializes the local SQLite database at dbPath.
func Open(dbPath string) (*Engine, error) {
	db, err := openDB(dbPath)
	if err != nil {
		return nil, err
	}
	return &Engine{db: db, dbPath: dbPath}, nil
}

// Close closes the underlying database connection.
func (e *Engine) Close() error {
	if e.db != nil {
		return e.db.Close()
	}
	return nil
}

func toJSON(v any) (string, error) {
	b, err := json.Marshal(v)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// IsSeeded returns true if initial 2026 Excel import has already run.
func (e *Engine) IsSeeded() bool {
	var v string
	_ = e.db.QueryRow(`SELECT value FROM settings WHERE key='seeded_2026'`).Scan(&v)
	return v == "1"
}

// ImportExcelBytes parses Tagihan wifi.xlsx bytes (2026 data only) and replaces DB contents atomically.
func (e *Engine) ImportExcelBytes(data []byte) (string, error) {
	summary, err := importExcel2026(e.db, data)
	if err != nil {
		return "", err
	}
	return toJSON(summary)
}

// ImportExcelFile imports from a filesystem path.
func (e *Engine) ImportExcelFile(path string) (string, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return "", err
	}
	return e.ImportExcelBytes(data)
}

// ExportExcelBytes generates a clean 2026 (or requested year) .xlsx report.
func (e *Engine) ExportExcelBytes(year int) ([]byte, error) {
	return exportExcel2026(e.db, year)
}

// BackupToFile checkpoints WAL and copies the SQLite database file to dstPath.
func (e *Engine) BackupToFile(dstPath string) error {
	return copyDBFile(e.db, e.dbPath, dstPath)
}

// GetDashboard returns monthly summary + due-date reminders for (year, month).
func (e *Engine) GetDashboard(year, month int) (string, error) {
	d, err := getDashboardData(e.db, year, month, time.Now())
	if err != nil {
		return "", err
	}
	return toJSON(d)
}

// GetPeriodDashboard returns year, month, or week summary + breakdown bars for Beranda.
func (e *Engine) GetPeriodDashboard(mode string, year, month int, refDate string) (string, error) {
	d, err := getPeriodDashboard(e.db, mode, year, month, refDate, time.Now())
	if err != nil {
		return "", err
	}
	return toJSON(d)
}

// GetCustomers returns customers joined with monthly bill status for (year, month).
func (e *Engine) GetCustomers(year, month int, query, statusFilter string) (string, error) {
	list, err := getCustomersForPeriod(e.db, year, month, query, statusFilter, time.Now())
	if err != nil {
		return "", err
	}
	return toJSON(list)
}

// GetCustomerHistory returns 12 months of bills for one customer.
func (e *Engine) GetCustomerHistory(customerID int64, year int) (string, error) {
	rows, err := e.db.Query(`
		SELECT year, month, amount_due, amount_paid, paid_date, status, notes
		FROM monthly_bills
		WHERE customer_id = ? AND year = ?
		ORDER BY month ASC
	`, customerID, year)
	if err != nil {
		return "", err
	}
	defer rows.Close()
	out := make([]BillHistoryItem, 0)
	for rows.Next() {
		var h BillHistoryItem
		if err := rows.Scan(&h.Year, &h.Month, &h.AmountDue, &h.AmountPaid, &h.PaidDate, &h.Status, &h.Notes); err != nil {
			return "", err
		}
		out = append(out, h)
	}
	if err := rows.Err(); err != nil {
		return "", err
	}
	return toJSON(out)
}

// AddCustomer creates a new customer record.
func (e *Engine) AddCustomer(name string, defaultAmount int64, dueDay int, status, notes string) (int64, error) {
	name = strings.TrimSpace(name)
	if name == "" {
		return 0, fmt.Errorf("nama pelanggan wajib diisi")
	}
	if status == "" {
		status = "active"
	}
	var maxOrder int
	_ = e.db.QueryRow(`SELECT COALESCE(MAX(sort_order), 0) FROM customers`).Scan(&maxOrder)
	res, err := e.db.Exec(
		`INSERT INTO customers(sort_order, name, default_amount, due_day, status, notes) VALUES(?, ?, ?, ?, ?, ?)`,
		maxOrder+1, name, defaultAmount, dueDay, status, strings.TrimSpace(notes),
	)
	if err != nil {
		return 0, err
	}
	return res.LastInsertId()
}

// UpdateCustomer edits customer master data (default tariff, due day, active/paused/inactive).
func (e *Engine) UpdateCustomer(id int64, name string, defaultAmount int64, dueDay int, status, notes string) error {
	name = strings.TrimSpace(name)
	if name == "" {
		return fmt.Errorf("nama pelanggan wajib diisi")
	}
	_, err := e.db.Exec(
		`UPDATE customers SET name=?, default_amount=?, due_day=?, status=?, notes=? WHERE id=?`,
		name, defaultAmount, dueDay, status, strings.TrimSpace(notes), id,
	)
	return err
}

// SaveMonthlyBill records payment or status change for a single customer in a specific month without overwriting other months.
func (e *Engine) SaveMonthlyBill(customerID int64, year, month int, amount int64, paidDate, status, notes string) error {
	if month < 1 || month > 12 {
		return fmt.Errorf("bulan tidak valid")
	}
	paidAmt := int64(0)
	if status == "paid" {
		paidAmt = amount
		if strings.TrimSpace(paidDate) == "" {
			paidDate = time.Now().Format("2006-01-02")
		}
	} else {
		paidDate = ""
	}
	_, err := e.db.Exec(`
		INSERT INTO monthly_bills(customer_id, year, month, amount_due, amount_paid, paid_date, status, notes)
		VALUES(?, ?, ?, ?, ?, ?, ?, ?)
		ON CONFLICT(customer_id, year, month) DO UPDATE SET
			amount_due = excluded.amount_due,
			amount_paid = excluded.amount_paid,
			paid_date = excluded.paid_date,
			status = excluded.status,
			notes = excluded.notes
	`, customerID, year, month, amount, paidAmt, paidDate, status, strings.TrimSpace(notes))
	return err
}

// GetVoucherOverview returns agent summaries, recent deposits, and 12-month chart data.
func (e *Engine) GetVoucherOverview(year, month int) (string, error) {
	v, err := getVoucherOverview(e.db, year, month)
	if err != nil {
		return "", err
	}
	return toJSON(v)
}

// GetAllAgents returns all voucher agents (including inactive/unnamed ones for editing).
func (e *Engine) GetAllAgents() (string, error) {
	rows, err := e.db.Query(`SELECT id, name, is_active, notes FROM voucher_agents ORDER BY is_active DESC, name ASC, id ASC`)
	if err != nil {
		return "", err
	}
	defer rows.Close()
	out := make([]AgentSummaryDTO, 0)
	for rows.Next() {
		var a AgentSummaryDTO
		var act int
		if err := rows.Scan(&a.ID, &a.Name, &act, &a.Notes); err != nil {
			return "", err
		}
		a.IsActive = act == 1
		out = append(out, a)
	}
	if err := rows.Err(); err != nil {
		return "", err
	}
	return toJSON(out)
}

// SaveAgent creates (id==0) or updates (id>0) a voucher agent.
func (e *Engine) SaveAgent(id int64, name string, isActive bool, notes string) (int64, error) {
	name = strings.ToUpper(strings.TrimSpace(name))
	actInt := 0
	if isActive {
		actInt = 1
	}
	if id == 0 {
		if name == "" {
			return 0, fmt.Errorf("nama agen wajib diisi")
		}
		res, err := e.db.Exec(
			`INSERT INTO voucher_agents(name, col_key, is_active, notes) VALUES(?, ?, ?, ?)`,
			name, name, actInt, strings.TrimSpace(notes),
		)
		if err != nil {
			return 0, err
		}
		return res.LastInsertId()
	}
	colKey := name
	if colKey == "" {
		colKey = fmt.Sprintf("__EMPTY_ID_%d", id)
	}
	if _, err := e.db.Exec(
		`UPDATE voucher_agents SET name=?, col_key=?, is_active=?, notes=? WHERE id=?`,
		name, colKey, actInt, strings.TrimSpace(notes), id,
	); err != nil {
		return 0, err
	}
	return id, nil
}

// AddVoucherDeposit records a voucher agent deposit.
func (e *Engine) AddVoucherDeposit(agentID int64, depositDate string, amount int64, notes string) (int64, error) {
	if amount <= 0 {
		return 0, fmt.Errorf("nominal setoran harus lebih dari 0")
	}
	t, err := time.Parse("2006-01-02", strings.TrimSpace(depositDate))
	if err != nil {
		t = time.Now()
		depositDate = t.Format("2006-01-02")
	}
	res, err := e.db.Exec(
		`INSERT INTO voucher_deposits(agent_id, deposit_date, year, month, amount, notes) VALUES(?, ?, ?, ?, ?, ?)`,
		agentID, depositDate, t.Year(), int(t.Month()), amount, strings.TrimSpace(notes),
	)
	if err != nil {
		return 0, err
	}
	return res.LastInsertId()
}

// UpdateVoucherDeposit updates an existing voucher agent deposit.
func (e *Engine) UpdateVoucherDeposit(id, agentID int64, depositDate string, amount int64, notes string) error {
	if amount <= 0 {
		return fmt.Errorf("nominal setoran harus lebih dari 0")
	}
	t, err := time.Parse("2006-01-02", strings.TrimSpace(depositDate))
	if err != nil {
		return fmt.Errorf("format tanggal harus YYYY-MM-DD")
	}
	_, err = e.db.Exec(
		`UPDATE voucher_deposits SET agent_id=?, deposit_date=?, year=?, month=?, amount=?, notes=? WHERE id=?`,
		agentID, t.Format("2006-01-02"), t.Year(), int(t.Month()), amount, strings.TrimSpace(notes), id,
	)
	return err
}

// DeleteVoucherDeposit removes a deposit entry.
func (e *Engine) DeleteVoucherDeposit(id int64) error {
	_, err := e.db.Exec(`DELETE FROM voucher_deposits WHERE id=?`, id)
	return err
}

// GetCashflow returns combined income, categorized expense groups, and month notes.
func (e *Engine) GetCashflow(year, month int, expenseGroup string) (string, error) {
	cf, err := getCashflowData(e.db, year, month, expenseGroup)
	if err != nil {
		return "", err
	}
	return toJSON(cf)
}

// AddExpense records one expense item.
func (e *Engine) AddExpense(categoryID int64, expenseDate string, amount int64, notes string) (int64, error) {
	if amount <= 0 {
		return 0, fmt.Errorf("nominal pengeluaran harus lebih dari 0")
	}
	t, err := time.Parse("2006-01-02", strings.TrimSpace(expenseDate))
	if err != nil {
		t = time.Now()
		expenseDate = t.Format("2006-01-02")
	}
	res, err := e.db.Exec(
		`INSERT INTO expenses(category_id, expense_date, year, month, amount, notes) VALUES(?, ?, ?, ?, ?, ?)`,
		categoryID, expenseDate, t.Year(), int(t.Month()), amount, strings.TrimSpace(notes),
	)
	if err != nil {
		return 0, err
	}
	return res.LastInsertId()
}

// DeleteExpense removes one expense item.
func (e *Engine) DeleteExpense(id int64) error {
	_, err := e.db.Exec(`DELETE FROM expenses WHERE id=?`, id)
	return err
}

// AddExpenseCategory creates a custom expense category.
func (e *Engine) AddExpenseCategory(name, groupType string) (int64, error) {
	name = strings.TrimSpace(name)
	if name == "" {
		return 0, fmt.Errorf("nama kategori wajib diisi")
	}
	if groupType != "operasional" && groupType != "rumah" && groupType != "lainnya" {
		groupType = "lainnya"
	}
	var maxOrder int
	_ = e.db.QueryRow(`SELECT COALESCE(MAX(sort_order),0) FROM expense_categories`).Scan(&maxOrder)
	res, err := e.db.Exec(
		`INSERT INTO expense_categories(name, group_type, sort_order) VALUES(?, ?, ?)`,
		name, groupType, maxOrder+1,
	)
	if err != nil {
		return 0, err
	}
	return res.LastInsertId()
}

// SaveMonthNote saves or clears a free-text note for a specific month (e.g., "token citra 450").
func (e *Engine) SaveMonthNote(year, month int, note string) error {
	note = strings.TrimSpace(note)
	if note == "" {
		_, err := e.db.Exec(`DELETE FROM month_notes WHERE year=? AND month=?`, year, month)
		return err
	}
	_, err := e.db.Exec(
		`INSERT INTO month_notes(year, month, note) VALUES(?, ?, ?) ON CONFLICT(year, month) DO UPDATE SET note = excluded.note`,
		year, month, note,
	)
	return err
}

// GetSettings returns reminder and theme preferences.
func (e *Engine) GetSettings() (string, error) {
	s := SettingsDTO{ReminderH3: true, ReminderH0: true, ReminderH1: true, ReminderTime: "08:00", Theme: "light"}
	rows, err := e.db.Query(`SELECT key, value FROM settings`)
	if err != nil {
		return "", err
	}
	defer rows.Close()
	for rows.Next() {
		var k, v string
		if err := rows.Scan(&k, &v); err != nil {
			return "", err
		}
		switch k {
		case "reminder_h3":
			s.ReminderH3 = v == "1"
		case "reminder_h0":
			s.ReminderH0 = v == "1"
		case "reminder_h1":
			s.ReminderH1 = v == "1"
		case "reminder_time":
			if v != "" {
				s.ReminderTime = v
			}
		case "theme":
			if v == "dark" || v == "light" {
				s.Theme = v
			}
		}
	}
	if err := rows.Err(); err != nil {
		return "", err
	}
	return toJSON(s)
}

// SaveSettings updates reminder and theme settings.
func (e *Engine) SaveSettings(h3, h0, h1 bool, reminderTime, theme string) error {
	boolStr := func(b bool) string {
		if b {
			return "1"
		}
		return "0"
	}
	if theme != "dark" {
		theme = "light"
	}
	if reminderTime == "" {
		reminderTime = "08:00"
	}
	pairs := map[string]string{
		"reminder_h3":   boolStr(h3),
		"reminder_h0":   boolStr(h0),
		"reminder_h1":   boolStr(h1),
		"reminder_time": reminderTime,
		"theme":         theme,
	}
	for k, v := range pairs {
		if _, err := e.db.Exec(`INSERT OR REPLACE INTO settings(key, value) VALUES(?, ?)`, k, v); err != nil {
			return err
		}
	}
	return nil
}

// GetDueRemindersSummary returns concise notification text for Android AlarmManager/WorkManager.
// If there are no matching due customers for today, returns empty string.
func (e *Engine) GetDueRemindersSummary(dateISO string) (string, error) {
	now := time.Now()
	if strings.TrimSpace(dateISO) != "" {
		if parsed, err := time.Parse("2006-01-02", dateISO); err == nil {
			now = parsed
		}
	}
	var h3, h0, h1 string
	_ = e.db.QueryRow(`SELECT value FROM settings WHERE key='reminder_h3'`).Scan(&h3)
	_ = e.db.QueryRow(`SELECT value FROM settings WHERE key='reminder_h0'`).Scan(&h0)
	_ = e.db.QueryRow(`SELECT value FROM settings WHERE key='reminder_h1'`).Scan(&h1)

	d, err := getDashboardData(e.db, now.Year(), int(now.Month()), now)
	if err != nil {
		return "", err
	}
	var overdue, today, soon int
	for _, it := range d.DueReminders {
		if it.DaysDiff < 0 && h1 == "1" {
			overdue++
		} else if it.DaysDiff == 0 && h0 == "1" {
			today++
		} else if it.DaysDiff > 0 && it.DaysDiff <= 3 && h3 == "1" {
			soon++
		}
	}
	var parts []string
	if overdue > 0 {
		parts = append(parts, strconv.Itoa(overdue)+" telat bayar")
	}
	if today > 0 {
		parts = append(parts, strconv.Itoa(today)+" jatuh tempo hari ini")
	}
	if soon > 0 {
		parts = append(parts, strconv.Itoa(soon)+" jatuh tempo <= 3 hari")
	}
	if len(parts) == 0 {
		return "", nil
	}
	return "Tagihan WiFi: " + strings.Join(parts, ", ") + ".", nil
}
