package com.example.rustengine.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.rustengine.domain.EngineConfigDto

@Composable
fun EngineConfigDialog(
    currentConfig: EngineConfigDto,
    onDismiss: () -> Unit,
    onSave: (EngineConfigDto) -> Unit
) {
    var depth by remember { mutableFloatStateOf(currentConfig.depth.toFloat()) }
    var iaLevel by remember { mutableFloatStateOf(currentConfig.iaLevel.toFloat()) }
    var durationMs by remember { mutableFloatStateOf(currentConfig.durationMs.toFloat()) }

    val levelLabels = listOf(
        "V1: Material Balance",
        "V2: Piece-Square Tables (PST)",
        "V3: Pawn Structure",
        "V4: Piece Mobility",
        "V5: Game Phase Interpolation",
        "V6: King Safety & Attack Weights"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AyaEngin Configuration") },
        text = {
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = "Evaluation Level: ${levelLabels.getOrElse(iaLevel.toInt() - 1) { "V${iaLevel.toInt()}" }}",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = iaLevel,
                    onValueChange = { iaLevel = it },
                    valueRange = 1f..6f,
                    steps = 4
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Search Depth: ${depth.toInt()} plies",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = depth,
                    onValueChange = { depth = it },
                    valueRange = 1f..12f,
                    steps = 10
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Search Budget: ${durationMs.toInt()} ms",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = durationMs,
                    onValueChange = { durationMs = it },
                    valueRange = 500f..10000f,
                    steps = 18
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    currentConfig.copy(
                        depth = depth.toInt(),
                        iaLevel = iaLevel.toInt(),
                        durationMs = durationMs.toLong()
                    )
                )
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
