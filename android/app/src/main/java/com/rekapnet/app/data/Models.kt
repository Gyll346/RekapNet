package com.rekapnet.app.data

data class DueItem(
    val customerId: Long,
    val name: String,
    val dueDay: Int,
    val amount: Long,
    val daysDiff: Int,
    val status: String,
)

data class PeriodBar(
    val key: String,
    val label: String,
    val detail: String,
    val income: Long,
    val out: Long,
)

data class PeriodDashboardData(
    val mode: String, // year | month | week
    val year: Int,
    val month: Int,
    val startDate: String,
    val endDate: String,
    val label: String,
    val monthlyIn: Long,
    val voucherIn: Long,
    val expenseTotal: Long,
    val expenseOps: Long,
    val expenseHome: Long,
    val paidCount: Int,
    val unpaidCount: Int,
    val inactiveCount: Int,
    val customerCount: Int,
    val depositCount: Int,
    val monthNote: String,
    val dueReminders: List<DueItem>,
    val hasAnyData: Boolean,
    val availableYears: List<Int>,
    val breakdown: List<PeriodBar>,
)

data class DashboardData(
    val year: Int,
    val month: Int,
    val monthlyIn: Long,
    val voucherIn: Long,
    val expenseTotal: Long,
    val expenseOps: Long,
    val expenseHome: Long,
    val paidCount: Int,
    val unpaidCount: Int,
    val inactiveCount: Int,
    val customerCount: Int,
    val depositCount: Int,
    val monthNote: String,
    val dueReminders: List<DueItem>,
    val hasAnyData: Boolean,
)

data class CustomerRow(
    val id: Long,
    val sortOrder: Int,
    val name: String,
    val defaultAmount: Long,
    val dueDay: Int,
    val customerState: String,
    val billStatus: String,
    val amount: Long,
    val paidDate: String,
    val notes: String,
    val billNotes: String,
)

data class BillHistoryItem(
    val year: Int,
    val month: Int,
    val amountDue: Long,
    val amountPaid: Long,
    val paidDate: String,
    val status: String,
    val notes: String,
)

data class AgentSummary(
    val id: Long,
    val name: String,
    val isActive: Boolean,
    val notes: String,
    val count: Int,
    val total: Long,
)

data class DepositItem(
    val id: Long,
    val agentId: Long,
    val agentName: String,
    val date: String,
    val amount: Long,
    val notes: String,
)

data class MonthTotal(val month: Int, val total: Long)

data class VoucherOverview(
    val year: Int,
    val month: Int,
    val monthTotal: Long,
    val depositDays: Int,
    val yearTotal: Long,
    val agents: List<AgentSummary>,
    val deposits: List<DepositItem>,
    val monthlyChart: List<MonthTotal>,
)

data class ExpenseCategory(val id: Long, val name: String, val groupType: String)

data class ExpenseItem(
    val id: Long,
    val date: String,
    val amount: Long,
    val notes: String,
    val categoryId: Long,
    val categoryName: String,
    val groupType: String,
)

data class ExpenseGroup(
    val categoryId: Long,
    val categoryName: String,
    val groupType: String,
    val total: Long,
    val items: List<ExpenseItem>,
)

data class CashflowData(
    val year: Int,
    val month: Int,
    val monthlyIn: Long,
    val voucherIn: Long,
    val expenseOps: Long,
    val expenseHome: Long,
    val expenseOther: Long,
    val monthNote: String,
    val categories: List<ExpenseCategory>,
    val groups: List<ExpenseGroup>,
)

data class AppSettings(
    val reminderH3: Boolean = true,
    val reminderH0: Boolean = true,
    val reminderH1: Boolean = true,
    val reminderTime: String = "08:00",
    val theme: String = "light",
)

data class ImportResult(
    val customers: Int,
    val monthlyBills: Int,
    val monthlyTotal: Long,
    val voucherAgents: Int,
    val voucherEntries: Int,
    val voucherTotal: Long,
    val expenseEntries: Int,
    val expenseTotal: Long,
    val monthNotes: Int,
)
