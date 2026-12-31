package com.rekapnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.data.CashflowData
import com.rekapnet.app.data.ExpenseCategory
import com.rekapnet.app.ui.components.CardBox
import com.rekapnet.app.ui.components.ConfirmDeleteDialog
import com.rekapnet.app.ui.components.DashedDivider
import com.rekapnet.app.ui.components.FilterChipBox
import com.rekapnet.app.ui.components.SegmentedBar
import com.rekapnet.app.ui.components.SelectionBar
import com.rekapnet.app.ui.components.TnumStyle
import com.rekapnet.app.ui.components.formatDateIndo
import com.rekapnet.app.ui.components.formatRp
import com.rekapnet.app.ui.components.monthNameFull
import com.rekapnet.app.ui.components.monthNameShort
import com.rekapnet.app.ui.components.todayISO
import com.rekapnet.app.ui.theme.LocalRekapColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArusKasScreen(
    data: CashflowData,
    incomeFilter: String,
    expenseFilter: String,
    openExpense: Boolean,
    onConsumeOpenExpense: () -> Unit,
    onIncomeFilter: (String) -> Unit,
    onExpenseFilter: (String) -> Unit,
    onAddExpense: (catId: Long, dateISO: String, amount: Long, notes: String) -> Unit,
    onDeleteExpenses: (ids: List<Long>) -> Unit,
    onSaveMonthNote: (note: String) -> Unit,
) {
    val c = LocalRekapColors.current
    var showAddExpense by remember { mutableStateOf(false) }
    var showEditNote by remember { mutableStateOf(false) }
    var expandedCatIds by remember { mutableStateOf(setOf<Long>()) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var pendingDelete by remember { mutableStateOf<Pair<List<Long>, String>?>(null) }

    LaunchedEffect(openExpense) {
        if (openExpense) {
            showAddExpense = true
            onConsumeOpenExpense()
        }
    }

    // Instant client-side expense group filter (0 ms, no Go IPC round-trip).
    val filteredGroups = remember(data.groups, expenseFilter) {
        when (expenseFilter) {
            "operasional" -> data.groups.filter { it.groupType == "operasional" }
            "rumah" -> data.groups.filter { it.groupType != "operasional" }
            else -> data.groups
        }
    }

    val visibleExpenseIds = remember(filteredGroups) {
        filteredGroups.flatMap { it.items }.map { it.id }.toSet()
    }
    val selecting = selectedIds.isNotEmpty()

    LaunchedEffect(data.year, data.month, expenseFilter) {
        selectedIds = emptySet()
    }
    LaunchedEffect(visibleExpenseIds) {
        if (selectedIds.isNotEmpty()) selectedIds = selectedIds.intersect(visibleExpenseIds)
    }

    val totalExpenseAll = data.expenseOps + data.expenseHome + data.expenseOther
    val income = when (incomeFilter) {
        "bulanan" -> data.monthlyIn
        "voucheran" -> data.voucherIn
        else -> data.monthlyIn + data.voucherIn
    }
    val expenseForNet = if (incomeFilter == "voucheran") 0L else totalExpenseAll
    val net = income - expenseForNet
    val maxBar = maxOf(income, expenseForNet, 1L)
    val filteredSum = remember(filteredGroups) { filteredGroups.sumOf { it.total } }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionBar(
                count = selectedIds.size,
                allSelected = visibleExpenseIds.isNotEmpty() && selectedIds.size == visibleExpenseIds.size,
                onToggleAll = {
                    selectedIds = if (selectedIds.size == visibleExpenseIds.size) emptySet() else visibleExpenseIds
                },
                onCancel = { selectedIds = emptySet() },
                onDelete = {
                    val ids = selectedIds.toList()
                    pendingDelete = ids to "Yakin ingin menghapus ${ids.size} pengeluaran terpilih? Tindakan ini tidak bisa dibatalkan."
                },
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Arus Kas · ${monthNameShort(data.month)} ${data.year}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Text("Gabungan Bulanan & Voucher", fontSize = 12.sp, color = c.muted)
                }
                OutlinedButton(
                    onClick = { showAddExpense = true },
                    modifier = Modifier.heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.controlBorder),
                ) {
                    Text("+ Keluar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                }
            }
        }

        item(key = "inc_filter") {
            SegmentedBar(
                options = listOf("semua" to "Semua", "bulanan" to "Bulanan", "voucheran" to "Voucher"),
                selected = incomeFilter,
                onSelect = onIncomeFilter,
            )
        }

        item(key = "bars") {
            CardBox {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pemasukan", fontSize = 12.sp, color = c.muted)
                            Text(formatRp(income), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.primarySoftInk, style = TnumStyle)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.cardSubtle)) {
                            Box(modifier = Modifier.fillMaxWidth((income.toFloat() / maxBar).coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.primary))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pengeluaran", fontSize = 12.sp, color = c.muted)
                            Text(formatRp(expenseForNet), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentSoftInk, style = TnumStyle)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.cardSubtle)) {
                            Box(modifier = Modifier.fillMaxWidth((expenseForNet.toFloat() / maxBar).coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.accent))
                        }
                    }
                    DashedDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Netto", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.muted)
                        Text(formatRp(net), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (net < 0) c.accentSoftInk else c.ink, style = TnumStyle)
                    }
                }
            }
        }

        item(key = "note") {
            CardBox {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Catatan bulan ${monthNameFull(data.month)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.muted)
                        Text(data.monthNote.ifBlank { "Belum ada catatan" }, fontSize = 13.sp, color = if (data.monthNote.isBlank()) c.muted else c.ink)
                    }
                    TextButton(onClick = { showEditNote = true }) {
                        Text("Ubah", color = c.primarySoftInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item(key = "exp_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Rincian Pengeluaran", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Text(formatRp(filteredSum), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.muted, style = TnumStyle)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChipBox("Semua", expenseFilter == "semua") { onExpenseFilter("semua") }
                    FilterChipBox("Operasional WiFi", expenseFilter == "operasional") { onExpenseFilter("operasional") }
                    FilterChipBox("Rumah & Utilitas", expenseFilter == "rumah") { onExpenseFilter("rumah") }
                }
            }
        }

        if (filteredGroups.isEmpty()) {
            item(key = "empty_exp") {
                CardBox {
                    Text(
                        "Belum ada pengeluaran tercatat untuk ${monthNameFull(data.month)} ${data.year}. Tekan + Keluar untuk mencatat item baru.",
                        fontSize = 13.sp,
                        color = c.muted,
                    )
                }
            }
        } else {
            itemsIndexed(filteredGroups, key = { _, g -> g.categoryId }) { idx, g ->
                val shape = when {
                    filteredGroups.size == 1 -> RoundedCornerShape(12.dp)
                    idx == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    idx == filteredGroups.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                val expanded = g.categoryId in expandedCatIds
                val catItemIds = g.items.map { it.id }.toSet()
                val selectedInCat = catItemIds.count { it in selectedIds }
                val allCatSelected = catItemIds.isNotEmpty() && selectedInCat == catItemIds.size
                val toggleState = when {
                    allCatSelected -> ToggleableState.On
                    selectedInCat > 0 -> ToggleableState.Indeterminate
                    else -> ToggleableState.Off
                }
                val grpLabel = if (g.groupType == "operasional") "Operasional" else "Rumah"
                Surface(
                    shape = shape,
                    color = if (allCatSelected) c.accentSoft else c.card,
                    border = BorderStroke(1.dp, if (selectedInCat > 0) c.accent else c.divider),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onLongClickLabel = "Pilih kategori untuk hapus",
                                    onClick = {
                                        if (selecting) {
                                            selectedIds = if (allCatSelected) selectedIds - catItemIds else selectedIds + catItemIds
                                        } else {
                                            expandedCatIds = if (expanded) expandedCatIds - g.categoryId else expandedCatIds + g.categoryId
                                        }
                                    },
                                    onLongClick = { selectedIds = selectedIds + catItemIds },
                                )
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (selecting) {
                                TriStateCheckbox(
                                    state = toggleState,
                                    onClick = null,
                                    modifier = Modifier.padding(end = 8.dp),
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = c.accent,
                                        checkmarkColor = c.onAccent,
                                        uncheckedColor = c.controlBorder,
                                    ),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.categoryName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                Text(
                                    if (selectedInCat > 0) "$grpLabel · $selectedInCat/${g.items.size} dipilih"
                                    else "$grpLabel · ${g.items.size} item" + if (expanded) " (tutup)" else " (lihat rincian)",
                                    fontSize = 12.sp,
                                    color = c.muted,
                                )
                            }
                            Text(formatRp(g.total), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (allCatSelected) c.accentSoftInk else c.ink, style = TnumStyle)
                        }
                        if (expanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.canvas)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                g.items.forEach { exp ->
                                    val isSelected = exp.id in selectedIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) c.accentSoft else c.canvas)
                                            .heightIn(min = 44.dp)
                                            .combinedClickable(
                                                onLongClickLabel = "Pilih untuk hapus",
                                                onClick = {
                                                    if (selecting) {
                                                        selectedIds = if (isSelected) selectedIds - exp.id else selectedIds + exp.id
                                                    }
                                                },
                                                onLongClick = { selectedIds = selectedIds + exp.id },
                                            )
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (selecting) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = null,
                                                modifier = Modifier.padding(end = 6.dp),
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = c.accent,
                                                    checkmarkColor = c.onAccent,
                                                    uncheckedColor = c.controlBorder,
                                                ),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exp.notes.ifBlank { "Tanpa keterangan" }, fontSize = 12.sp, color = c.ink)
                                            Text(formatDateIndo(exp.date), fontSize = 12.sp, color = c.muted)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(formatRp(exp.amount), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (isSelected) c.accentSoftInk else c.ink, style = TnumStyle)
                                            if (!selecting) {
                                                TextButton(onClick = {
                                                    val label = exp.notes.ifBlank { g.categoryName }
                                                    pendingDelete = listOf(exp.id) to "Yakin ingin menghapus pengeluaran $label (${formatDateIndo(exp.date)}, ${formatRp(exp.amount)})?"
                                                }) {
                                                    Text("Hapus", fontSize = 12.sp, color = c.accentSoftInk)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    pendingDelete?.let { (ids, message) ->
        ConfirmDeleteDialog(
            title = if (ids.size == 1) "Hapus Pengeluaran?" else "Hapus ${ids.size} Pengeluaran?",
            message = message,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                onDeleteExpenses(ids)
                pendingDelete = null
                selectedIds = emptySet()
            },
        )
    }

    if (showAddExpense) {
        AddExpenseDialog(
            categories = data.categories,
            onDismiss = { showAddExpense = false },
            onSave = { catId, dt, amt, note ->
                onAddExpense(catId, dt, amt, note)
                showAddExpense = false
            },
        )
    }

    if (showEditNote) {
        var noteText by remember { mutableStateOf(data.monthNote) }
        AlertDialog(
            onDismissRequest = { showEditNote = false },
            containerColor = c.card,
            title = { Text("Catatan ${monthNameFull(data.month)} ${data.year}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Catatan bulan ini") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveMonthNote(noteText)
                        showEditNote = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNote = false }) { Text("Batal", color = c.muted) }
            },
        )
    }
}

@Composable
private fun AddExpenseDialog(
    categories: List<ExpenseCategory>,
    onDismiss: () -> Unit,
    onSave: (Long, String, Long, String) -> Unit,
) {
    val c = LocalRekapColors.current
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id ?: 0L) }
    var dateISO by remember { mutableStateOf(todayISO()) }
    var amtText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("Catat Pengeluaran", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pilih kategori", fontSize = 12.sp, color = c.muted)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { cat ->
                                FilterChipBox(cat.name, selectedCatId == cat.id) { selectedCatId = cat.id }
                            }
                        }
                    }
                }
                OutlinedTextField(value = amtText, onValueChange = { amtText = it.filter(Char::isDigit) }, label = { Text("Nominal (Rp)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dateISO, onValueChange = { dateISO = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan (mis. token modem)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = selectedCatId > 0L && (amtText.toLongOrNull() ?: 0L) > 0L,
                onClick = { onSave(selectedCatId, dateISO.trim(), amtText.toLongOrNull() ?: 0L, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) { Text("Simpan") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal", color = c.ink) }
        },
    )
}
