package com.rekapnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.data.AgentSummary
import com.rekapnet.app.data.DepositItem
import com.rekapnet.app.data.VoucherOverview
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
fun VoucherScreen(
    data: VoucherOverview,
    allAgents: List<AgentSummary>,
    openDeposit: Boolean,
    onConsumeOpenDeposit: () -> Unit,
    onAddDeposit: (agentId: Long, dateISO: String, amount: Long, notes: String) -> Unit,
    onUpdateDeposit: (id: Long, agentId: Long, dateISO: String, amount: Long, notes: String) -> Unit,
    onDeleteDeposits: (ids: List<Long>) -> Unit,
    onSaveAgent: (id: Long, name: String, isActive: Boolean, notes: String) -> Unit,
) {
    val c = LocalRekapColors.current
    var subTab by remember { mutableStateOf("agen") }
    var selectedChartMonth by remember { mutableIntStateOf(data.month) }
    var showAddDeposit by remember { mutableStateOf(false) }
    var editingDeposit by remember { mutableStateOf<DepositItem?>(null) }
    var showManageAgents by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var pendingDelete by remember { mutableStateOf<Pair<List<Long>, String>?>(null) }

    val visibleDepositIds = remember(data.deposits) { data.deposits.map { it.id }.toSet() }
    val selecting = subTab == "riwayat" && selectedIds.isNotEmpty()

    LaunchedEffect(data.year, data.month, subTab) {
        selectedIds = emptySet()
    }
    LaunchedEffect(visibleDepositIds) {
        if (selectedIds.isNotEmpty()) selectedIds = selectedIds.intersect(visibleDepositIds)
    }

    LaunchedEffect(openDeposit) {
        if (openDeposit) {
            showAddDeposit = true
            onConsumeOpenDeposit()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionBar(
                count = selectedIds.size,
                allSelected = visibleDepositIds.isNotEmpty() && selectedIds.size == visibleDepositIds.size,
                onToggleAll = {
                    selectedIds = if (selectedIds.size == visibleDepositIds.size) emptySet() else visibleDepositIds
                },
                onCancel = { selectedIds = emptySet() },
                onDelete = {
                    val ids = selectedIds.toList()
                    pendingDelete = ids to "Yakin ingin menghapus ${ids.size} setoran voucher terpilih? Tindakan ini tidak bisa dibatalkan."
                },
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        item(key = "header") {
            CardBox {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Total Voucher · ${monthNameFull(data.month)} ${data.year}", fontSize = 12.sp, color = c.muted)
                        Text(
                            formatRp(data.monthTotal),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.ink,
                            style = TnumStyle,
                        )
                        Text("${data.depositDays} tanggal setor", fontSize = 12.sp, color = c.muted)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { showAddDeposit = true },
                            modifier = Modifier.heightIn(min = 44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        ) {
                            Text("+ Setoran", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "Kelola agen",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.primarySoftInk,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showManageAgents = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        item(key = "subtab") {
            SegmentedBar(
                options = listOf("agen" to "Per Agen", "riwayat" to "Riwayat", "tahun" to "Rekap ${data.year}"),
                selected = subTab,
                onSelect = { subTab = it },
            )
        }

        when (subTab) {
            "agen" -> {
                if (data.agents.isEmpty()) {
                    item(key = "empty_ag") {
                        CardBox {
                            Text("Belum ada agen voucher. Pilih Kelola agen untuk menambahkan.", fontSize = 13.sp, color = c.muted)
                        }
                    }
                } else {
                    val maxTotal = (data.agents.maxOfOrNull { it.total } ?: 1L).coerceAtLeast(1L)
                    itemsIndexed(data.agents, key = { _, ag -> ag.id }) { idx, ag ->
                        val shape = when {
                            data.agents.size == 1 -> RoundedCornerShape(12.dp)
                            idx == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                            idx == data.agents.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Surface(shape = shape, color = c.card, border = BorderStroke(1.dp, c.divider)) {
                            val displayName = if (ag.name.isBlank()) "-" else ag.name
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(displayName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                        if (ag.name.isBlank() && ag.notes.isNotBlank()) {
                                            Text(ag.notes, fontSize = 12.sp, color = c.muted)
                                        }
                                    }
                                    Text(formatRp(ag.total), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink, style = TnumStyle)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(c.cardSubtle),
                                    ) {
                                        val frac = ag.total.toFloat() / maxTotal.toFloat()
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac.coerceIn(0f, 1f))
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(c.primary),
                                        )
                                    }
                                    Text("${ag.count}x setor", fontSize = 12.sp, color = c.muted)
                                }
                            }
                        }
                    }
                }
            }

            "riwayat" -> {
                if (data.deposits.isEmpty()) {
                    item(key = "empty_dep") {
                        CardBox {
                            Text("Belum ada setoran voucher pada bulan ${monthNameFull(data.month)} ${data.year}.", fontSize = 13.sp, color = c.muted)
                        }
                    }
                } else {
                    itemsIndexed(data.deposits, key = { _, d -> d.id }) { idx, d ->
                        val shape = when {
                            data.deposits.size == 1 -> RoundedCornerShape(12.dp)
                            idx == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                            idx == data.deposits.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        val isSelected = d.id in selectedIds
                        Surface(
                            shape = shape,
                            color = if (isSelected) c.accentSoft else c.card,
                            border = BorderStroke(1.dp, if (isSelected) c.accent else c.divider),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onLongClickLabel = "Pilih untuk hapus",
                                        onClick = {
                                            if (selecting) {
                                                selectedIds = if (isSelected) selectedIds - d.id else selectedIds + d.id
                                            } else {
                                                editingDeposit = d
                                            }
                                        },
                                        onLongClick = { selectedIds = selectedIds + d.id },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selecting) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = null,
                                        modifier = Modifier.padding(end = 8.dp),
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = c.accent,
                                            checkmarkColor = c.onAccent,
                                            uncheckedColor = c.controlBorder,
                                        ),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        d.agentName.ifBlank { "-" },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        formatDateIndo(d.date) + if (d.notes.isNotBlank()) " · ${d.notes}" else "",
                                        fontSize = 12.sp,
                                        color = c.muted,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(formatRp(d.amount), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (isSelected) c.accentSoftInk else c.primarySoftInk, style = TnumStyle)
                                    if (!selecting) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TextButton(
                                                onClick = { editingDeposit = d },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text("Ubah", fontSize = 12.sp, color = c.primarySoftInk)
                                            }
                                            TextButton(
                                                onClick = {
                                                    pendingDelete = listOf(d.id) to "Yakin ingin menghapus setoran ${d.agentName.ifBlank { "-" }} (${formatDateIndo(d.date)}, ${formatRp(d.amount)})?"
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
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

            else -> {
                item(key = "chart") {
                    val maxVal = (data.monthlyChart.maxOfOrNull { it.total } ?: 1L).coerceAtLeast(1L)
                    val selectedItem = data.monthlyChart.find { it.month == selectedChartMonth }
                        ?: data.monthlyChart.lastOrNull()
                    CardBox {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column {
                                Text("Setoran voucher per bulan tahun ${data.year}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                Text("Total setahun: ${formatRp(data.yearTotal)}", fontSize = 12.sp, color = c.muted, style = TnumStyle)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().height(140.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                data.monthlyChart.forEach { item ->
                                    val active = item.month == selectedChartMonth
                                    val barFrac = (item.total.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { selectedChartMonth = item.month },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height((108f * barFrac).coerceAtLeast(if (item.total > 0) 6f else 2f).dp)
                                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                                .background(if (active) c.accent else c.primary),
                                        )
                                        Text(
                                            text = monthNameShort(item.month).take(1),
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            color = if (active) c.ink else c.muted,
                                        )
                                    }
                                }
                            }
                            DashedDivider()
                            if (selectedItem != null) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${monthNameFull(selectedItem.month)} ${data.year}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                    Text(formatRp(selectedItem.total), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink, style = TnumStyle)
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
            title = if (ids.size == 1) "Hapus Setoran?" else "Hapus ${ids.size} Setoran?",
            message = message,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                onDeleteDeposits(ids)
                pendingDelete = null
                selectedIds = emptySet()
            },
        )
    }

    if (showAddDeposit) {
        DepositDialog(
            agents = allAgents.filter { it.isActive }.ifEmpty { allAgents },
            existing = null,
            onDismiss = { showAddDeposit = false },
            onSave = { agId, dt, amt, note ->
                onAddDeposit(agId, dt, amt, note)
                showAddDeposit = false
            },
        )
    }

    editingDeposit?.let { dep ->
        DepositDialog(
            agents = allAgents.filter { it.isActive || it.id == dep.agentId }.ifEmpty { allAgents },
            existing = dep,
            onDismiss = { editingDeposit = null },
            onSave = { agId, dt, amt, note ->
                onUpdateDeposit(dep.id, agId, dt, amt, note)
                editingDeposit = null
            },
        )
    }

    if (showManageAgents) {
        ManageAgentsDialog(
            agents = allAgents,
            onDismiss = { showManageAgents = false },
            onSaveAgent = onSaveAgent,
        )
    }
}

@Composable
private fun DepositDialog(
    agents: List<AgentSummary>,
    existing: DepositItem?,
    onDismiss: () -> Unit,
    onSave: (Long, String, Long, String) -> Unit,
) {
    val c = LocalRekapColors.current
    var selectedAgentId by remember(existing) { mutableStateOf(existing?.agentId ?: agents.firstOrNull()?.id ?: 0L) }
    var dateISO by remember(existing) { mutableStateOf(existing?.date ?: todayISO()) }
    var amtText by remember(existing) { mutableStateOf(existing?.amount?.toString() ?: "80000") }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = {
            Text(
                if (existing == null) "Tambah Setoran Voucher" else "Edit Setoran Voucher",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (agents.isEmpty()) {
                    Text("Tambahkan agen dulu melalui menu Kelola agen.", fontSize = 13.sp, color = c.muted)
                } else {
                    Text("Pilih agen", fontSize = 12.sp, color = c.muted)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        agents.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { ag ->
                                    FilterChipBox(ag.name.ifBlank { "-" }, selectedAgentId == ag.id) { selectedAgentId = ag.id }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChipBox("Rp40.000", amtText == "40000") { amtText = "40000" }
                        FilterChipBox("Rp80.000", amtText == "80000") { amtText = "80000" }
                    }
                    OutlinedTextField(value = amtText, onValueChange = { amtText = it.filter(Char::isDigit) }, label = { Text("Nominal (Rp)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dateISO, onValueChange = { dateISO = it }, label = { Text("Tanggal setor (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedAgentId > 0L && (amtText.toLongOrNull() ?: 0L) > 0L,
                onClick = { onSave(selectedAgentId, dateISO.trim(), amtText.toLongOrNull() ?: 0L, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) { Text("Simpan") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal", color = c.ink) }
        },
    )
}

@Composable
private fun ManageAgentsDialog(
    agents: List<AgentSummary>,
    onDismiss: () -> Unit,
    onSaveAgent: (Long, String, Boolean, String) -> Unit,
) {
    val c = LocalRekapColors.current
    var newName by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<AgentSummary?>(null) }
    var editName by remember { mutableStateOf("") }
    var editActive by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("Kelola Agen Voucher", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Tambah agen baru") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onSaveAgent(0L, newName.trim(), true, "")
                                newName = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text("Tambah") }
                }

                editing?.let { ed ->
                    Surface(shape = RoundedCornerShape(10.dp), color = c.cardSubtle) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Ubah agen ${ed.notes.ifBlank { ed.name }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                            OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Nama agen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChipBox("Aktif", editActive) { editActive = true }
                                FilterChipBox("Nonaktif", !editActive) { editActive = false }
                                Button(
                                    onClick = {
                                        onSaveAgent(ed.id, editName, editActive, ed.notes)
                                        editing = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                ) { Text("Simpan") }
                            }
                        }
                    }
                }

                HorizontalDivider(color = c.divider)
                agents.take(16).forEach { ag ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editing = ag
                                editName = ag.name
                                editActive = ag.isActive
                            }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(if (ag.name.isBlank()) "- (${ag.notes})" else ag.name, fontSize = 13.sp, color = c.ink)
                        Text(if (ag.isActive) "Aktif" else "Nonaktif", fontSize = 12.sp, color = c.muted)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Selesai", color = c.primarySoftInk) }
        },
    )
}
