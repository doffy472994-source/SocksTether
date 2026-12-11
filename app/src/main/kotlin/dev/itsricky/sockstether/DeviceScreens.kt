package dev.itsricky.sockstether

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.itsricky.sockstether.root.Dns
import dev.itsricky.sockstether.root.Qos
import kotlinx.coroutines.delay

// ------------------------------------------------------------------------------------------ formatting

internal fun fmtRate(bps: Double): String = when {
    bps >= 1_000_000 -> "%.1f Mbps".format(bps / 1_000_000)
    bps >= 1_000 -> "%.0f kbps".format(bps / 1_000)
    else -> "0 Mbps"
}

internal fun fmtBytes(b: Long): String = when {
    b >= 1_000_000_000 -> "%.1f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.0f MB".format(b / 1e6)
    b >= 1_000 -> "%.0f KB".format(b / 1e3)
    else -> "$b B"
}

private fun ago(t: Long): String {
    val s = (System.currentTimeMillis() - t) / 1000
    return when { s < 10 -> "now"; s < 60 -> "${s}s"; s < 3600 -> "${s / 60}m"; else -> "${s / 3600}h" }
}

// ------------------------------------------------------------------------------------------ shared pieces

private data class Look(val icon: ImageVector, val bg: Color, val fg: Color, val label: String)

@Composable
private fun kindLook(d: Device): Look {
    val c = MaterialTheme.colorScheme
    return when {
        d.blocked -> Look(Icons.Rounded.Block, c.errorContainer, c.onErrorContainer, "Blocked")
        d.kind == Qos.Kind.GAME -> Look(Icons.Rounded.SportsEsports, c.tertiaryContainer, c.onTertiaryContainer, "Gaming")
        d.kind == Qos.Kind.BULK -> Look(Icons.Rounded.ArrowDownward, c.primaryContainer, c.onPrimaryContainer, "Downloading")
        d.downBps + d.upBps < 20_000 -> Look(Icons.Rounded.Schedule, c.surfaceVariant, c.onSurfaceVariant, "Idle")
        else -> Look(Icons.Rounded.Bolt, c.secondaryContainer, c.onSecondaryContainer, "Active")
    }
}

@Composable
private fun StatusChip(look: Look) {
    Row(
        Modifier.height(24.dp).clip(RoundedCornerShape(12.dp)).background(look.bg).padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(look.icon, null, Modifier.size(14.dp), tint = look.fg)
        Text(look.label, color = look.fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Avatar(look: Look, size: Int = 48) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3 + 4).dp)).background(look.bg), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size((size / 2).dp), tint = look.fg)
    }
}

@Composable
private fun Spark(values: List<Float>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val mx = (values.maxOrNull() ?: 0f).coerceAtLeast(0.05f)
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - 3f - (v / mx) * (size.height - 6f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun StatTile(label: String, value: String, unit: String, icon: ImageVector, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(unit, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

// ------------------------------------------------------------------------------------------ devices list

@Composable
internal fun DevicesScreen(cfg: Config, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val running by TetherState.running.collectAsState()
    val devices by Devices.list.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopBar("Devices", onBack)
        if (!running || !cfg.root) {
            EmptyState(Icons.Rounded.PhoneAndroid, "Nothing to show yet", if (!cfg.root) "Devices needs Root mode. Turn it on, then start sharing." else "Start sharing and the devices that join will show up here.")
            return@Column
        }
        if (devices.isEmpty()) {
            EmptyState(Icons.Rounded.PhoneAndroid, "No devices yet", "Join the Wi-Fi from another device and it will appear here.")
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val down = devices.sumOf { it.downBps }; val up = devices.sumOf { it.upBps }
            StatTile("Down", fmtRate(down).substringBefore(' '), fmtRate(down).substringAfter(' '), Icons.Rounded.ArrowDownward, Modifier.weight(1f))
            StatTile("Up", fmtRate(up).substringBefore(' '), fmtRate(up).substringAfter(' '), Icons.Rounded.ArrowUpward, Modifier.weight(1f))
            val used = fmtBytes(devices.sumOf { it.usedBytes })
            StatTile("Session", used.substringBefore(' '), used.substringAfter(' '), Icons.Rounded.Schedule, Modifier.weight(1f))
        }
        devices.forEachIndexed { i, d -> Reveal(i.coerceAtMost(6)) { DeviceCard(d) { onOpen(d.mac) } } }
    }
}

@Composable
private fun DeviceCard(d: Device, onClick: () -> Unit) {
    val look = kindLook(d)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(look)
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(d.ip, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip(look)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(14.dp))
                    Text(fmtRate(d.downBps), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fmtRate(d.upBps), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    fmtBytes(d.usedBytes) + " this session" + (d.limitBps?.let { " · limit ${it / 1_000_000} Mbps" } ?: ""),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spark(d.history, Modifier.size(width = 88.dp, height = 32.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------ one device

private val LIMITS = listOf<Long?>(null, 1_000_000, 2_000_000, 5_000_000, 10_000_000, 20_000_000, 50_000_000)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceScreen(mac: String, onBack: () -> Unit, onRequests: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = rememberHaptics()
    val devices by Devices.list.collectAsState()
    val d = devices.firstOrNull { it.mac == mac }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }

    if (d == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            TopBar("Device", onBack)
            EmptyState(Icons.Rounded.PhoneAndroid, "This device left", "It isn't connected to your hotspot any more.")
        }
        return
    }
    val look = kindLook(d)
    val entries = remember(d.ip, devices) { Devices.log.entries(d.ip) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopBar("Device", onBack) {
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(20.dp)) {
                    DropdownMenuItem({ Text("Copy IP address") }, { haptic(Haptic.Confirm); clipboard.setText(AnnotatedString(d.ip)); menu = false }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) })
                    DropdownMenuItem({ Text("Copy MAC address") }, { haptic(Haptic.Confirm); clipboard.setText(AnnotatedString(d.mac)); menu = false }, leadingIcon = { Icon(Icons.Rounded.Language, null) })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    DropdownMenuItem(
                        { Text("Notify when it connects") }, { haptic(if (d.notify) Haptic.Off else Haptic.On); Devices.setNotify(d.mac, !d.notify) },
                        leadingIcon = { Icon(Icons.Rounded.NotificationsActive, null) },
                        trailingIcon = { Switch(d.notify, null, Modifier.padding(start = 8.dp)) },
                    )
                    DropdownMenuItem(
                        { Text("Export requests (CSV)") },
                        {
                            menu = false
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, "${d.name} requests").putExtra(Intent.EXTRA_TEXT, Devices.requestsCsv(d.ip)), "Export requests"))
                        },
                        leadingIcon = { Icon(Icons.Rounded.IosShare, null) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    DropdownMenuItem({ Text("Clear request history") }, { Devices.log.clear(d.ip); menu = false }, leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) })
                    DropdownMenuItem(
                        { Text("Forget this device", color = MaterialTheme.colorScheme.error) }, { menu = false; confirmForget = true },
                        leadingIcon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                    )
                }
            }
        }

        // header
        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(look, 56)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    IconButton({ renaming = true }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Edit, "Rename", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text("${d.ip} · ${(System.currentTimeMillis() - d.connectedAt) / 60_000} min", fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip(look)
        }

        // live
        Reveal(0) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Download now", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(fmtRate(d.downBps).substringBefore(' '), fontSize = 40.sp, fontWeight = FontWeight.Light)
                            Text(" " + fmtRate(d.downBps).substringAfter(' '), Modifier.padding(bottom = 7.dp), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spark(d.history, Modifier.size(width = 128.dp, height = 48.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat(Icons.Rounded.ArrowUpward, "Upload", fmtRate(d.upBps), Modifier.weight(1f))
                    MiniStat(Icons.Rounded.Bolt, "Ping", d.pingMs?.let { "$it ms" } ?: "…", Modifier.weight(1f))
                    MiniStat(Icons.Rounded.Schedule, "Session", fmtBytes(d.usedBytes), Modifier.weight(1f))
                }
            }
        }

        // controls
        Reveal(1) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val opts = listOf(Priority.AUTO to "Auto", Priority.GAMING to "Gaming", Priority.DOWNLOAD to "Download")
                    opts.forEachIndexed { i, (p, label) ->
                        SegmentedButton(
                            selected = d.priority == p, onClick = { Devices.setPriority(d.mac, p) },
                            shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).clickable { limiting = true },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Speed, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Speed limit", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(d.limitBps?.let { "${it / 1_000_000} Mbps" } ?: "No limit", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // requests
        Reveal(2) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent requests", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onRequests) { Text("See all"); Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp)) }
                }
                if (entries.isEmpty()) {
                    Text("Nothing yet. Names show up here as this device looks things up.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                } else entries.take(3).forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    RequestRow(e, compact = true)
                }
            }
        }

        Button(
            { Devices.setBlocked(d.mac, !d.blocked) }, Modifier.fillMaxWidth().height(52.dp),
            colors = if (d.blocked) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
        ) {
            Icon(Icons.Rounded.Block, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (d.blocked) "Unblock device" else "Block device")
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(d.name) }
        AlertDialog(
            onDismissRequest = { renaming = false }, title = { Text("Rename device") },
            text = { OutlinedTextField(name, { name = it.take(24) }, singleLine = true) },
            confirmButton = { TextButton({ Devices.setName(d.mac, name); renaming = false }) { Text("Save") } },
            dismissButton = { TextButton({ renaming = false }) { Text("Cancel") } },
        )
    }
    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false }, title = { Text("Forget ${d.name}?") },
            text = { Text("Its name, limit, priority, block and request history are removed. It can still connect.") },
            confirmButton = { TextButton({ Devices.forget(d.mac); confirmForget = false }) { Text("Forget") } },
            dismissButton = { TextButton({ confirmForget = false }) { Text("Cancel") } },
        )
    }
    if (limiting) {
        ModalBottomSheet({ limiting = false }) {
            var idx by remember { mutableIntStateOf(LIMITS.indexOf(d.limitBps).coerceAtLeast(0)) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Speed limit", style = MaterialTheme.typography.titleLarge)
                Text("Caps ${d.name} in both directions.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(LIMITS[idx]?.let { "${it / 1_000_000} Mbps" } ?: "No limit", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Slider(idx.toFloat(), { idx = it.toInt() }, valueRange = 0f..(LIMITS.size - 1).toFloat(), steps = LIMITS.size - 2)
                Button({ Devices.setLimit(d.mac, LIMITS[idx]); limiting = false }, Modifier.fillMaxWidth().height(52.dp)) { Text("Apply") }
            }
        }
    }
}

@Composable
private fun MiniStat(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

// ------------------------------------------------------------------------------------------ requests

@Composable
private fun categoryLook(c: Dns.Category): Look {
    val s = MaterialTheme.colorScheme
    return when (c) {
        Dns.Category.GAMES -> Look(Icons.Rounded.SportsEsports, s.tertiaryContainer, s.onTertiaryContainer, "Games")
        Dns.Category.SOCIAL -> Look(Icons.Rounded.Chat, s.secondaryContainer, s.onSecondaryContainer, "Social")
        Dns.Category.VIDEO -> Look(Icons.Rounded.PlayCircle, s.primaryContainer, s.onPrimaryContainer, "Video")
        Dns.Category.ADS -> Look(Icons.Rounded.Shield, s.errorContainer, s.onErrorContainer, "Ads")
        Dns.Category.SYSTEM -> Look(Icons.Rounded.Settings, s.surfaceVariant, s.onSurfaceVariant, "System")
        Dns.Category.OTHER -> Look(Icons.Rounded.Language, s.surfaceVariant, s.onSurfaceVariant, "Other")
    }
}

@Composable
private fun RequestRow(e: dev.itsricky.sockstether.root.RequestLog.Entry, compact: Boolean = false) {
    val look = categoryLook(e.category)
    val bad = MaterialTheme.colorScheme.error
    Row(
        Modifier.fillMaxWidth().then(if (e.blocked && !compact) Modifier.background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(look.bg), contentAlignment = Alignment.Center) {
            Icon(look.icon, null, Modifier.size(20.dp), tint = look.fg)
        }
        Column(Modifier.weight(1f)) {
            Text(e.domain, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.blocked) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Rounded.Shield, null, Modifier.size(12.dp), tint = bad)
                Text("Blocked", fontSize = 12.sp, color = bad, fontWeight = FontWeight.SemiBold)
            } else Text(look.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(ago(e.lastAt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (e.count > 1) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 7.dp, vertical = 1.dp)) {
                Text("${e.count}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun RequestsScreen(mac: String, onBack: () -> Unit) {
    val devices by Devices.list.collectAsState()
    val d = devices.firstOrNull { it.mac == mac }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    var filter by remember { mutableStateOf<Dns.Category?>(null) }
    var blockedOnly by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val ip = d?.ip
    val all = remember(ip, tick) { ip?.let { Devices.log.entries(it) } ?: emptyList() }
    val hours = remember(ip, tick) { ip?.let { Devices.log.hourly(it) } ?: IntArray(24) }
    val total = all.sumOf { it.count }
    val blocked = all.filter { it.blocked }.sumOf { it.count }
    val shown = all.filter { (filter == null || it.category == filter) && (!blockedOnly || it.blocked) && (query.isBlank() || it.domain.contains(query.trim(), true)) }
    val recent = shown.filter { System.currentTimeMillis() - it.lastAt < 5 * 60_000 }
    val earlier = shown - recent.toSet()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TopBar("Requests", onBack) { IconButton({ searching = !searching; if (!searching) query = "" }) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Search domains") } }
        if (searching) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search domains") }, singleLine = true, shape = RoundedCornerShape(28.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("This session", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$total", fontSize = 36.sp, fontWeight = FontWeight.Light)
                        Text(" requests", Modifier.padding(bottom = 6.dp), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (blocked > 0) Row(
                    Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Shield, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                    Text("$blocked blocked", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            val base = MaterialTheme.colorScheme.primaryContainer; val hi = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxWidth().height(58.dp)) {
                val mx = (hours.maxOrNull() ?: 0).coerceAtLeast(1)
                val slot = size.width / 24f
                hours.forEachIndexed { i, v ->
                    val h = 2.dp.toPx() + (v / mx.toFloat()) * (size.height - 6.dp.toPx())
                    drawRoundRect(if (i == 23) hi else base, Offset(i * slot, size.height - h), Size(slot * 0.65f, h), CornerRadius(slot * 0.33f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("24h ago", "12h", "Now").forEach { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }

        // filters
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill("All", Icons.Rounded.Language, filter == null && !blockedOnly, total) { filter = null; blockedOnly = false }
            for (c in listOf(Dns.Category.GAMES, Dns.Category.SOCIAL, Dns.Category.VIDEO)) {
                val n = all.filter { it.category == c }.sumOf { it.count }
                if (n > 0) FilterPill(categoryLook(c).label, categoryLook(c).icon, filter == c, n) { filter = c; blockedOnly = false }
            }
            if (blocked > 0) FilterPill("Blocked", Icons.Rounded.Shield, blockedOnly, blocked) { blockedOnly = true; filter = null }
        }

        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            if (shown.isEmpty()) EmptyState(Icons.Rounded.Language, "No requests yet", "Names appear as this device looks things up. Only names are visible, not what is inside a page.")
            if (recent.isNotEmpty()) { GroupHeader("Just now"); recent.forEach { RequestRow(it) } }
            if (earlier.isNotEmpty()) { GroupHeader("Earlier"); earlier.forEach { RequestRow(it) } }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GroupHeader(t: String) {
    Text(t.uppercase(), Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FilterPill(label: String, icon: ImageVector, active: Boolean, count: Int, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) s.primary else Color.Transparent, label = "pillBg")
    val fg = if (active) s.onPrimary else s.onSurface
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg)
            .then(if (active) Modifier else Modifier.border(1.dp, s.outlineVariant, RoundedCornerShape(18.dp)))
            .clickable(onClick = onClick).padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = fg)
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("$count", color = fg.copy(alpha = 0.75f), fontSize = 12.sp)
    }
}
