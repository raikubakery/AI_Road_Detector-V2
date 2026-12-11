package com.airoad.detector

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Plates: scan Malaysian number plates, review the doubtful ones, search and correct. */
@Composable
fun AnprScreen(m: AppModel) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var reviewOnly by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlateRecord?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val all = remember(m.store.version) { m.store.plates() }
    val q = query.uppercase().filter { it.isLetterOrDigit() || it == ' ' }.trim()
    val qCompact = q.replace(" ", "")
    val shown = all.filter { p ->
        (!reviewOnly || p.uncertain) &&
            (qCompact.isEmpty() || p.plate.contains(qCompact) || stateOf(p.plate).uppercase().contains(q))
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        if (m.scanningPlates) {
            Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
                CameraView(m, Modifier.fillMaxSize())
            }
            Text(
                "Aim at the back of a vehicle. Get close enough for the plate to be sharp.",
                fontSize = 11.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        if (m.scanningPlates) {
            OutlinedButton(onClick = { m.scanningPlates = false }, modifier = Modifier.fillMaxWidth()) {
                Text("Stop plate scan", color = Red)
            }
        } else {
            Button(
                onClick = { m.scanningPlates = true }, modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary)
            ) { Text("Start plate scan", fontWeight = FontWeight.Bold) }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Find a plate, prefix or state") },
            singleLine = true
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !reviewOnly, onClick = { reviewOnly = false }, label = { Text("Everything (${all.size})") })
            FilterChip(selected = reviewOnly, onClick = { reviewOnly = true }, label = { Text("Needs review (${all.count { it.uncertain }})") })
            Spacer(Modifier.weight(1f))
            if (all.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("Wipe", color = Red) }
        }

        if (shown.isEmpty()) {
            Text("Nothing here yet.", color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shown, key = { it.id }) { p -> PlateRow(p, m, onEdit = { editing = p }) }
        }
    }

    editing?.let { rec ->
        var text by remember(rec.id) { mutableStateOf(rec.plate) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Correct this plate") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it.uppercase().filter { c -> c.isLetterOrDigit() } }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.length >= 2) m.store.updatePlate(rec.id, text, 100, false)
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Wipe all plates?") },
            text = { Text("Removes every saved plate and image from this phone.") },
            confirmButton = { TextButton(onClick = { m.store.deleteAllPlates(); confirmClear = false }) { Text("Wipe", color = Red) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PlateRow(p: PlateRecord, m: AppModel, onEdit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val heat = when { p.confidence >= 85 -> cs.tertiary; p.confidence >= 70 -> cs.primary; else -> Amber }
    HudCard(Modifier.fillMaxWidth(), border = heat) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // plate drawn like a Malaysian plate: white background, black text
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White)
                        .border(2.dp, Color.Black, RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Text(
                        formatPlate(p.plate), color = Color.Black, fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold, fontSize = 24.sp
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { p.confidence / 100f }, color = heat, modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                    Text("  ${p.confidence}%", fontSize = 12.sp, color = heat)
                }
                Text(
                    p.vehicle.replaceFirstChar { it.uppercase() } + (if (p.uncertain) " · needs review" else " · looks right") +
                        (stateOf(p.plate).let { if (it.isNotEmpty()) " · $it" else "" }),
                    fontSize = 12.sp, color = cs.onSurfaceVariant
                )
                val gps = if (p.lat != null && p.lon != null) " · %.4f, %.4f".format(p.lat, p.lon) else ""
                Text(fmtTime(p.timeMs) + gps, fontSize = 10.sp, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.width(10.dp))
            val img = remember(p.imagePath) { p.imagePath?.let { loadThumb(it, 2) } }
            Column(horizontalAlignment = Alignment.End) {
                if (img != null) {
                    Image(img, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(84.dp).height(56.dp).clip(RoundedCornerShape(8.dp)))
                }
                Row {
                    TextButton(onClick = onEdit) { Text("Fix", fontSize = 12.sp) }
                    TextButton(onClick = { m.store.deletePlate(p.id) }) { Text("Remove", fontSize = 12.sp, color = Red) }
                }
            }
        }
    }
}
