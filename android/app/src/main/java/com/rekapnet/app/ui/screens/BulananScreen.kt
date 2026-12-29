package com.rekapnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.data.BillHistoryItem
import com.rekapnet.app.data.CustomerRow
import com.rekapnet.app.ui.components.CardBox
import com.rekapnet.app.ui.components.FilterChipBox
import com.rekapnet.app.ui.components.StatusChip
import com.rekapnet.app.ui.components.TnumStyle
import com.rekapnet.app.ui.components.formatDateIndo
import com.rekapnet.app.ui.components.formatRp
import com.rekapnet.app.ui.components.monthNameShort
import com.rekapnet.app.ui.components.todayISO
import com.rekapnet.app.ui.theme.LocalRekapColors

@Composable
fun BulananScreen(
    year: Int,
    month: Int,
    allCustomers: List<CustomerRow>,
    monthlyTotal: Long,
    query: String,
    statusFilter: String,
    onQueryChange: (String) -> Unit,
    onStatusFilter: (String) -> Unit,
    onLoadHistory: (Long) -> List<BillHistoryItem>,
    onSaveBill: (customerId: Long, amount: Long, paidDate: String, status: String, notes: String) -> Unit,
    onAddCustomer: (name: String, defaultAmt: Long, dueDay: Int, status: String, notes: String) -> Unit,
    onUpdateCustomer: (id: Long, name: String, defaultAmt: Long, dueDay: Int, status: String, notes: String) -> Unit,
) {
    val c = LocalRekapColors.current
    var editingCustomer by remember { mutableStateOf<CustomerRow?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    // Instant in-memory filtering (0 ms, no Go IPC call while typing or toggling filters).
    val filtered = remember(allCustomers, query, statusFilter) {
        val q = query.trim().lowercase()
        allCustomers.filter { row ->
            if (q.isNotEmpty() && !row.name.lowercase().contains(q)) return@filter false
            when (statusFilter) {
                "paid" -> row.billStatus == "paid"
                "unpaid" -> row.billStatus == "overdue" || row.billStatus == "due_today" || row.billStatus == "upcoming" || row.billStatus == "unpaid"
                "inactive" -> row.billStatus == "inactive" || row.billStatus == "paused"
                else -> true
            }
        }
    }
    val paidCount = remember(allCustomers) { allCustomers.count { it.billStatus == "paid" } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tagihan Bulanan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Text(
                        "Total: ${formatRp(monthlyTotal)} ($paidCount lunas)",
                        fontSize = 12.sp,
                        color = c.muted,
                        style = TnumStyle,
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) {
                    Text("+ Pelanggan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Cari nama pelanggan") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
            )
        }

        item(key = "chips") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipBox("Semua (${allCustomers.size})", statusFilter == "") { onStatusFilter("") }
                FilterChipBox("Lunas ($paidCount)", statusFilter == "paid") { onStatusFilter("paid") }
                FilterChipBox("Belum", statusFilter == "unpaid") { onStatusFilter("unpaid") }
                FilterChipBox("Nonaktif", statusFilter == "inactive") { onStatusFilter("inactive") }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                CardBox {
                    Text("Tidak ada pelanggan yang cocok dengan filter ini.", fontSize = 13.sp, color = c.muted)
                }
            }
        } else {
            itemsIndexed(
                items = filtered,
                key = { _, row -> row.id },
            ) { idx, row ->
                val shape = when {
                    filtered.size == 1 -> RoundedCornerShape(12.dp)
                    idx == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    idx == filtered.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                Surface(
                    shape = shape,
                    color = c.card,
                    border = BorderStroke(1.dp, c.divider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCustomer = row }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "${row.sortOrder}. ${row.name}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                StatusChip(row.billStatus)
                            }
                            val dueText = if (row.dueDay > 0) "Jatuh tempo tgl ${row.dueDay}" else "Jatuh tempo belum diatur"
                            val paidText = if (row.paidDate.isNotBlank()) " · Bayar ${formatDateIndo(row.paidDate)}" else ""
                            Text(dueText + paidText, fontSize = 12.sp, color = c.muted)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (row.amount > 0) formatRp(row.amount) else "-",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.ink,
                                style = TnumStyle,
                            )
                            Text("Ubah", fontSize = 12.sp, color = c.primarySoftInk, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    editingCustomer?.let { cust ->
        BillEditDialog(
            customer = cust,
            year = year,
            month = month,
            history = remember(cust.id, year) { runCatching { onLoadHistory(cust.id) }.getOrDefault(emptyList()) },
            onDismiss = { editingCustomer = null },
            onSaveBill = { amt, dateISO, billSt, billNote ->
                onSaveBill(cust.id, amt, dateISO, billSt, billNote)
                editingCustomer = null
            },
            onSaveMaster = { name, defAmt, dueDay, masterSt, masterNote ->
                onUpdateCustomer(cust.id, name, defAmt, dueDay, masterSt, masterNote)
                editingCustomer = null
            },
        )
    }

    if (showAddDialog) {
        AddCustomerDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, amt, due, st, note ->
                onAddCustomer(name, amt, due, st, note)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun BillEditDialog(
    customer: CustomerRow,
    year: Int,
    month: Int,
    history: List<BillHistoryItem>,
    onDismiss: () -> Unit,
    onSaveBill: (Long, String, String, String) -> Unit,
    onSaveMaster: (String, Long, Int, String, String) -> Unit,
) {
    val c = LocalRekapColors.current
    var modeMaster by remember { mutableStateOf(false) }

    var amtText by remember { mutableStateOf((if (customer.amount > 0) customer.amount else customer.defaultAmount).toString()) }
    var paidDate by remember { mutableStateOf(customer.paidDate.ifBlank { todayISO() }) }
    var billStatus by remember { mutableStateOf(if (customer.billStatus == "paid") "paid" else "unpaid") }
    var billNotes by remember { mutableStateOf(customer.billNotes) }

    var nameText by remember { mutableStateOf(customer.name) }
    var defAmtText by remember { mutableStateOf(customer.defaultAmount.toString()) }
    var dueDayText by remember { mutableStateOf(if (customer.dueDay > 0) customer.dueDay.toString() else "") }
    var masterStatus by remember { mutableStateOf(customer.customerState) }
    var masterNotes by remember { mutableStateOf(customer.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = {
            Text(
                if (modeMaster) "Edit Data Pelanggan" else "${customer.name} · ${monthNameShort(month)} $year",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.ink,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipBox("Pembayaran", !modeMaster) { modeMaster = false }
                    FilterChipBox("Profil & Tarif", modeMaster) { modeMaster = true }
                }

                if (!modeMaster) {
                    OutlinedTextField(
                        value = amtText,
                        onValueChange = { amtText = it.filter(Char::isDigit) },
                        label = { Text("Nominal (Rp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = paidDate,
                        onValueChange = { paidDate = it },
                        label = { Text("Tanggal bayar (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChipBox("Lunas", billStatus == "paid") { billStatus = "paid" }
                        FilterChipBox("Belum", billStatus == "unpaid") { billStatus = "unpaid" }
                        FilterChipBox("Jeda", billStatus == "paused") { billStatus = "paused" }
                    }
                    OutlinedTextField(
                        value = billNotes,
                        onValueChange = { billNotes = it },
                        label = { Text("Catatan bulan ini") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (history.isNotEmpty()) {
                        Text(
                            "Riwayat $year: " + history.joinToString(", ") {
                                "${monthNameShort(it.month)} ${formatRp(it.amountPaid).removePrefix("Rp")}"
                            },
                            fontSize = 12.sp,
                            color = c.muted,
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        label = { Text("Nama pelanggan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = defAmtText,
                        onValueChange = { defAmtText = it.filter(Char::isDigit) },
                        label = { Text("Tarif default (Rp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Tanggal jatuh tempo (1-31)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChipBox("Aktif", masterStatus == "active") { masterStatus = "active" }
                        FilterChipBox("Jeda", masterStatus == "paused") { masterStatus = "paused" }
                        FilterChipBox("Nonaktif", masterStatus == "inactive") { masterStatus = "inactive" }
                    }
                    OutlinedTextField(
                        value = masterNotes,
                        onValueChange = { masterNotes = it },
                        label = { Text("Catatan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!modeMaster) {
                        onSaveBill(amtText.toLongOrNull() ?: 0L, paidDate.trim(), billStatus, billNotes)
                    } else {
                        val dd = (dueDayText.toIntOrNull() ?: 0).coerceIn(0, 31)
                        onSaveMaster(nameText.trim(), defAmtText.toLongOrNull() ?: 0L, dd, masterStatus, masterNotes)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = c.muted) }
        },
    )
}

@Composable
private fun AddCustomerDialog(
    onDismiss: () -> Unit,
    onSave: (String, Long, Int, String, String) -> Unit,
) {
    val c = LocalRekapColors.current
    var name by remember { mutableStateOf("") }
    var amt by remember { mutableStateOf("150000") }
    var due by remember { mutableStateOf("17") }
    var status by remember { mutableStateOf("active") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("Tambah Pelanggan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama pelanggan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amt, onValueChange = { amt = it.filter(Char::isDigit) }, label = { Text("Tarif per bulan (Rp)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = due, onValueChange = { due = it.filter(Char::isDigit).take(2) }, label = { Text("Tanggal jatuh tempo (1-31)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipBox("Aktif", status == "active") { status = "active" }
                    FilterChipBox("Nonaktif", status == "inactive") { status = "inactive" }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim().uppercase(), amt.toLongOrNull() ?: 0L, (due.toIntOrNull() ?: 0).coerceIn(0, 31), status, notes)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) { Text("Simpan") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal", color = c.ink) }
        },
    )
}
