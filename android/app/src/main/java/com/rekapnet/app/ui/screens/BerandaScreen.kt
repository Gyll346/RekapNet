package com.rekapnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.data.DueItem
import com.rekapnet.app.data.PeriodBar
import com.rekapnet.app.data.PeriodDashboardData
import com.rekapnet.app.ui.components.CardBox
import com.rekapnet.app.ui.components.DashedDivider
import com.rekapnet.app.ui.components.SegmentedBar
import com.rekapnet.app.ui.components.StatusChip
import com.rekapnet.app.ui.components.TnumStyle
import com.rekapnet.app.ui.components.formatRp
import com.rekapnet.app.ui.theme.LocalRekapColors

@Composable
fun BerandaScreen(
    data: PeriodDashboardData,
    periodMode: String,
    onPeriodMode: (String) -> Unit,
    onOpenPeriodPicker: () -> Unit,
    onSelectBreakdownBar: (PeriodBar) -> Unit,
    incomeFilter: String,
    onIncomeFilter: (String) -> Unit,
    onQuickDeposit: () -> Unit,
    onQuickExpense: () -> Unit,
    onPayDue: (DueItem) -> Unit,
    onSeeAllCustomers: () -> Unit,
    onImportExcel: () -> Unit,
    reminderTime: String,
) {
    val c = LocalRekapColors.current

    if (!data.hasAnyData) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            CardBox {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Belum ada catatan tagihan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Text(
                        "Import file Tagihan wifi.xlsx atau mulai tambah pelanggan pertama.",
                        fontSize = 13.sp,
                        color = c.muted,
                    )
                    Button(
                        onClick = onImportExcel,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) {
                        Text("Import Tagihan wifi.xlsx", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        return
    }

    val income = when (incomeFilter) {
        "bulanan" -> data.monthlyIn
        "voucheran" -> data.voucherIn
        else -> data.monthlyIn + data.voucherIn
    }
    val expense = if (incomeFilter == "voucheran") 0L else data.expenseTotal
    val net = income - expense
    val isDeficit = net < 0

    var selectedBarIdx by remember(data.mode, data.startDate, data.breakdown.size) {
        val def = when (data.mode) {
            "year" -> (data.month - 1).coerceIn(0, (data.breakdown.size - 1).coerceAtLeast(0))
            else -> data.breakdown.indexOfLast { it.income > 0L || it.out > 0L }.coerceAtLeast(0)
        }
        mutableIntStateOf(def)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "period") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SegmentedBar(
                    options = listOf("year" to "Tahun", "month" to "Bulan", "week" to "Minggu"),
                    selected = periodMode,
                    onSelect = onPeriodMode,
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenPeriodPicker),
                    shape = RoundedCornerShape(10.dp),
                    color = c.card,
                    border = BorderStroke(1.dp, c.divider),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(data.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                        Text(
                            text = when (periodMode) {
                                "year" -> "Pilih tahun"
                                "week" -> "Pilih minggu"
                                else -> "Pilih bulan"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.primarySoftInk,
                        )
                    }
                }
            }
        }

        item(key = "summary") {
            CardBox {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Saldo bersih · ${data.label}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isDeficit) c.accentSoft else c.primarySoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (isDeficit) "Defisit" else "Surplus",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDeficit) c.accentSoftInk else c.primarySoftInk,
                            )
                        }
                    }

                    Text(
                        text = formatRp(net),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDeficit) c.accentSoftInk else c.ink,
                        style = TnumStyle,
                    )

                    SegmentedBar(
                        options = listOf("semua" to "Semua", "bulanan" to "Bulanan", "voucheran" to "Voucher"),
                        selected = incomeFilter,
                        onSelect = onIncomeFilter,
                    )

                    DashedDivider()

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pemasukan", fontSize = 12.sp, color = c.muted)
                            Text(
                                formatRp(income),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.primarySoftInk,
                                style = TnumStyle,
                            )
                            if (incomeFilter == "semua") {
                                Text(
                                    "Bln ${formatRp(data.monthlyIn).removePrefix("Rp")} · Vcr ${formatRp(data.voucherIn).removePrefix("Rp")}",
                                    fontSize = 12.sp,
                                    color = c.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Pengeluaran", fontSize = 12.sp, color = c.muted)
                            Text(
                                formatRp(expense),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.ink,
                                style = TnumStyle,
                            )
                            Text(
                                if (incomeFilter == "voucheran") "Digabung di Semua" else "Ops ${formatRp(data.expenseOps).removePrefix("Rp")}",
                                fontSize = 12.sp,
                                color = c.muted,
                            )
                        }
                    }
                }
            }
        }

        if (data.breakdown.isNotEmpty()) {
            item(key = "breakdown") {
                val maxVal = (data.breakdown.maxOfOrNull { maxOf(it.income, it.out) } ?: 1L).coerceAtLeast(1L)
                val selBar = data.breakdown.getOrNull(selectedBarIdx) ?: data.breakdown.first()
                CardBox {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = when (data.mode) {
                                "year" -> "Pemasukan per bulan tahun ${data.year}"
                                "week" -> "Pemasukan harian (${data.label})"
                                else -> "Pemasukan per minggu (${data.label})"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().height(112.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            data.breakdown.forEachIndexed { idx, b ->
                                val active = idx == selectedBarIdx
                                val frac = (b.income.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedBarIdx = idx },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((82f * frac).coerceAtLeast(if (b.income > 0) 6f else 2f).dp)
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(if (active) c.accent else c.primary),
                                    )
                                    Text(
                                        text = b.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        color = if (active) c.ink else c.muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        DashedDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selBar.detail, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                Text(
                                    "Masuk ${formatRp(selBar.income)} · Keluar ${formatRp(selBar.out)}",
                                    fontSize = 12.sp,
                                    color = c.muted,
                                    style = TnumStyle,
                                )
                            }
                            if (data.mode == "year" || data.mode == "month") {
                                Text(
                                    text = if (data.mode == "year") "Buka bulan" else "Buka minggu",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.primarySoftInk,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectBreakdownBar(selBar) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "actions") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onQuickDeposit,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) {
                    Text("+ Setoran Voucher", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onQuickExpense,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.controlBorder),
                ) {
                    Text("Catat Keluar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1)
                }
            }
        }

        item(key = "due") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Perlu Ditagih (${data.dueReminders.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.ink,
                    )
                    Text(
                        text = "Lihat semua",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.primarySoftInk,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSeeAllCustomers)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }

                if (data.dueReminders.isEmpty()) {
                    CardBox {
                        Text(
                            "Tidak ada tagihan yang mendekati atau melewati jatuh tempo pada periode pengingat (${data.paidCount} lunas, ${data.inactiveCount} nonaktif).",
                            fontSize = 13.sp,
                            color = c.muted,
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.card,
                        border = BorderStroke(1.dp, c.divider),
                    ) {
                        Column {
                            data.dueReminders.take(8).forEachIndexed { idx, item ->
                                if (idx > 0) HorizontalDivider(color = c.divider)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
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
                                                item.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = c.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            StatusChip(item.status)
                                        }
                                        val sub = when {
                                            item.daysDiff < 0 -> "Jatuh tempo tgl ${item.dueDay} · ${formatRp(item.amount)}"
                                            item.daysDiff == 0 -> "Hari ini (tgl ${item.dueDay}) · ${formatRp(item.amount)}"
                                            else -> "${item.daysDiff} hari lagi (tgl ${item.dueDay}) · ${formatRp(item.amount)}"
                                        }
                                        Text(sub, fontSize = 12.sp, color = c.muted, style = TnumStyle)
                                    }
                                    Button(
                                        onClick = { onPayDue(item) },
                                        modifier = Modifier.heightIn(min = 44.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                    ) {
                                        Text("Bayar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (data.dueReminders.size > 8) {
                                HorizontalDivider(color = c.divider)
                                Text(
                                    text = "Tampilkan ${data.dueReminders.size - 8} tagihan lainnya di tab Bulanan",
                                    fontSize = 12.sp,
                                    color = c.primarySoftInk,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onSeeAllCustomers)
                                        .padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (data.monthNote.isNotBlank()) {
            item(key = "note") {
                CardBox {
                    Text("Catatan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.muted)
                    Text(data.monthNote, fontSize = 13.sp, color = c.ink, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }

        item(key = "footer") {
            Text(
                "Pengingat harian terjadwal pukul $reminderTime. Rekap: ${data.paidCount} lunas, ${data.unpaidCount} belum, ${data.inactiveCount} nonaktif.",
                fontSize = 12.sp,
                color = c.muted,
            )
        }
    }
}
