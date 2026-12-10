package dev.itsricky.sockstether

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOLD_SECONDS = 8

@Composable
internal fun SignalFinderSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val live by SignalSurvey.live.collectAsState()
    val spots by SignalSurvey.spots.collectAsState()
    val error by SignalSurvey.error.collectAsState()
    var on by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf<Int?>(null) }
    var testingId by remember { mutableStateOf<Int?>(null) }
    var spotName by remember { mutableStateOf("") }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) on = true else SignalSurvey.error.value = "Allow the Phone permission so the app can read signal strength."
    }

    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        while (true) {
            withContext(Dispatchers.IO) { SignalSurvey.sample(ctx) }
            delay(1000)
        }
    }

    Section("Signal finder") {
        Text(
            "Find the best mobile signal in your place. Turn it on, walk around, and at each spot hold still and tap Save. " +
                "The best spot is where the phone (and the hotspot) should sit.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                if (on) { on = false; SignalSurvey.live.value = null }
                else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) on = true
                else permission.launch(Manifest.permission.READ_PHONE_STATE)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (on) "Stop finder" else "Start finder") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (on) {
            val r = live
            if (r == null) {
                if (error == null) Text("Reading signal…")
            } else {
                Text("${r.dbm} dBm · ${r.tech} · ${SignalSurvey.quality(r.dbm)}", fontSize = 22.sp, fontFamily = FontFamily.Monospace)
                LinearProgressIndicator(progress = { ((r.dbm + 130) / 80f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("Closer to 0 is better (-80 is strong, -110 is weak).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = spotName, onValueChange = { spotName = it.take(24) },
                    label = { Text("Spot name (optional)") }, singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = holding == null && live != null,
                    onClick = {
                        scope.launch {
                            for (i in 1..HOLD_SECONDS) { holding = i; delay(1000) }
                            val name = spotName.ifBlank { "Spot ${spots.size + 1}" }
                            if (!SignalSurvey.saveSpot(name, HOLD_SECONDS * 1000L)) SignalSurvey.error.value = "No readings while holding still. Try again."
                            spotName = ""
                            holding = null
                        }
                    },
                ) { Text(holding?.let { "Hold still $it/$HOLD_SECONDS" } ?: "Save spot") }
            }
        }

        if (spots.isNotEmpty()) {
            val ranked = spots.sortedByDescending { it.dbm }
            val fastest = spots.filter { it.mbps != null }.maxByOrNull { it.mbps!! }?.id
            Text("Spots, best signal first", style = MaterialTheme.typography.titleSmall)
            ranked.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text((if (i == 0) "★ " else "") + s.name + (if (s.id == fastest && spots.count { it.mbps != null } > 1) " · fastest" else ""))
                        Text(
                            "${s.dbm} dBm · ${s.tech} · ${SignalSurvey.quality(s.dbm)}" + (s.mbps?.let { " · %.1f Mbps".format(it) } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        enabled = testingId == null,
                        onClick = {
                            scope.launch {
                                testingId = s.id
                                val m = SignalSurvey.speedTest(ctx)
                                if (m == null) SignalSurvey.error.value = "Speed test failed. Is mobile data on?" else SignalSurvey.setSpeed(s.id, m)
                                testingId = null
                            }
                        },
                    ) { Text(if (testingId == s.id) "Testing…" else "Speed test") }
                }
            }
            Text(
                "A speed test downloads about 10 MB over mobile data, and you should be standing at that spot. Signal strength is a good guide, but tower load changes speed too.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton({ SignalSurvey.clear() }) { Text("Clear spots") }
        }
    }
}
