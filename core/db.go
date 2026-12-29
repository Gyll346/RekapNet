package core

import (
	"database/sql"
	"fmt"
	"io"
	"os"
	"path/filepath"

	_ "modernc.org/sqlite"
)

func openDB(dbPath string) (*sql.DB, error) {
	if err := os.MkdirAll(filepath.Dir(dbPath), 0o755); err != nil {
		return nil, fmt.Errorf("create db dir: %w", err)
	}
	db, err := sql.Open("sqlite", dbPath)
	if err != nil {
		return nil, fmt.Errorf("open sqlite: %w", err)
	}
	// Single connection prevents SQLITE_BUSY on mobile single-writer usage.
	db.SetMaxOpenConns(1)

	pragmas := []string{
		"PRAGMA foreign_keys = ON;",
		"PRAGMA journal_mode = WAL;",
		"PRAGMA busy_timeout = 5000;",
	}
	for _, p := range pragmas {
		if _, err := db.Exec(p); err != nil {
			_ = db.Close()
			return nil, fmt.Errorf("pragma %s: %w", p, err)
		}
	}

	if err := migrate(db); err != nil {
		_ = db.Close()
		return nil, err
	}
	return db, nil
}

func migrate(db *sql.DB) error {
	schema := `
CREATE TABLE IF NOT EXISTS customers (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	sort_order INTEGER NOT NULL DEFAULT 0,
	name TEXT NOT NULL,
	default_amount INTEGER NOT NULL DEFAULT 0,
	due_day INTEGER NOT NULL DEFAULT 0,
	status TEXT NOT NULL DEFAULT 'active',
	notes TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS monthly_bills (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	customer_id INTEGER NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
	year INTEGER NOT NULL,
	month INTEGER NOT NULL,
	amount_due INTEGER NOT NULL DEFAULT 0,
	amount_paid INTEGER NOT NULL DEFAULT 0,
	paid_date TEXT NOT NULL DEFAULT '',
	status TEXT NOT NULL DEFAULT 'unpaid',
	notes TEXT NOT NULL DEFAULT '',
	UNIQUE(customer_id, year, month)
);

CREATE TABLE IF NOT EXISTS voucher_agents (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	name TEXT NOT NULL DEFAULT '',
	col_key TEXT NOT NULL UNIQUE,
	is_active INTEGER NOT NULL DEFAULT 1,
	notes TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS voucher_deposits (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	agent_id INTEGER NOT NULL REFERENCES voucher_agents(id) ON DELETE CASCADE,
	deposit_date TEXT NOT NULL,
	year INTEGER NOT NULL,
	month INTEGER NOT NULL,
	amount INTEGER NOT NULL,
	notes TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS expense_categories (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	name TEXT NOT NULL UNIQUE,
	group_type TEXT NOT NULL DEFAULT 'operasional',
	sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS expenses (
	id INTEGER PRIMARY KEY AUTOINCREMENT,
	category_id INTEGER NOT NULL REFERENCES expense_categories(id),
	expense_date TEXT NOT NULL,
	year INTEGER NOT NULL,
	month INTEGER NOT NULL,
	amount INTEGER NOT NULL,
	notes TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS month_notes (
	year INTEGER NOT NULL,
	month INTEGER NOT NULL,
	note TEXT NOT NULL DEFAULT '',
	PRIMARY KEY (year, month)
);

CREATE TABLE IF NOT EXISTS settings (
	key TEXT PRIMARY KEY,
	value TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_bills_period ON monthly_bills(year, month);
CREATE INDEX IF NOT EXISTS idx_deposits_period ON voucher_deposits(year, month);
CREATE INDEX IF NOT EXISTS idx_expenses_period ON expenses(year, month);
`
	if _, err := db.Exec(schema); err != nil {
		return fmt.Errorf("migrate schema: %w", err)
	}

	if err := seedDefaults(db); err != nil {
		return err
	}
	return nil
}

func seedDefaults(db *sql.DB) error {
	cats := []struct {
		name  string
		group string
		order int
	}{
		{"Bayar ISP", "operasional", 1},
		{"Bayar VPN", "operasional", 2},
		{"Alat", "operasional", 3},
		{"Upah Teknisi", "operasional", 4},
		{"Rumah", "rumah", 5},
		{"PDAM", "rumah", 6},
		{"Listrik", "rumah", 7},
		{"Lain-lain", "lainnya", 8},
	}
	for _, c := range cats {
		if _, err := db.Exec(
			`INSERT OR IGNORE INTO expense_categories(name, group_type, sort_order) VALUES(?, ?, ?)`,
			c.name, c.group, c.order,
		); err != nil {
			return fmt.Errorf("seed category %s: %w", c.name, err)
		}
	}

	defaults := map[string]string{
		"reminder_h3":   "1",
		"reminder_h0":   "1",
		"reminder_h1":   "1",
		"reminder_time": "08:00",
		"theme":         "light",
	}
	for k, v := range defaults {
		if _, err := db.Exec(`INSERT OR IGNORE INTO settings(key, value) VALUES(?, ?)`, k, v); err != nil {
			return fmt.Errorf("seed setting %s: %w", k, err)
		}
	}
	return nil
}

func copyDBFile(db *sql.DB, srcPath, dstPath string) error {
	if _, err := db.Exec("PRAGMA wal_checkpoint(FULL);"); err != nil {
		return fmt.Errorf("wal checkpoint: %w", err)
	}
	if err := os.MkdirAll(filepath.Dir(dstPath), 0o755); err != nil {
		return fmt.Errorf("create backup dir: %w", err)
	}
	in, err := os.Open(srcPath)
	if err != nil {
		return fmt.Errorf("open source db: %w", err)
	}
	defer in.Close()

	out, err := os.Create(dstPath)
	if err != nil {
		return fmt.Errorf("create backup file: %w", err)
	}
	if _, err := io.Copy(out, in); err != nil {
		_ = out.Close()
		return fmt.Errorf("copy db: %w", err)
	}
	return out.Close()
}
