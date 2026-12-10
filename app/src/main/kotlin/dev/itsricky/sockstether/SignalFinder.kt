package dev.itsricky.sockstether

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.SignalCellularOff
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOLD_SECONDS = 8
private val WHITE_SOFT = Color.White.copy(alpha = 0.25f)

private val Green = Color(0xFF00A651)
private val Lime = Color(0xFF65A30D)
private val Orange = Color(0xFFC2410C)
private val Red = Color(0xFFB91C1C)
private val Grey = Color(0xFF5F6368)

private fun bandColor(dbm: Int?) = when {
    dbm == null -> Grey
    dbm >= -95 -> Green
    dbm >= -105 -> Orange
    else -> Red
}

private fun chipColor(dbm: Int) = when {
    dbm >= -85 -> Green
    dbm >= -95 -> Lime
    dbm >= -105 -> Orange
    else -> Red
}

/** AirTag-style finder: the whole screen shows how good the signal is right here. */
@Composable
internal fun SignalFinderScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val live by SignalSurvey.live.collectAsState()
    val spots by SignalSurvey.spots.collectAsState()
    val error by SignalSurvey.error.collectAsState()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) SignalSurvey.error.value = "Allow the Phone permission so the app can read signal strength."
    }
    var tick by remember { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf<Int?>(null) }
    var showSpots by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<Spot?>(null) }

    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.READ_PHONE_STATE) }
    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        while (true) {
            withContext(Dispatchers.IO) { SignalSurvey.sample(ctx) }
            tick++
            delay(1000)
        }
    }
    LaunchedEffect(error) {
        error?.let { Notices.show(Notice(Icons.Rounded.SignalCellularOff, "Can't read signal", it, onDismiss = { SignalSurvey.error.value = null })) }
    }
    // leaving the finder itself is handled (with the predictive back animation) by the app root
    BackHandler(enabled = showSpots) { showSpots = false }

    if (showSpots) {
        SpotsScreen(spots, onBack = { showSpots = false }, onFindMore = { showSpots = false })
        return
    }

    val r = live
    val bg by animateColorAsState(bandColor(r?.dbm), label = "band")
    val trend = remember(tick) { SignalSurvey.trend() }
    val best = spots.maxOfOrNull { it.dbm }

    fun startSave() {
        if (holding != null || r == null) return
        scope.launch {
            for (i in 1..HOLD_SECONDS) { holding = i; delay(1000) }
            holding = null
            val s = SignalSurvey.saveSpot("Spot ${spots.size + 1}", HOLD_SECONDS * 1000L)
            if (s == null) SignalSurvey.error.value = "No readings while holding still. Try again." else naming = s
        }
    }

    Box(Modifier.fillMaxSize().background(bg).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Text(
                if (holding != null) "SAVING SPOT" else "FINDING",
                color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp,
            )
            Text("Best signal", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Medium)

            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                SignalBars(r?.level ?: 0)
                Spacer(Modifier.height(24.dp))
                Text(
                    when {
                        holding != null -> "Hold still… ${HOLD_SECONDS - holding!!}"
                        r == null -> "Reading signal…"
                        trend == 1 -> "Getting stronger"
                        trend == -1 -> "Getting weaker"
                        else -> "Walk around slowly"
                    },
                    color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                )
            }

            AnimatedContent(
                r?.let { "${it.dbm} dBm" } ?: "—", label = "dbm",
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
            ) { Text(it, color = Color.White, fontSize = 60.sp, fontWeight = FontWeight.Light) }
            Text(
                r?.let { "${SignalSurvey.quality(it.dbm)} · ${it.tech}" } ?: "",
                color = Color.White.copy(alpha = 0.72f), fontSize = 30.sp, fontWeight = FontWeight.Light,
            )
            Text(
                if (best != null) "Best so far $best dBm · ${spots.size} spot${if (spots.size == 1) "" else "s"} saved"
                else "Hold still at a spot and tap the pin to save it",
                color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp),
            )

            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RoundButton(Icons.Rounded.Close, "Close finder", onClose)
                if (spots.isNotEmpty()) {
                    TextButton({ showSpots = true }) {
                        Text("${spots.size} spot${if (spots.size == 1) "" else "s"}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    holding?.let {
                        CircularProgressIndicator(
                            progress = { it / HOLD_SECONDS.toFloat() }, modifier = Modifier.fillMaxSize(),
                            color = Color.White, trackColor = Color.White.copy(alpha = 0.3f), strokeWidth = 4.dp,
                        )
                    }
                    RoundButton(Icons.Rounded.Place, "Save this spot", ::startSave, Modifier.size(if (holding != null) 52.dp else 64.dp))
                }
            }
        }
    }

    naming?.let { sp ->
        var name by remember(sp.id) { mutableStateOf(sp.name) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text("Name this spot") },
            text = { OutlinedTextField(name, { name = it.take(24) }, singleLine = true) },
            confirmButton = { TextButton({ SignalSurvey.rename(sp.id, name.trim().ifBlank { sp.name }); naming = null }) { Text("Save") } },
            dismissButton = { TextButton({ naming = null }) { Text("Keep \"${sp.name}\"") } },
        )
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier.size(64.dp)) {
    Box(
        modifier.clip(CircleShape).background(WHITE_SOFT).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(28.dp), tint = Color.White) }
}

/** Four big rounded bars, filled up to [level] (0 to 4), like the phone's own signal icon. */
@Composable
private fun SignalBars(level: Int) {
    val fills = (0 until 4).map { k ->
        animateFloatAsState(if (k < level.coerceIn(0, 4)) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "bar$k").value
    }
    Canvas(Modifier.size(width = 242.dp, height = 240.dp)) {
        val u = size.width / 242f
        val heights = floatArrayOf(70f, 120f, 170f, 220f)
        for (k in 0 until 4) {
            val h = heights[k] * u * (0.94f + 0.06f * fills[k])
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f + 0.72f * fills[k].coerceIn(0f, 1f)),
                topLeft = Offset(k * 66f * u, size.height - h),
                size = Size(44f * u, h),
                cornerRadius = CornerRadius(14f * u),
            )
        }
    }
}

// ------------------------------------------------------------------------------------------ spots

@Composable
private fun SpotsScreen(spots: List<Spot>, onBack: () -> Unit, onFindMore: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var testingId by remember { mutableStateOf<Int?>(null) }
    var failed by remember { mutableStateOf(false) }
    val ranked = spots.sortedByDescending { it.dbm }
    val best = ranked.firstOrNull()

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("Signal spots", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (spots.isNotEmpty()) TextButton({ SignalSurvey.clear(); onBack() }) { Text("Clear") }
        }

        if (best == null) {
            Text("No spots saved yet. Hold still somewhere and tap the pin.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Green).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("BEST SPOT", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                Text(best.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${best.dbm} dBm · ${best.tech}" + (best.mbps?.let { " · %.0f Mbps".format(it) } ?: ""),
                    color = Color.White, fontSize = 16.sp,
                )
                Text("Put your phone here for the fastest hotspot.", color = Color.White.copy(alpha = 0.95f), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 4.dp),
            ) {
                ranked.forEachIndexed { i, s ->
                    Reveal(minOf(i, 8)) { Column {
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(chipColor(s.dbm)),
                            contentAlignment = Alignment.Center,
                        ) { Text("${s.dbm}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                if (i == 0) Icon(Icons.Rounded.Star, "Best spot", Modifier.padding(start = 6.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                "${SignalSurvey.quality(s.dbm)} · ${s.tech}" + (s.mbps?.let { " · %.1f Mbps".format(it) } ?: ""),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            enabled = testingId == null,
                            onClick = {
                                scope.launch {
                                    testingId = s.id; failed = false
                                    val m = SignalSurvey.speedTest(ctx)
                                    if (m == null) failed = true else SignalSurvey.setSpeed(s.id, m)
                                    testingId = null
                                }
                            },
                        ) { Text(if (testingId == s.id) "Testing…" else "Speed test") }
                    }
                    } }
                }
            }
            if (failed) Text("Speed test failed. Is mobile data on?", color = MaterialTheme.colorScheme.error)
            Text(
                "A speed test downloads about 10 MB over mobile data, so stand at that spot. Signal strength is a good guide, but tower load changes speed too.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(onFindMore, Modifier.fillMaxWidth().height(56.dp)) {
            Icon(Icons.Rounded.Place, null, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Find another spot")
        }
    }
}
