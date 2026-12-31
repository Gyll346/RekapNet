package com.rekapnet.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Pure-Go stdio JSON bridge to nativeLibraryDir/librekapnet.so (no NDK, no TCP port).
 */
class EngineBridge(private val context: Context) {
    private val dbFile = File(context.filesDir, "rekapnet.db")
    private val binFile: File by lazy {
        File(context.applicationInfo.nativeLibraryDir, "librekapnet.so")
    }

    private var proc: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    @Synchronized
    private fun ensureProcess() {
        val p = proc
        if (p != null && p.isAlive && writer != null && reader != null) return
        closeProcess()
        dbFile.parentFile?.mkdirs()
        val pb = ProcessBuilder(binFile.absolutePath, "--db=${dbFile.absolutePath}")
            .redirectErrorStream(false)
        val started = pb.start()
        proc = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream, Charsets.UTF_8))
        reader = BufferedReader(InputStreamReader(started.inputStream, Charsets.UTF_8))
    }

    @Synchronized
    private fun closeProcess() {
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        runCatching { proc?.destroy() }
        writer = null
        reader = null
        proc = null
    }

    @Synchronized
    private fun call(req: JSONObject): String {
        var lastErr: Exception? = null
        for (attempt in 0..1) {
            try {
                ensureProcess()
                val w = writer ?: error("bridge writer unavailable")
                val r = reader ?: error("bridge reader unavailable")
                w.write(req.toString())
                w.newLine()
                w.flush()
                val line = r.readLine() ?: error("Go engine exited unexpectedly")
                val resp = JSONObject(line)
                if (!resp.optBoolean("ok", false)) {
                    error(resp.optString("error", "Kesalahan pada engine RekapNet"))
                }
                return resp.optString("data", "")
            } catch (e: Exception) {
                lastErr = e
                closeProcess()
                // Only retry on broken pipe/restart, not validation errors returned as ok=false.
                if (e is IllegalStateException && e.message != "Go engine exited unexpectedly") {
                    throw e
                }
            }
        }
        throw lastErr ?: IllegalStateException("Gagal menghubungi engine")
    }

    fun ensureSeededFromAssets() {
        val seeded = call(JSONObject().put("cmd", "is_seeded")) == "1"
        if (!seeded) {
            val tmp = File(context.cacheDir, "seed_2026.xlsx")
            context.assets.open("seed_2026.xlsx").use { inp ->
                tmp.outputStream().use { out -> inp.copyTo(out) }
            }
            try {
                call(JSONObject().put("cmd", "import_excel_file").put("path", tmp.absolutePath))
            } finally {
                tmp.delete()
            }
        }
    }

    fun importExcelBytes(bytes: ByteArray): ImportResult {
        val tmp = File(context.cacheDir, "import_${System.currentTimeMillis()}.xlsx")
        tmp.writeBytes(bytes)
        val raw = try {
            call(JSONObject().put("cmd", "import_excel_file").put("path", tmp.absolutePath))
        } finally {
            tmp.delete()
        }
        val o = JSONObject(raw)
        return ImportResult(
            customers = o.optInt("customers"),
            monthlyBills = o.optInt("monthlyBills"),
            monthlyTotal = o.optLong("monthlyTotal"),
            voucherAgents = o.optInt("voucherAgents"),
            voucherEntries = o.optInt("voucherEntries"),
            voucherTotal = o.optLong("voucherTotal"),
            expenseEntries = o.optInt("expenseEntries"),
            expenseTotal = o.optLong("expenseTotal"),
            monthNotes = o.optInt("monthNotes"),
        )
    }

    fun exportExcelBytes(year: Int): ByteArray {
        val tmp = File(context.cacheDir, "export_${year}_${System.currentTimeMillis()}.xlsx")
        return try {
            call(JSONObject().put("cmd", "export_excel_file").put("year", year).put("path", tmp.absolutePath))
            tmp.readBytes()
        } finally {
            tmp.delete()
        }
    }

    fun backupToFile(dstPath: String) {
        call(JSONObject().put("cmd", "backup_to_file").put("path", dstPath))
    }

    fun getDatabaseFile(): File = dbFile

    fun getPeriodDashboard(mode: String, year: Int, month: Int, refDate: String = ""): PeriodDashboardData {
        val req = JSONObject()
            .put("cmd", "get_period_dashboard")
            .put("mode", mode)
            .put("year", year)
            .put("month", month)
            .put("date", refDate)
        val o = JSONObject(call(req))
        val dueArr = o.optJSONArray("dueReminders") ?: JSONArray()
        val due = (0 until dueArr.length()).map { i ->
            val d = dueArr.getJSONObject(i)
            DueItem(
                customerId = d.optLong("customerId"),
                name = d.optString("name"),
                dueDay = d.optInt("dueDay"),
                amount = d.optLong("amount"),
                daysDiff = d.optInt("daysDiff"),
                status = d.optString("status"),
            )
        }
        val yrArr = o.optJSONArray("availableYears") ?: JSONArray()
        val years = (0 until yrArr.length()).map { i -> yrArr.optInt(i) }
        val brArr = o.optJSONArray("breakdown") ?: JSONArray()
        val bars = (0 until brArr.length()).map { i ->
            val b = brArr.getJSONObject(i)
            PeriodBar(
                key = b.optString("key"),
                label = b.optString("label"),
                detail = b.optString("detail"),
                income = b.optLong("income"),
                out = b.optLong("out"),
            )
        }
        return PeriodDashboardData(
            mode = o.optString("mode", mode),
            year = o.optInt("year", year),
            month = o.optInt("month", month),
            startDate = o.optString("startDate"),
            endDate = o.optString("endDate"),
            label = o.optString("label"),
            monthlyIn = o.optLong("monthlyIn"),
            voucherIn = o.optLong("voucherIn"),
            expenseTotal = o.optLong("expenseTotal"),
            expenseOps = o.optLong("expenseOps"),
            expenseHome = o.optLong("expenseHome"),
            paidCount = o.optInt("paidCount"),
            unpaidCount = o.optInt("unpaidCount"),
            inactiveCount = o.optInt("inactiveCount"),
            customerCount = o.optInt("customerCount"),
            depositCount = o.optInt("depositCount"),
            monthNote = o.optString("monthNote"),
            dueReminders = due,
            hasAnyData = o.optBoolean("hasAnyData"),
            availableYears = years.ifEmpty { listOf(year) },
            breakdown = bars,
        )
    }

    fun getDashboard(year: Int, month: Int): DashboardData {
        val o = JSONObject(call(JSONObject().put("cmd", "get_dashboard").put("year", year).put("month", month)))
        val dueArr = o.optJSONArray("dueReminders") ?: JSONArray()
        val due = (0 until dueArr.length()).map { i ->
            val d = dueArr.getJSONObject(i)
            DueItem(
                customerId = d.optLong("customerId"),
                name = d.optString("name"),
                dueDay = d.optInt("dueDay"),
                amount = d.optLong("amount"),
                daysDiff = d.optInt("daysDiff"),
                status = d.optString("status"),
            )
        }
        return DashboardData(
            year = o.optInt("year"),
            month = o.optInt("month"),
            monthlyIn = o.optLong("monthlyIn"),
            voucherIn = o.optLong("voucherIn"),
            expenseTotal = o.optLong("expenseTotal"),
            expenseOps = o.optLong("expenseOps"),
            expenseHome = o.optLong("expenseHome"),
            paidCount = o.optInt("paidCount"),
            unpaidCount = o.optInt("unpaidCount"),
            inactiveCount = o.optInt("inactiveCount"),
            customerCount = o.optInt("customerCount"),
            depositCount = o.optInt("depositCount"),
            monthNote = o.optString("monthNote"),
            dueReminders = due,
            hasAnyData = o.optBoolean("hasAnyData"),
        )
    }

    fun getCustomers(year: Int, month: Int, query: String, statusFilter: String): List<CustomerRow> {
        val req = JSONObject()
            .put("cmd", "get_customers")
            .put("year", year)
            .put("month", month)
            .put("query", query)
            .put("status", statusFilter)
        val arr = JSONArray(call(req))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CustomerRow(
                id = o.optLong("id"),
                sortOrder = o.optInt("sortOrder"),
                name = o.optString("name"),
                defaultAmount = o.optLong("defaultAmount"),
                dueDay = o.optInt("dueDay"),
                customerState = o.optString("customerState"),
                billStatus = o.optString("billStatus"),
                amount = o.optLong("amount"),
                paidDate = o.optString("paidDate"),
                notes = o.optString("notes"),
                billNotes = o.optString("billNotes"),
            )
        }
    }

    fun getCustomerHistory(customerId: Long, year: Int): List<BillHistoryItem> {
        val req = JSONObject().put("cmd", "get_customer_history").put("customerId", customerId).put("year", year)
        val arr = JSONArray(call(req))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            BillHistoryItem(
                year = o.optInt("year"),
                month = o.optInt("month"),
                amountDue = o.optLong("amountDue"),
                amountPaid = o.optLong("amountPaid"),
                paidDate = o.optString("paidDate"),
                status = o.optString("status"),
                notes = o.optString("notes"),
            )
        }
    }

    fun addCustomer(name: String, defaultAmount: Long, dueDay: Int, status: String, notes: String): Long {
        val req = JSONObject()
            .put("cmd", "add_customer")
            .put("name", name)
            .put("amount", defaultAmount)
            .put("dueDay", dueDay)
            .put("status", status)
            .put("notes", notes)
        return call(req).toLong()
    }

    fun updateCustomer(id: Long, name: String, defaultAmount: Long, dueDay: Int, status: String, notes: String) {
        val req = JSONObject()
            .put("cmd", "update_customer")
            .put("id", id)
            .put("name", name)
            .put("amount", defaultAmount)
            .put("dueDay", dueDay)
            .put("status", status)
            .put("notes", notes)
        call(req)
    }

    fun saveMonthlyBill(
        customerId: Long,
        year: Int,
        month: Int,
        amount: Long,
        paidDate: String,
        status: String,
        notes: String,
    ) {
        val req = JSONObject()
            .put("cmd", "save_monthly_bill")
            .put("customerId", customerId)
            .put("year", year)
            .put("month", month)
            .put("amount", amount)
            .put("date", paidDate)
            .put("status", status)
            .put("notes", notes)
        call(req)
    }

    fun getVoucherOverview(year: Int, month: Int): VoucherOverview {
        val o = JSONObject(call(JSONObject().put("cmd", "get_voucher_overview").put("year", year).put("month", month)))
        val agArr = o.optJSONArray("agents") ?: JSONArray()
        val agents = (0 until agArr.length()).map { i ->
            val a = agArr.getJSONObject(i)
            AgentSummary(
                id = a.optLong("id"),
                name = a.optString("name"),
                isActive = a.optBoolean("isActive"),
                notes = a.optString("notes"),
                count = a.optInt("count"),
                total = a.optLong("total"),
            )
        }
        val depArr = o.optJSONArray("deposits") ?: JSONArray()
        val deposits = (0 until depArr.length()).map { i ->
            val d = depArr.getJSONObject(i)
            DepositItem(
                id = d.optLong("id"),
                agentId = d.optLong("agentId"),
                agentName = d.optString("agentName"),
                date = d.optString("date"),
                amount = d.optLong("amount"),
                notes = d.optString("notes"),
            )
        }
        val chArr = o.optJSONArray("monthlyChart") ?: JSONArray()
        val chart = (0 until chArr.length()).map { i ->
            val c = chArr.getJSONObject(i)
            MonthTotal(month = c.optInt("month"), total = c.optLong("total"))
        }
        return VoucherOverview(
            year = o.optInt("year"),
            month = o.optInt("month"),
            monthTotal = o.optLong("monthTotal"),
            depositDays = o.optInt("depositDays"),
            yearTotal = o.optLong("yearTotal"),
            agents = agents,
            deposits = deposits,
            monthlyChart = chart,
        )
    }

    fun getAllAgents(): List<AgentSummary> {
        val arr = JSONArray(call(JSONObject().put("cmd", "get_all_agents")))
        return (0 until arr.length()).map { i ->
            val a = arr.getJSONObject(i)
            AgentSummary(
                id = a.optLong("id"),
                name = a.optString("name"),
                isActive = a.optBoolean("isActive"),
                notes = a.optString("notes"),
                count = 0,
                total = 0,
            )
        }
    }

    fun saveAgent(id: Long, name: String, isActive: Boolean, notes: String): Long {
        val req = JSONObject()
            .put("cmd", "save_agent")
            .put("id", id)
            .put("name", name)
            .put("isActive", isActive)
            .put("notes", notes)
        return call(req).toLong()
    }

    fun addVoucherDeposit(agentId: Long, dateISO: String, amount: Long, notes: String): Long {
        val req = JSONObject()
            .put("cmd", "add_voucher_deposit")
            .put("agentId", agentId)
            .put("date", dateISO)
            .put("amount", amount)
            .put("notes", notes)
        return call(req).toLong()
    }

    fun updateVoucherDeposit(id: Long, agentId: Long, dateISO: String, amount: Long, notes: String) {
        val req = JSONObject()
            .put("cmd", "update_voucher_deposit")
            .put("id", id)
            .put("agentId", agentId)
            .put("date", dateISO)
            .put("amount", amount)
            .put("notes", notes)
        call(req)
    }

    fun deleteVoucherDeposit(id: Long) {
        call(JSONObject().put("cmd", "delete_voucher_deposit").put("id", id))
    }

    fun getCashflow(year: Int, month: Int, expenseGroup: String): CashflowData {
        val req = JSONObject()
            .put("cmd", "get_cashflow")
            .put("year", year)
            .put("month", month)
            .put("expenseGroup", expenseGroup)
        val o = JSONObject(call(req))
        val catArr = o.optJSONArray("categories") ?: JSONArray()
        val cats = (0 until catArr.length()).map { i ->
            val c = catArr.getJSONObject(i)
            ExpenseCategory(c.optLong("id"), c.optString("name"), c.optString("groupType"))
        }
        val grpArr = o.optJSONArray("groups") ?: JSONArray()
        val groups = (0 until grpArr.length()).map { i ->
            val g = grpArr.getJSONObject(i)
            val itArr = g.optJSONArray("items") ?: JSONArray()
            val items = (0 until itArr.length()).map { j ->
                val it = itArr.getJSONObject(j)
                ExpenseItem(
                    id = it.optLong("id"),
                    date = it.optString("date"),
                    amount = it.optLong("amount"),
                    notes = it.optString("notes"),
                    categoryId = it.optLong("categoryId"),
                    categoryName = it.optString("categoryName"),
                    groupType = it.optString("groupType"),
                )
            }
            ExpenseGroup(
                categoryId = g.optLong("categoryId"),
                categoryName = g.optString("categoryName"),
                groupType = g.optString("groupType"),
                total = g.optLong("total"),
                items = items,
            )
        }
        return CashflowData(
            year = o.optInt("year"),
            month = o.optInt("month"),
            monthlyIn = o.optLong("monthlyIn"),
            voucherIn = o.optLong("voucherIn"),
            expenseOps = o.optLong("expenseOps"),
            expenseHome = o.optLong("expenseHome"),
            expenseOther = o.optLong("expenseOther"),
            monthNote = o.optString("monthNote"),
            categories = cats,
            groups = groups,
        )
    }

    fun addExpense(categoryId: Long, dateISO: String, amount: Long, notes: String): Long {
        val req = JSONObject()
            .put("cmd", "add_expense")
            .put("categoryId", categoryId)
            .put("date", dateISO)
            .put("amount", amount)
            .put("notes", notes)
        return call(req).toLong()
    }

    fun deleteExpense(id: Long) {
        call(JSONObject().put("cmd", "delete_expense").put("id", id))
    }

    fun addExpenseCategory(name: String, groupType: String): Long {
        val req = JSONObject().put("cmd", "add_expense_category").put("name", name).put("groupType", groupType)
        return call(req).toLong()
    }

    fun saveMonthNote(year: Int, month: Int, note: String) {
        call(JSONObject().put("cmd", "save_month_note").put("year", year).put("month", month).put("notes", note))
    }

    fun getSettings(): AppSettings {
        val o = JSONObject(call(JSONObject().put("cmd", "get_settings")))
        return AppSettings(
            reminderH3 = o.optBoolean("reminderH3", true),
            reminderH0 = o.optBoolean("reminderH0", true),
            reminderH1 = o.optBoolean("reminderH1", true),
            reminderTime = o.optString("reminderTime", "08:00"),
            theme = o.optString("theme", "light"),
        )
    }

    fun saveSettings(s: AppSettings) {
        val req = JSONObject()
            .put("cmd", "save_settings")
            .put("reminderH3", s.reminderH3)
            .put("reminderH0", s.reminderH0)
            .put("reminderH1", s.reminderH1)
            .put("reminderTime", s.reminderTime)
            .put("theme", s.theme)
        call(req)
    }

    fun getDueRemindersSummary(dateISO: String = ""): String {
        val req = JSONObject().put("cmd", "due_reminders_summary").put("date", dateISO)
        return call(req)
    }
}
