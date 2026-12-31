package com.rekapnet.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rekapnet.app.data.AgentSummary
import com.rekapnet.app.data.AppSettings
import com.rekapnet.app.data.CashflowData
import com.rekapnet.app.data.CustomerRow
import com.rekapnet.app.data.DueItem
import com.rekapnet.app.data.EngineBridge
import com.rekapnet.app.data.PeriodDashboardData
import com.rekapnet.app.data.VoucherOverview
import com.rekapnet.app.reminder.ReminderScheduler
import com.rekapnet.app.ui.components.FilterChipBox
import com.rekapnet.app.ui.components.formatRp
import com.rekapnet.app.ui.components.monthNameFull
import com.rekapnet.app.ui.components.monthNameShort
import com.rekapnet.app.ui.components.todayISO
import com.rekapnet.app.ui.screens.ArusKasScreen
import com.rekapnet.app.ui.screens.BerandaScreen
import com.rekapnet.app.ui.screens.BulananScreen
import com.rekapnet.app.ui.screens.SettingsScreen
import com.rekapnet.app.ui.screens.VoucherScreen
import com.rekapnet.app.ui.theme.LocalRekapColors
import com.rekapnet.app.ui.theme.RekapNetTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bridge = (application as RekapApp).bridge
        setContent {
            RekapNetApp(bridge)
        }
    }
}

@Composable
private fun RekapNetApp(bridge: EngineBridge) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var ready by remember { mutableStateOf(false) }
    var initError by remember { mutableStateOf<String?>(null) }

    val now = remember { LocalDate.now() }
    var year by remember { mutableIntStateOf(if (now.year >= 2026) now.year else 2026) }
    var month by remember { mutableIntStateOf(now.monthValue) }
    var periodMode by remember { mutableStateOf("month") } // year | month | week
    var weekRefDate by remember { mutableStateOf(now.toString()) }
    var showPeriodPicker by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf("beranda") }
    var visitedTabs by remember { mutableStateOf(setOf("beranda")) }
    var incomeFilter by remember { mutableStateOf("semua") }
    var expenseFilter by remember { mutableStateOf("semua") }
    var custQuery by remember { mutableStateOf("") }
    var custFilter by remember { mutableStateOf("") }

    fun goTab(tab: String) {
        activeTab = tab
        if (tab !in visitedTabs) visitedTabs = visitedTabs + tab
    }

    var settings by remember { mutableStateOf(AppSettings()) }
    var periodDash by remember { mutableStateOf<PeriodDashboardData?>(null) }
    var customers by remember { mutableStateOf<List<CustomerRow>>(emptyList()) }
    var voucher by remember { mutableStateOf<VoucherOverview?>(null) }
    var allAgents by remember { mutableStateOf<List<AgentSummary>>(emptyList()) }
    var cashflow by remember { mutableStateOf<CashflowData?>(null) }

    var pendingOpenDeposit by remember { mutableStateOf(false) }
    var pendingOpenExpense by remember { mutableStateOf(false) }
    var quickPayDue by remember { mutableStateOf<DueItem?>(null) }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun reloadAll(includeStatic: Boolean = false) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val s = if (includeStatic) bridge.getSettings() else settings
                    val ag = if (includeStatic || allAgents.isEmpty()) bridge.getAllAgents() else allAgents
                    val pd = bridge.getPeriodDashboard(periodMode, year, month, weekRefDate)
                    // Load unfiltered customers & cashflow once; screen filters stay instant in memory.
                    val cl = bridge.getCustomers(year, month, "", "")
                    val v = bridge.getVoucherOverview(year, month)
                    val cf = bridge.getCashflow(year, month, "semua")
                    listOf(s, pd, cl, v, ag, cf)
                }
            }.onSuccess { res ->
                settings = res[0] as AppSettings
                periodDash = res[1] as PeriodDashboardData
                @Suppress("UNCHECKED_CAST")
                customers = res[2] as List<CustomerRow>
                voucher = res[3] as VoucherOverview
                @Suppress("UNCHECKED_CAST")
                allAgents = res[4] as List<AgentSummary>
                cashflow = res[5] as CashflowData
            }.onFailure { err ->
                toast("Gagal memuat: ${err.message}")
            }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Tidak bisa membaca file.")
                        bridge.importExcelBytes(bytes)
                    }
                }.onSuccess { r ->
                    toast("Import berhasil: ${r.customers} pelanggan, total masuk ${formatRp(r.monthlyTotal + r.voucherTotal)}")
                    reloadAll(includeStatic = true)
                }.onFailure { e ->
                    toast("Import gagal: ${e.message}")
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = bridge.exportExcelBytes(year)
                        ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Tidak bisa menulis file.")
                    }
                }.onSuccess {
                    toast("Laporan Excel $year tersimpan.")
                }.onFailure { e ->
                    toast("Export gagal: ${e.message}")
                }
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val tmp = File(ctx.cacheDir, "rekapnet_backup.db")
                        bridge.backupToFile(tmp.absolutePath)
                        ctx.contentResolver.openOutputStream(uri)?.use { out ->
                            tmp.inputStream().use { inp -> inp.copyTo(out) }
                        } ?: error("Tidak bisa menyimpan cadangan.")
                        tmp.delete()
                    }
                }.onSuccess {
                    toast("Cadangan data tersimpan.")
                }.onFailure { e ->
                    toast("Cadangan gagal: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        runCatching {
            withContext(Dispatchers.IO) {
                bridge.ensureSeededFromAssets()
                val s = bridge.getSettings()
                ReminderScheduler.scheduleDaily(ctx, s.reminderTime, s.reminderH3 || s.reminderH0 || s.reminderH1)
            }
        }.onSuccess {
            ready = true
            reloadAll(includeStatic = true)
        }.onFailure { err ->
            initError = err.message ?: "Gagal menyiapkan aplikasi."
        }
    }

    LaunchedEffect(year, month, periodMode, weekRefDate) {
        if (ready) reloadAll()
    }

    fun stepPeriod(delta: Int) {
        if (activeTab == "beranda") {
            when (periodMode) {
                "year" -> year += delta
                "week" -> {
                    val cur = runCatching { LocalDate.parse(weekRefDate) }.getOrDefault(LocalDate.of(year, month, 1))
                    val next = cur.plusWeeks(delta.toLong())
                    weekRefDate = next.toString()
                    year = next.year
                    month = next.monthValue
                }
                else -> {
                    val next = LocalDate.of(year, month, 1).plusMonths(delta.toLong())
                    year = next.year
                    month = next.monthValue
                }
            }
        } else {
            val next = LocalDate.of(year, month, 1).plusMonths(delta.toLong())
            year = next.year
            month = next.monthValue
        }
    }

    val topPeriodLabel = if (activeTab == "beranda" && periodDash != null) {
        periodDash!!.label
    } else {
        "${monthNameFull(month)} $year"
    }

    RekapNetTheme(darkTheme = settings.theme == "dark") {
        val c = LocalRekapColors.current

        if (!ready) {
            Box(
                modifier = Modifier.fillMaxSize().background(c.canvas).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (initError != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gagal memuat data", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.accentSoftInk)
                        Text(initError ?: "", fontSize = 13.sp, color = c.muted)
                    }
                } else {
                    Text("Menyiapkan RekapNet...", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.muted)
                }
            }
            return@RekapNetTheme
        }

        Scaffold(
            containerColor = c.canvas,
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(c.card)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("RekapNet", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            Text(
                                if (activeTab == "settings") "Pengingat & cadangan" else "Catatan Tagihan & Kas",
                                fontSize = 12.sp,
                                color = c.muted,
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(44.dp)
                                .clickable { goTab(if (activeTab == "settings") "beranda" else "settings") },
                            shape = RoundedCornerShape(10.dp),
                            color = c.card,
                            border = BorderStroke(1.dp, c.divider),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                GearIcon(color = c.ink)
                            }
                        }
                    }
                    if (activeTab != "settings") {
                        HorizontalDivider(color = c.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.canvas)
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { stepPeriod(-1) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("<", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.ink)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showPeriodPicker = true }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "$topPeriodLabel ▾",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.ink,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { stepPeriod(1) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(">", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.ink)
                            }
                        }
                    }
                    HorizontalDivider(color = c.divider)
                }
            },
            bottomBar = {
                Surface(color = c.card) {
                    Column {
                        HorizontalDivider(color = c.divider)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BottomTabItem("beranda", "Beranda", activeTab == "beranda", Modifier.weight(1f)) { goTab("beranda") }
                            BottomTabItem("bulanan", "Bulanan", activeTab == "bulanan", Modifier.weight(1f)) { goTab("bulanan") }
                            BottomTabItem("voucheran", "Voucher", activeTab == "voucheran", Modifier.weight(1f)) { goTab("voucheran") }
                            BottomTabItem("aruskas", "Arus Kas", activeTab == "aruskas", Modifier.weight(1f)) { goTab("aruskas") }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if ("beranda" in visitedTabs) {
                    TabPane(active = activeTab == "beranda") {
                        periodDash?.let { pd ->
                            BerandaScreen(
                                data = pd,
                                periodMode = periodMode,
                                onPeriodMode = { nextMode ->
                                    periodMode = nextMode
                                    if (nextMode == "week") {
                                        val curRef = runCatching { LocalDate.parse(weekRefDate) }.getOrDefault(now)
                                        if (curRef.year != year || curRef.monthValue != month) {
                                            weekRefDate = if (year == now.year && month == now.monthValue) now.toString()
                                            else LocalDate.of(year, month, 1).toString()
                                        }
                                    }
                                },
                                onOpenPeriodPicker = { showPeriodPicker = true },
                                onSelectBreakdownBar = { bar ->
                                    when (periodMode) {
                                        "year" -> {
                                            val parts = bar.key.split("-")
                                            if (parts.size == 2) {
                                                year = parts[0].toIntOrNull() ?: year
                                                month = parts[1].toIntOrNull() ?: month
                                                periodMode = "month"
                                            }
                                        }
                                        "month" -> {
                                            weekRefDate = bar.key
                                            periodMode = "week"
                                        }
                                    }
                                },
                                incomeFilter = incomeFilter,
                                onIncomeFilter = { incomeFilter = it },
                                onQuickDeposit = {
                                    pendingOpenDeposit = true
                                    goTab("voucheran")
                                },
                                onQuickExpense = {
                                    pendingOpenExpense = true
                                    goTab("aruskas")
                                },
                                onPayDue = { quickPayDue = it },
                                onSeeAllCustomers = {
                                    custFilter = "unpaid"
                                    goTab("bulanan")
                                },
                                onImportExcel = {
                                    importLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                                },
                                reminderTime = settings.reminderTime,
                            )
                        }
                    }
                }

                if ("bulanan" in visitedTabs) {
                    TabPane(active = activeTab == "bulanan") {
                        BulananScreen(
                            year = year,
                            month = month,
                            allCustomers = customers,
                            monthlyTotal = cashflow?.monthlyIn ?: 0L,
                            query = custQuery,
                            statusFilter = custFilter,
                            onQueryChange = { custQuery = it },
                            onStatusFilter = { custFilter = it },
                            onLoadHistory = { cid -> bridge.getCustomerHistory(cid, year) },
                            onSaveBill = { cid, amt, dt, st, note ->
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        bridge.saveMonthlyBill(cid, year, month, amt, dt, st, note)
                                    }
                                    toast("Tagihan disimpan.")
                                    reloadAll()
                                }
                            },
                            onAddCustomer = { name, amt, due, st, note ->
                                scope.launch {
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            bridge.addCustomer(name, amt, due, st, note)
                                        }
                                    }.onSuccess {
                                        toast("Pelanggan $name ditambahkan.")
                                        reloadAll()
                                    }.onFailure { toast("Gagal: ${it.message}") }
                                }
                            },
                            onUpdateCustomer = { id, name, amt, due, st, note ->
                                scope.launch {
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            bridge.updateCustomer(id, name, amt, due, st, note)
                                        }
                                    }.onSuccess {
                                        toast("Data $name diperbarui.")
                                        reloadAll()
                                    }.onFailure { toast("Gagal: ${it.message}") }
                                }
                            },
                        )
                    }
                }

                if ("voucheran" in visitedTabs) {
                    TabPane(active = activeTab == "voucheran") {
                        voucher?.let { v ->
                            VoucherScreen(
                                data = v,
                                allAgents = allAgents,
                                openDeposit = pendingOpenDeposit,
                                onConsumeOpenDeposit = { pendingOpenDeposit = false },
                                onAddDeposit = { agId, dt, amt, note ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                bridge.addVoucherDeposit(agId, dt, amt, note)
                                            }
                                        }.onSuccess {
                                            toast("Setoran ${formatRp(amt)} disimpan.")
                                            reloadAll()
                                        }.onFailure { toast("Gagal: ${it.message}") }
                                    }
                                },
                                onUpdateDeposit = { id, agId, dt, amt, note ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                bridge.updateVoucherDeposit(id, agId, dt, amt, note)
                                            }
                                        }.onSuccess {
                                            toast("Setoran diperbarui.")
                                            reloadAll()
                                        }.onFailure { toast("Gagal: ${it.message}") }
                                    }
                                },
                                onDeleteDeposits = { ids ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) { ids.forEach { bridge.deleteVoucherDeposit(it) } }
                                        }.onSuccess {
                                            toast(if (ids.size == 1) "Setoran dihapus." else "${ids.size} setoran dihapus.")
                                            reloadAll()
                                        }.onFailure {
                                            toast("Gagal: ${it.message}")
                                            reloadAll()
                                        }
                                    }
                                },
                                onSaveAgent = { id, name, active, note ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) { bridge.saveAgent(id, name, active, note) }
                                        }.onSuccess {
                                            toast("Agen diperbarui.")
                                            reloadAll(includeStatic = true)
                                        }.onFailure { toast("Gagal: ${it.message}") }
                                    }
                                },
                            )
                        }
                    }
                }

                if ("aruskas" in visitedTabs) {
                    TabPane(active = activeTab == "aruskas") {
                        cashflow?.let { cf ->
                            ArusKasScreen(
                                data = cf,
                                incomeFilter = incomeFilter,
                                expenseFilter = expenseFilter,
                                openExpense = pendingOpenExpense,
                                onConsumeOpenExpense = { pendingOpenExpense = false },
                                onIncomeFilter = { incomeFilter = it },
                                onExpenseFilter = { expenseFilter = it },
                                onAddExpense = { catId, dt, amt, note ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                bridge.addExpense(catId, dt, amt, note)
                                            }
                                        }.onSuccess {
                                            toast("Pengeluaran ${formatRp(amt)} disimpan.")
                                            reloadAll()
                                        }.onFailure { toast("Gagal: ${it.message}") }
                                    }
                                },
                                onDeleteExpenses = { ids ->
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) { ids.forEach { bridge.deleteExpense(it) } }
                                        }.onSuccess {
                                            toast(if (ids.size == 1) "Pengeluaran dihapus." else "${ids.size} pengeluaran dihapus.")
                                            reloadAll()
                                        }.onFailure {
                                            toast("Gagal: ${it.message}")
                                            reloadAll()
                                        }
                                    }
                                },
                                onSaveMonthNote = { note ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { bridge.saveMonthNote(year, month, note) }
                                        toast("Catatan disimpan.")
                                        reloadAll()
                                    }
                                },
                            )
                        }
                    }
                }

                if ("settings" in visitedTabs) {
                    TabPane(active = activeTab == "settings") {
                        SettingsScreen(
                            settings = settings,
                            onBack = { goTab("beranda") },
                            onSaveSettings = { next ->
                                settings = next
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        bridge.saveSettings(next)
                                        ReminderScheduler.scheduleDaily(ctx, next.reminderTime, next.reminderH3 || next.reminderH0 || next.reminderH1)
                                    }
                                    toast("Pengaturan disimpan.")
                                }
                            },
                            onTestNotification = {
                                scope.launch {
                                    val msg = withContext(Dispatchers.IO) { bridge.getDueRemindersSummary() }
                                    ReminderScheduler.showNotification(
                                        ctx,
                                        msg.ifBlank { "Tidak ada tagihan jatuh tempo hari ini." },
                                    )
                                    toast("Notifikasi uji dikirim.")
                                }
                            },
                            onImportExcel = {
                                importLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                            },
                            onExportExcel = {
                                exportLauncher.launch("RekapNet_$year.xlsx")
                            },
                            onBackupData = {
                                backupLauncher.launch("RekapNet_Backup_${todayISO()}.db")
                            },
                        )
                    }
                }
            }
        }

        // Quick 1-Tap Period Picker Dialog (Year list, 3x4 Month Grid, or Week list)
        if (showPeriodPicker) {
            PeriodPickerDialog(
                mode = if (activeTab == "beranda") periodMode else "month",
                currentYear = year,
                currentMonth = month,
                currentWeekRef = weekRefDate,
                availableYears = periodDash?.availableYears ?: listOf(2026),
                onDismiss = { showPeriodPicker = false },
                onPickYear = { y ->
                    year = y
                    showPeriodPicker = false
                },
                onPickMonth = { y, m ->
                    year = y
                    month = m
                    showPeriodPicker = false
                },
                onPickWeek = { refIso ->
                    val d = LocalDate.parse(refIso)
                    weekRefDate = refIso
                    year = d.year
                    month = d.monthValue
                    showPeriodPicker = false
                },
            )
        }

        // Quick Pay Dialog from Beranda
        quickPayDue?.let { due ->
            var amtText by remember(due) { mutableStateOf(due.amount.toString()) }
            var dateISO by remember(due) { mutableStateOf(todayISO()) }
            AlertDialog(
                onDismissRequest = { quickPayDue = null },
                containerColor = c.card,
                title = { Text("Catat Bayar: ${due.name}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = amtText,
                            onValueChange = { amtText = it.filter(Char::isDigit) },
                            label = { Text("Nominal (Rp)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = dateISO,
                            onValueChange = { dateISO = it },
                            label = { Text("Tanggal bayar (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val amt = amtText.toLongOrNull() ?: due.amount
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    bridge.saveMonthlyBill(due.customerId, year, month, amt, dateISO.trim(), "paid", "")
                                }
                                quickPayDue = null
                                toast("${due.name} ditandai lunas.")
                                reloadAll()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text("Tandai Lunas") }
                },
                dismissButton = {
                    OutlinedButton(onClick = { quickPayDue = null }) { Text("Batal", color = c.ink) }
                },
            )
        }
    }
}

@Composable
private fun PeriodPickerDialog(
    mode: String,
    currentYear: Int,
    currentMonth: Int,
    currentWeekRef: String,
    availableYears: List<Int>,
    onDismiss: () -> Unit,
    onPickYear: (Int) -> Unit,
    onPickMonth: (Int, Int) -> Unit,
    onPickWeek: (String) -> Unit,
) {
    val c = LocalRekapColors.current
    var pickerYear by remember { mutableIntStateOf(currentYear) }
    var pickerMonth by remember { mutableIntStateOf(currentMonth) }
    val allYears = remember(availableYears, pickerYear) {
        (availableYears + listOf(pickerYear - 1, pickerYear, pickerYear + 1)).distinct().sorted()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = {
            Text(
                when (mode) {
                    "year" -> "Pilih Tahun"
                    "week" -> "Pilih Minggu"
                    else -> "Pilih Bulan & Tahun"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (mode) {
                    "year" -> {
                        allYears.forEach { y ->
                            val active = y == currentYear
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPickYear(y) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) c.primarySoft else c.canvas,
                                border = BorderStroke(1.dp, if (active) c.primary else c.divider),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                                    Text(
                                        "Tahun $y",
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primarySoftInk else c.ink,
                                    )
                                }
                            }
                        }
                    }

                    "week" -> {
                        // Quick year stepper + compact month grid + weeks of that month
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(onClick = { pickerYear -= 1 }, modifier = Modifier.heightIn(min = 44.dp)) {
                                Text("<", color = c.ink)
                            }
                            Text("$pickerYear", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            OutlinedButton(onClick = { pickerYear += 1 }, modifier = Modifier.heightIn(min = 44.dp)) {
                                Text(">", color = c.ink)
                            }
                        }
                        (1..12).chunked(4).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { m ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (pickerMonth == m) c.primarySoft else c.canvas)
                                            .border(1.dp, if (pickerMonth == m) c.primary else c.divider, RoundedCornerShape(8.dp))
                                            .clickable { pickerMonth = m },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            monthNameShort(m),
                                            fontSize = 12.sp,
                                            fontWeight = if (pickerMonth == m) FontWeight.Bold else FontWeight.Medium,
                                            color = if (pickerMonth == m) c.primarySoftInk else c.ink,
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = c.divider)
                        val firstDay = LocalDate.of(pickerYear, pickerMonth, 1)
                        val lastDay = firstDay.withDayOfMonth(firstDay.lengthOfMonth())
                        val curMon = runCatching {
                            LocalDate.parse(currentWeekRef).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        }.getOrNull()
                        var ws = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        var wIdx = 1
                        while (!ws.isAfter(lastDay)) {
                            val we = ws.plusDays(6)
                            val label = if (ws.monthValue == we.monthValue) {
                                "Minggu $wIdx: ${ws.dayOfMonth}-${we.dayOfMonth} ${monthNameShort(ws.monthValue)}"
                            } else {
                                "Minggu $wIdx: ${ws.dayOfMonth} ${monthNameShort(ws.monthValue)} - ${we.dayOfMonth} ${monthNameShort(we.monthValue)}"
                            }
                            val active = curMon == ws
                            val targetIso = ws.toString()
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPickWeek(targetIso) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) c.primarySoft else c.canvas,
                                border = BorderStroke(1.dp, if (active) c.primary else c.divider),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        label,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primarySoftInk else c.ink,
                                    )
                                }
                            }
                            ws = ws.plusWeeks(1)
                            wIdx++
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(onClick = { pickerYear -= 1 }, modifier = Modifier.heightIn(min = 44.dp)) {
                                Text("<", color = c.ink)
                            }
                            Text("Tahun $pickerYear", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            OutlinedButton(onClick = { pickerYear += 1 }, modifier = Modifier.heightIn(min = 44.dp)) {
                                Text(">", color = c.ink)
                            }
                        }
                        (1..12).chunked(3).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { m ->
                                    val active = pickerYear == currentYear && m == currentMonth
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) c.primary else c.canvas)
                                            .border(1.dp, if (active) c.primary else c.divider, RoundedCornerShape(10.dp))
                                            .clickable { onPickMonth(pickerYear, m) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            monthNameShort(m),
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) c.onPrimary else c.ink,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = c.muted) }
        },
    )
}

@Composable
private fun TabPane(active: Boolean, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (active) Modifier
                else Modifier
                    .layout { measurable, constraints ->
                        // Keep state and scroll alive while skipping draw and touch hit-testing.
                        measurable.measure(constraints)
                        layout(0, 0) {}
                    }
                    .clearAndSetSemantics {},
            ),
    ) {
        content()
    }
}

@Composable
private fun BottomTabItem(
    tab: String,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalRekapColors.current
    val fg = if (active) c.primarySoftInk else c.muted
    Column(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) c.primarySoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TabIcon(tab, fg)
        Text(label, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = fg)
    }
}

@Composable
private fun TabIcon(tab: String, color: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val sw = 1.8.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (tab) {
            "beranda" -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.45f)
                    lineTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.86f, h * 0.45f)
                }
                drawPath(p, color, style = stroke)
                drawRoundRect(color, topLeft = Offset(w * 0.22f, h * 0.42f), size = Size(w * 0.56f, h * 0.44f), cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()), style = stroke)
            }
            "bulanan" -> {
                drawRoundRect(color, topLeft = Offset(w * 0.14f, h * 0.2f), size = Size(w * 0.72f, h * 0.66f), cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()), style = stroke)
                drawLine(color, Offset(w * 0.14f, h * 0.44f), Offset(w * 0.86f, h * 0.44f), sw)
                drawLine(color, Offset(w * 0.34f, h * 0.12f), Offset(w * 0.34f, h * 0.28f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * 0.66f, h * 0.12f), Offset(w * 0.66f, h * 0.28f), sw, StrokeCap.Round)
            }
            "voucheran" -> {
                drawRoundRect(color, topLeft = Offset(w * 0.12f, h * 0.28f), size = Size(w * 0.76f, h * 0.44f), cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()), style = stroke)
                drawLine(color, Offset(w * 0.52f, h * 0.34f), Offset(w * 0.52f, h * 0.66f), 1.4.dp.toPx(), StrokeCap.Round)
            }
            else -> {
                drawLine(color, Offset(w * 0.16f, h * 0.82f), Offset(w * 0.84f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * 0.28f, h * 0.72f), Offset(w * 0.28f, h * 0.5f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.28f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(color, Offset(w * 0.72f, h * 0.72f), Offset(w * 0.72f, h * 0.42f), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun GearIcon(color: Color) {
    Icon(
        painter = painterResource(id = R.drawable.ic_settings_gear),
        contentDescription = "Pengaturan dan data",
        tint = color,
        modifier = Modifier.size(22.dp),
    )
}
