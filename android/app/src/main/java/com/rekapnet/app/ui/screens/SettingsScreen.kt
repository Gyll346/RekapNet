package com.rekapnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rekapnet.app.data.AppSettings
import com.rekapnet.app.ui.components.CardBox
import com.rekapnet.app.ui.theme.LocalRekapColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSaveSettings: (AppSettings) -> Unit,
    onTestNotification: () -> Unit,
    onImportExcel: () -> Unit,
    onExportExcel: () -> Unit,
    onBackupData: () -> Unit,
) {
    val c = LocalRekapColors.current
    var timeText by remember(settings.reminderTime) { mutableStateOf(settings.reminderTime) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hdr") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 44.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, c.controlBorder),
            ) {
                Text("Kembali", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("Pengaturan & Data", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
        }
        }

        // Pengingat Jatuh Tempo
        item(key = "rem") {
        CardBox {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pengingat Jatuh Tempo", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                Text(
                    "Notifikasi tetap muncul sesuai jadwal walau aplikasi sedang ditutup.",
                    fontSize = 12.sp,
                    color = c.muted,
                )

                val cbColors = CheckboxDefaults.colors(checkedColor = c.primary, checkmarkColor = c.onPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingatkan H-3 sebelum jatuh tempo", fontSize = 13.sp, color = c.ink)
                    Checkbox(checked = settings.reminderH3, colors = cbColors, onCheckedChange = {
                        onSaveSettings(settings.copy(reminderH3 = it))
                    })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingatkan pada hari jatuh tempo (H-0)", fontSize = 13.sp, color = c.ink)
                    Checkbox(checked = settings.reminderH0, colors = cbColors, onCheckedChange = {
                        onSaveSettings(settings.copy(reminderH0 = it))
                    })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingatkan jika terlambat bayar (H+1)", fontSize = 13.sp, color = c.ink)
                    Checkbox(checked = settings.reminderH1, colors = cbColors, onCheckedChange = {
                        onSaveSettings(settings.copy(reminderH1 = it))
                    })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Jam (HH:MM)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { onSaveSettings(settings.copy(reminderTime = timeText.trim().ifBlank { "08:00" })) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.controlBorder),
                    ) {
                        Text("Simpan Jam", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = onTestNotification,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                ) {
                    Text("Uji Notifikasi Sekarang", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }

        // Tema Tampilan
        item(key = "theme") {
        CardBox {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Tema Tampilan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                    Text(
                        if (settings.theme == "dark") "Saat ini: Mode Gelap" else "Saat ini: Mode Terang",
                        fontSize = 12.sp,
                        color = c.muted,
                    )
                }
                OutlinedButton(
                    onClick = {
                        val next = if (settings.theme == "dark") "light" else "dark"
                        onSaveSettings(settings.copy(theme = next))
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.controlBorder),
                ) {
                    Text("Ganti Tema", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }

        // Data & Cadangan
        item(key = "data") {
        CardBox {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Data & Cadangan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                Text("Semua catatan tersimpan langsung di perangkat ini.", fontSize = 12.sp, color = c.muted)
                OutlinedButton(
                    onClick = onImportExcel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.divider),
                ) {
                    Text("Import ulang file Excel (.xlsx)", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                OutlinedButton(
                    onClick = onExportExcel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.divider),
                ) {
                    Text("Export laporan bulanan (.xlsx)", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                OutlinedButton(
                    onClick = onBackupData,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, c.divider),
                ) {
                    Text("Cadangkan data aplikasi", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        }
    }
}
