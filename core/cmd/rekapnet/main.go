package main

import (
	"bufio"
	"encoding/json"
	"flag"
	"fmt"
	"os"
	"time"

	"rekapnet/core"
)

type request struct {
	Cmd          string `json:"cmd"`
	ID           int64  `json:"id"`
	CustomerID   int64  `json:"customerId"`
	AgentID      int64  `json:"agentId"`
	CategoryID   int64  `json:"categoryId"`
	Mode         string `json:"mode"`
	Year         int    `json:"year"`
	Month        int    `json:"month"`
	Amount       int64  `json:"amount"`
	DueDay       int    `json:"dueDay"`
	Name         string `json:"name"`
	Status       string `json:"status"`
	Query        string `json:"query"`
	ExpenseGroup string `json:"expenseGroup"`
	GroupType    string `json:"groupType"`
	Date         string `json:"date"`
	Notes        string `json:"notes"`
	Path         string `json:"path"`
	IsActive     bool   `json:"isActive"`
	ReminderH3   bool   `json:"reminderH3"`
	ReminderH0   bool   `json:"reminderH0"`
	ReminderH1   bool   `json:"reminderH1"`
	ReminderTime string `json:"reminderTime"`
	Theme        string `json:"theme"`
}

type response struct {
	OK    bool   `json:"ok"`
	Data  string `json:"data,omitempty"`
	Error string `json:"error,omitempty"`
}

func dispatch(eng *core.Engine, req request) response {
	switch req.Cmd {
	case "is_seeded":
		if eng.IsSeeded() {
			return response{OK: true, Data: "1"}
		}
		return response{OK: true, Data: "0"}
	case "import_excel_file":
		s, err := eng.ImportExcelFile(req.Path)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "export_excel_file":
		b, err := eng.ExportExcelBytes(req.Year)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		if err := os.WriteFile(req.Path, b, 0o600); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "backup_to_file":
		if err := eng.BackupToFile(req.Path); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "get_dashboard":
		s, err := eng.GetDashboard(req.Year, req.Month)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "get_period_dashboard":
		s, err := eng.GetPeriodDashboard(req.Mode, req.Year, req.Month, req.Date)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "get_customers":
		s, err := eng.GetCustomers(req.Year, req.Month, req.Query, req.Status)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "get_customer_history":
		s, err := eng.GetCustomerHistory(req.CustomerID, req.Year)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "add_customer":
		id, err := eng.AddCustomer(req.Name, req.Amount, req.DueDay, req.Status, req.Notes)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: fmt.Sprintf("%d", id)}
	case "update_customer":
		if err := eng.UpdateCustomer(req.ID, req.Name, req.Amount, req.DueDay, req.Status, req.Notes); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "save_monthly_bill":
		if err := eng.SaveMonthlyBill(req.CustomerID, req.Year, req.Month, req.Amount, req.Date, req.Status, req.Notes); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "get_voucher_overview":
		s, err := eng.GetVoucherOverview(req.Year, req.Month)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "get_all_agents":
		s, err := eng.GetAllAgents()
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "save_agent":
		id, err := eng.SaveAgent(req.ID, req.Name, req.IsActive, req.Notes)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: fmt.Sprintf("%d", id)}
	case "add_voucher_deposit":
		id, err := eng.AddVoucherDeposit(req.AgentID, req.Date, req.Amount, req.Notes)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: fmt.Sprintf("%d", id)}
	case "update_voucher_deposit":
		if err := eng.UpdateVoucherDeposit(req.ID, req.AgentID, req.Date, req.Amount, req.Notes); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "delete_voucher_deposit":
		if err := eng.DeleteVoucherDeposit(req.ID); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "get_cashflow":
		s, err := eng.GetCashflow(req.Year, req.Month, req.ExpenseGroup)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "add_expense":
		id, err := eng.AddExpense(req.CategoryID, req.Date, req.Amount, req.Notes)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: fmt.Sprintf("%d", id)}
	case "delete_expense":
		if err := eng.DeleteExpense(req.ID); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "add_expense_category":
		id, err := eng.AddExpenseCategory(req.Name, req.GroupType)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: fmt.Sprintf("%d", id)}
	case "save_month_note":
		if err := eng.SaveMonthNote(req.Year, req.Month, req.Notes); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "get_settings":
		s, err := eng.GetSettings()
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	case "save_settings":
		if err := eng.SaveSettings(req.ReminderH3, req.ReminderH0, req.ReminderH1, req.ReminderTime, req.Theme); err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: "ok"}
	case "due_reminders_summary":
		dt := req.Date
		if dt == "" {
			dt = time.Now().Format("2006-01-02")
		}
		s, err := eng.GetDueRemindersSummary(dt)
		if err != nil {
			return response{OK: false, Error: err.Error()}
		}
		return response{OK: true, Data: s}
	default:
		return response{OK: false, Error: "unknown cmd: " + req.Cmd}
	}
}

func main() {
	dbPath := flag.String("db", "", "path to sqlite database")
	oneShot := flag.String("cmd", "", "optional single command to run and exit")
	dateArg := flag.String("date", "", "optional YYYY-MM-DD for due_reminders_summary")
	flag.Parse()

	if *dbPath == "" {
		fmt.Fprintln(os.Stderr, "missing --db")
		os.Exit(2)
	}

	eng, err := core.Open(*dbPath)
	if err != nil {
		b, _ := json.Marshal(response{OK: false, Error: err.Error()})
		fmt.Println(string(b))
		os.Exit(1)
	}
	defer eng.Close()

	if *oneShot != "" {
		res := dispatch(eng, request{Cmd: *oneShot, Date: *dateArg})
		b, _ := json.Marshal(res)
		fmt.Println(string(b))
		return
	}

	scanner := bufio.NewScanner(os.Stdin)
	// Allow large paths/notes cleanly (up to 4 MB per line).
	scanner.Buffer(make([]byte, 64*1024), 4*1024*1024)
	enc := json.NewEncoder(os.Stdout)
	for scanner.Scan() {
		line := scanner.Bytes()
		if len(line) == 0 {
			continue
		}
		var req request
		if err := json.Unmarshal(line, &req); err != nil {
			_ = enc.Encode(response{OK: false, Error: err.Error()})
			continue
		}
		_ = enc.Encode(dispatch(eng, req))
	}
}
