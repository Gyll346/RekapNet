package com.rekapnet.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.ui.theme.LocalRekapColors
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

val TnumStyle = TextStyle(fontFeatureSettings = "tnum")

private val idLocale = Locale.forLanguageTag("id-ID")
private val monthsFull = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember",
)
private val monthsShort = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Ags", "Sep", "Okt", "Nov", "Des",
)

fun monthNameFull(month: Int): String = monthsFull.getOrElse(month - 1) { "" }
fun monthNameShort(month: Int): String = monthsShort.getOrElse(month - 1) { "" }

fun formatRp(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(idLocale)
    val neg = amount < 0
    val abs = if (amount == Long.MIN_VALUE) 0L else kotlin.math.abs(amount)
    return (if (neg) "-" else "") + "Rp" + nf.format(abs)
}

fun formatDateIndo(iso: String): String {
    if (iso.isBlank()) return ""
    return runCatching {
        val d = LocalDate.parse(iso)
        "${d.dayOfMonth} ${monthNameShort(d.monthValue)} ${d.year}"
    }.getOrDefault(iso)
}

fun todayISO(): String = LocalDate.now().toString()

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = LocalRekapColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.divider),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = { content() })
    }
}

@Composable
fun DashedDivider(modifier: Modifier = Modifier) {
    val c = LocalRekapColors.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        drawLine(
            color = c.divider,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f),
        )
    }
}

@Composable
fun SegmentedBar(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalRekapColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardSubtle)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (key, label) ->
            val active = selected == key
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) c.card else Color.Transparent)
                    .then(
                        if (active) Modifier.border(1.dp, c.divider, RoundedCornerShape(7.dp))
                        else Modifier,
                    )
                    .clickable { onSelect(key) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) c.ink else c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusChip(status: String) {
    val c = LocalRekapColors.current
    val (bg, fg, label) = when (status) {
        "paid" -> Triple(c.primarySoft, c.primarySoftInk, "Lunas")
        "due_today" -> Triple(c.warnSoft, c.warnInk, "Hari ini")
        "upcoming" -> Triple(c.warnSoft, c.warnInk, "Belum")
        "overdue" -> Triple(c.accentSoft, c.accentSoftInk, "Telat")
        "paused" -> Triple(c.cardSubtle, c.muted, "Jeda")
        "inactive" -> Triple(c.cardSubtle, c.muted, "Nonaktif")
        else -> Triple(c.cardSubtle, c.muted, "Belum")
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val sw = 1.6.dp.toPx()
            val s = Stroke(width = sw, cap = StrokeCap.Round)
            when (status) {
                "paid" -> {
                    drawLine(fg, Offset(size.width * 0.1f, size.height * 0.55f), Offset(size.width * 0.42f, size.height * 0.85f), sw, StrokeCap.Round)
                    drawLine(fg, Offset(size.width * 0.42f, size.height * 0.85f), Offset(size.width * 0.9f, size.height * 0.18f), sw, StrokeCap.Round)
                }
                "overdue" -> {
                    drawLine(fg, Offset(size.width / 2f, size.height * 0.12f), Offset(size.width / 2f, size.height * 0.6f), sw, StrokeCap.Round)
                    drawCircle(fg, radius = 1.dp.toPx(), center = Offset(size.width / 2f, size.height * 0.85f))
                }
                "due_today", "upcoming" -> {
                    drawCircle(fg, radius = size.minDimension * 0.42f, style = s)
                    drawLine(fg, Offset(size.width / 2f, size.height * 0.28f), Offset(size.width / 2f, size.height * 0.55f), 1.3.dp.toPx(), StrokeCap.Round)
                }
                else -> {
                    drawLine(fg, Offset(size.width * 0.18f, size.height / 2f), Offset(size.width * 0.82f, size.height / 2f), sw, StrokeCap.Round)
                }
            }
        }
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

@Composable
fun FilterChipBox(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalRekapColors.current
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) c.primarySoft else c.card)
            .border(1.dp, if (active) c.primary else c.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) c.primarySoftInk else c.muted,
            maxLines = 1,
        )
    }
}

@Composable
fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onToggleAll: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalRekapColors.current
    Surface(color = c.cardSubtle) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$count dipilih", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    TextButton(onClick = onCancel) {
                        Text("Batal", fontSize = 13.sp, color = c.muted)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onToggleAll) {
                        Text(
                            if (allSelected) "Lepas semua" else "Pilih semua",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.primarySoftInk,
                        )
                    }
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.heightIn(min = 44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    ) {
                        Text("Hapus ($count)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            HorizontalDivider(color = c.divider)
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val c = LocalRekapColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink) },
        text = { Text(message, fontSize = 14.sp, color = c.muted) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) { Text("Hapus") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal", color = c.ink) }
        },
    )
}
