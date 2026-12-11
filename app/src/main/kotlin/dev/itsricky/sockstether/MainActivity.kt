package dev.itsricky.sockstether

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.RoundedCornerShape as BackCorner
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Devices.init(this)
        // clean up after the first version of optimization mode if it was cut short
        if (!TetherState.running.value && Optimizer.hasLeftover(this)) Thread { Optimizer.restoreLeftover(this) }.start()
        setContent {
            val dark = isSystemInDarkTheme()
            val ctx = LocalContext.current
            val scheme = when {
                Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = scheme, typography = AppTypography) {
                CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = AppFont)) {
                    Surface(Modifier.fillMaxSize()) {
                        AppRoot()
                        NoticeHost()
                    }
                }
            }
        }
    }
}

private fun startTether(ctx: Context) =
    ContextCompat.startForegroundService(ctx, Intent(ctx, TetherService::class.java).setAction(TetherService.ACTION_START))

private fun stopTether(ctx: Context) =
    ctx.startService(Intent(ctx, TetherService::class.java).setAction(TetherService.ACTION_STOP))

private enum class Screen(val depth: Int) { Home(0), Settings(1), Devices(1), Device(2), Requests(3), Signal(1) }

private fun parentOf(s: Screen) = when (s) { Screen.Requests -> Screen.Device; Screen.Device -> Screen.Devices; else -> Screen.Home }

@Composable
private fun AppRoot() {
    val ctx = LocalContext.current
    val store = remember { ConfigStore(ctx) }
    var cfg by remember { mutableStateOf(store.load()) }
    fun update(c: Config) { cfg = c; store.save(c) }
    var screen by remember { mutableStateOf(Screen.Home) }
    var selectedMac by remember { mutableStateOf("") }
    // Predictive back: while the user drags the back gesture the screen shrinks, slides away from the swiped edge and rounds off.
    // Only the screen being dragged is transformed. Letting go commits: it carries on out while the destination slides in at
    // its normal size and position; cancelling springs it back.
    val back = remember { Animatable(0f) }
    var backFrom by remember { mutableStateOf<Screen?>(null) }
    var backCommit by remember { mutableStateOf(false) }
    var backEdge by remember { mutableStateOf(BackEventCompat.EDGE_LEFT) }
    PredictiveBackHandler(enabled = screen != Screen.Home) { events ->
        try {
            val from = screen
            events.collect { backFrom = from; back.snapTo(it.progress); backEdge = it.swipeEdge }
            backCommit = true
            screen = parentOf(from)
            delay(420) // let the leaving screen finish its exit before its transform is dropped
            back.snapTo(0f); backFrom = null; backCommit = false
        } catch (e: CancellationException) {
            back.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
            backFrom = null; backCommit = false
            throw e
        }
    }
    val content: @Composable (Screen) -> Unit = { cur ->
        when (cur) {
            Screen.Signal -> SignalFinderScreen { screen = Screen.Home } // full-bleed: handles its own insets
            else -> Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (cur) {
                    Screen.Home -> HomeScreen(cfg, { update(it) }, { screen = Screen.Settings }, { screen = Screen.Signal }, { screen = Screen.Devices })
                    Screen.Settings -> SettingsScreen(cfg, { update(it) }) { screen = Screen.Home }
                    Screen.Devices -> DevicesScreen(cfg, { screen = Screen.Home }) { selectedMac = it; screen = Screen.Device }
                    Screen.Device -> DeviceScreen(selectedMac, { screen = Screen.Devices }) { screen = Screen.Requests }
                    Screen.Requests -> RequestsScreen(selectedMac) { screen = Screen.Device }
                    Screen.Signal -> {}
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    // while the back gesture is being dragged, the screen you would land on waits behind it, as in system apps
    val behind = backFrom
    if (behind != null && screen == behind) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalInstantReveal provides true) { content(parentOf(behind)) }
        }
    }
    AnimatedContent(
        screen,
        Modifier.fillMaxSize(),
        label = "screen",
        transitionSpec = {
            val spec = tween<androidx.compose.ui.unit.IntOffset>(380)
            when {
                backCommit -> ContentTransform(EnterTransition.None, slideOutHorizontally(spec) { it / 3 } + fadeOut(tween(220)), targetContentZIndex = -1f)
                targetState == Screen.Signal -> (fadeIn(tween(300)) + scaleIn(tween(380), initialScale = 0.92f)) togetherWith fadeOut(tween(200))
                initialState == Screen.Signal -> fadeIn(tween(300)) togetherWith (fadeOut(tween(250)) + scaleOut(tween(300), targetScale = 1.06f))
                targetState.depth < initialState.depth -> (slideInHorizontally(spec) { -it / 4 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(spec) { it / 3 } + fadeOut(tween(200)))
                else -> (slideInHorizontally(spec) { it / 3 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(spec) { -it / 4 } + fadeOut(tween(200)))
            }
        },
    ) { current ->
    Box(Modifier.fillMaxSize().graphicsLayer {
        val p = if (current == backFrom) back.value else 0f
        val s = 1f - 0.1f * p
        scaleX = s; scaleY = s
        translationX = (if (backEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f) * 28.dp.toPx() * p
        shape = BackCorner((32 * p).dp)
        clip = p > 0f
        alpha = 1f - 0.15f * p
    }.then(if (current == backFrom) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)) {
        CompositionLocalProvider(LocalInstantReveal provides backCommit) { content(current) }
    }
    }
    }
}

// ------------------------------------------------------------------------------------------ shared pieces

/** Kept internal: the signal finder card uses it too. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** A square on/off tile: the three modes sit side by side so they take one short row. */
@Composable
private fun ModeTile(icon: ImageVector, label: String, checked: Boolean, enabled: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (checked) scheme.primaryContainer else scheme.surfaceVariant, tween(300), label = "tileBg")
    val fg by animateColorAsState(if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant, tween(300), label = "tileFg")
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "tilePress")
    Column(
        modifier.height(96.dp).graphicsLayer { scaleX = press; scaleY = press }.alpha(if (enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(24.dp)).background(bg)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, interactionSource = source, indication = LocalIndication.current, onValueChange = { haptic(if (it) Haptic.On else Haptic.Off); onChange(it) }),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        IconBadge(icon, checked)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

@Composable
private fun IconBadge(icon: ImageVector, active: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) scheme.primary else scheme.primaryContainer, tween(300), label = "badge")
    val fg by animateColorAsState(if (active) scheme.onPrimary else scheme.onPrimaryContainer, tween(300), label = "badgeIcon")
    val pop by animateFloatAsState(if (active) 1.1f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "badgePop")
    Box(
        Modifier.size(40.dp).graphicsLayer { scaleX = pop; scaleY = pop }.clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = fg) }
}

@Composable
private fun SurfaceCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Column(content = content) }
}

/** The big power circle: springs when pressed, fills with colour when on, and pulses a soft ring while sharing. */
@Composable
private fun PowerButton(running: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    val fill by animateColorAsState(if (running) scheme.primary else scheme.primaryContainer, tween(350), label = "fill")
    val iconColor by animateColorAsState(if (running) scheme.onPrimary else scheme.onPrimaryContainer, tween(350), label = "icon")
    val ring by animateFloatAsState(if (running) 1f else 0f, tween(450), label = "ring")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 1.14f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulseScale",
    )
    Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(176.dp).graphicsLayer {
                val k = if (running) pulse else 1f
                scaleX = k * (0.82f + 0.18f * ring); scaleY = scaleX; alpha = ring
            }.clip(CircleShape).background(scheme.primaryContainer),
        )
        Box(
            Modifier.size(144.dp).graphicsLayer { scaleX = press; scaleY = press }.clip(CircleShape).background(fill)
                .clickable(source, LocalIndication.current, onClickLabel = if (running) "Stop sharing" else "Start sharing", role = Role.Button, onClick = { haptic(if (running) Haptic.Tick else Haptic.Confirm); onClick() }),
            contentAlignment = Alignment.Center,
        ) {
            val spin by animateFloatAsState(if (running) 360f else 0f, tween(600), label = "spin")
            Icon(
                Icons.Rounded.PowerSettingsNew, if (running) "Stop sharing" else "Start sharing",
                Modifier.size(56.dp).graphicsLayer { rotationZ = spin }, tint = iconColor,
            )
        }
    }
}

@Composable
internal fun TopBar(title: String, onBack: (() -> Unit)?, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

// ------------------------------------------------------------------------------------------ home

@Composable
private fun HomeScreen(cfg: Config, update: (Config) -> Unit, onOpenSettings: () -> Unit, onOpenSignal: () -> Unit, onOpenDevices: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = rememberHaptics()
    val running by TetherState.running.collectAsState()
    val hotspot by TetherState.hotspot.collectAsState()
    val rootState by TetherState.root.collectAsState()
    val clients by TetherState.clients.collectAsState()

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        startTether(ctx) // the hotspot reports its own error if its permission was refused
    }

    fun onToggle() {
        if (running) { stopTether(ctx); return }
        val problem = when {
            cfg.proxy && cfg.port !in 1024..65535 -> "Proxy port must be between 1024 and 65535 (see Settings)."
            !ConfigStore.validHotspotName(cfg.hotspotName) -> "Network name: 1–22 letters, digits, - or _ (see Settings)."
            !ConfigStore.validHotspotPass(cfg.hotspotPass) -> "Wi-Fi password must be 8–63 characters (see Settings)."
            else -> null
        }
        if (problem != null) {
            Notices.show(Notice(Icons.Rounded.Tune, "Check your settings", problem, "Open settings", onOpenSettings))
            return
        }
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else add(Manifest.permission.ACCESS_FINE_LOCATION)
        }.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isEmpty()) startTether(ctx) else permissions.launch(wanted.toTypedArray())
    }

    val h = hotspot
    // pop up a notice whenever the hotspot or root mode reports a new failure
    val hotspotFailure = (h as? HotspotStatus.Failed)?.reason
    LaunchedEffect(hotspotFailure) {
        hotspotFailure?.let { Notices.show(Notice(Icons.Rounded.WifiOff, "Hotspot couldn't start", it)) }
    }
    val rootFailure = (rootState as? RootStatus.Failed)?.reason
    LaunchedEffect(rootFailure) {
        rootFailure?.let { Notices.show(Notice(Icons.Rounded.GppMaybe, "Root mode problem", it)) }
    }
    val optState by TetherState.optimize.collectAsState()
    val optFailure = (optState as? OptStatus.Failed)?.reason
    LaunchedEffect(optFailure) {
        optFailure?.let { Notices.show(Notice(Icons.Rounded.Block, "Device monitor problem", it)) }
    }
    val on = running && h is HotspotStatus.On
    val title = when {
        !running -> "Ready"
        h is HotspotStatus.Starting -> "Starting…"
        h is HotspotStatus.Failed -> "Hotspot problem"
        else -> "Sharing"
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopBar("SocksTether", null) {
            IconButton(onOpenSettings) { Icon(Icons.Rounded.Settings, "Settings") }
        }

        // hero
        Column(
            Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            PowerButton(running, onClick = ::onToggle)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AnimatedContent(
                    title, label = "title",
                    transitionSpec = { (fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.9f)) togetherWith fadeOut(tween(150)) },
                ) { Text(it, style = MaterialTheme.typography.headlineMedium) }
                // Two fixed-height, single-line slots, so the screen never grows or shrinks when the text changes.
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val slot = when {
                    h is HotspotStatus.Failed && running -> 0
                    on -> 1
                    !running -> 2
                    else -> 3
                }
                AnimatedContent(
                    slot, Modifier.height(40.dp), contentAlignment = Alignment.Center, label = "status",
                    transitionSpec = {
                        (fadeIn(tween(240, delayMillis = 80)) + slideInVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) { it / 2 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(180)) { -it / 3 })
                    },
                ) { which ->
                    when (which) {
                        0 -> Text("Tap the button to stop and try again", style = MaterialTheme.typography.bodyLarge, color = muted, maxLines = 1)
                        1 -> {
                            val chipSource = remember { MutableInteractionSource() }
                            Row(
                                Modifier.height(40.dp).pressScale(chipSource).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                                    .clickable(chipSource, LocalIndication.current, onClickLabel = "Open devices", role = Role.Button, onClick = onOpenDevices).padding(start = 16.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Group, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                // the count rolls like an odometer when a device joins or leaves
                                AnimatedContent(
                                    clients, label = "clients",
                                    transitionSpec = { (slideInVertically(tween(260)) { it } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(260)) { -it } + fadeOut(tween(150))) },
                                ) { n ->
                                    Text(
                                        if (n == 1) "1 device" else "$n devices",
                                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1,
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        2 -> Text("Tap to start sharing", style = MaterialTheme.typography.bodyLarge, color = muted, maxLines = 1)
                        else -> {}
                    }
                }
                val optLine = (optState as? OptStatus.On)?.message?.takeIf { it.isNotBlank() }
                val rootLine = if (running && optLine != null) optLine else if (running && cfg.root) when (val r = rootState) {
                    is RootStatus.Failed -> "Root mode failed. Turn it off to go on without it."
                    is RootStatus.Waiting -> r.reason
                    RootStatus.Starting -> "Setting up root mode…"
                    is RootStatus.On -> "Root mode on. Just join the Wi-Fi."
                    RootStatus.Off -> ""
                } else ""
                Box(Modifier.height(20.dp).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                    Text(rootLine, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }

        // Wi-Fi network
        val ssid = if (h is HotspotStatus.On) h.ssid else "DIRECT-ST-${cfg.hotspotName}"
        val pass = if (h is HotspotStatus.On) h.password else cfg.hotspotPass
        Reveal(1) { SurfaceCard {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp).height(96.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedContent(
                    on, Modifier.size(96.dp), contentAlignment = Alignment.Center, label = "qr",
                    transitionSpec = { (fadeIn(tween(300)) + scaleIn(spring(Spring.DampingRatioMediumBouncy), initialScale = 0.6f)) togetherWith (fadeOut(tween(150)) + scaleOut(targetScale = 0.8f)) },
                ) { showQr ->
                    if (showQr) {
                        val qr = remember(ssid, pass) { Qr.wifi(ssid, pass).asImageBitmap() }
                        Image(qr, "Wi-Fi QR code", Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)))
                    } else {
                        FilledTonalIconButton(onOpenSettings) { Icon(Icons.Rounded.Edit, "Edit network") }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Wifi, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Wi-Fi network", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(ssid, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            pass, fontFamily = FontFamily.Monospace, fontSize = 14.sp, maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                        )
                        IconButton({ haptic(Haptic.Confirm); clipboard.setText(AnnotatedString(pass)) }, Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.ContentCopy, "Copy password", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } }

        // options
        Reveal(2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeTile(Icons.Rounded.Bolt, "Root", cfg.root, !running, Modifier.weight(1f)) { update(cfg.copy(root = it)) }
                ModeTile(Icons.Rounded.SwapVert, "Mobile data", cfg.cellular, !running, Modifier.weight(1f)) { update(cfg.copy(cellular = it)) }
                ModeTile(Icons.Rounded.Speed, "Performance", cfg.optimize, !running, Modifier.weight(1f)) { update(cfg.copy(optimize = it)) }
            }
        }

        Reveal(3) {
            FilledTonalButton(onOpenSignal, Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Rounded.MyLocation, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Find the best signal spot")
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ settings

private enum class SettingsSheet { Network, Proxy, Log }

@Composable
private fun SettingsLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
    )
}

/** The classic list row: round icon badge, title, description and a switch. */
@Composable
private fun ToggleRow(icon: ImageVector, title: String, sub: String, checked: Boolean, enabled: Boolean, dim: Boolean = false, onChange: (Boolean) -> Unit) {
    val haptic = rememberHaptics()
    val a by animateFloatAsState(if (!enabled) 0.6f else if (dim) 0.7f else 1f, tween(250), label = "rowAlpha")
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { haptic(if (it) Haptic.On else Haptic.Off); onChange(it) })
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(a),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconBadge(icon, checked)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A row that opens a sheet: icon, title, one-line status, and an optional trailing control. */
@Composable
private fun SheetRow(icon: ImageVector, title: String, sub: String, shape: Shape, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().height(68.dp).pressScale(source, 0.98f).clip(shape).background(scheme.surfaceContainer).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconBadge(icon)
        Column(
            Modifier.weight(1f).fillMaxHeight().clickable(source, LocalIndication.current, onClickLabel = "Open $title", onClick = { haptic(Haptic.Tick); onClick() }),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            AnimatedContent(
                sub, label = "rowSub",
                transitionSpec = { (slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120))) },
            ) { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        trailing()
    }
}

@Composable
private fun SettingsField(
    value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean, isError: Boolean = false,
    prefix: String? = null, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None, trailingIcon: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    TextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        prefix = prefix?.let { { Text(it) } }, singleLine = true, enabled = enabled, isError = isError,
        keyboardOptions = keyboardOptions, visualTransformation = visualTransformation, trailingIcon = trailingIcon,
        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHighest,
            disabledContainerColor = scheme.surfaceContainerHighest, errorContainerColor = scheme.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun InfoChip(icon: ImageVector, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(cfg: Config, update: (Config) -> Unit, onBack: () -> Unit) {
    val running by TetherState.running.collectAsState()
    val log by TetherState.logLines.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val haptic = rememberHaptics()
    var showPass by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar("Settings", onBack)

        AnimatedVisibility(
            running,
            enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) + fadeIn(tween(250)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(150)),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.tertiaryContainer).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(22.dp), tint = scheme.onTertiaryContainer)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Sharing is on, so these are locked. ") }
                        append("Stop sharing to change them.")
                    },
                    style = MaterialTheme.typography.bodySmall, color = scheme.onTertiaryContainer,
                )
            }
        }

        // network: name on top, password bar below, edit opens the sheet
        Reveal(0) { Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(scheme.primaryContainer).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Wifi, null, Modifier.size(24.dp), tint = scheme.onPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text("Wi-Fi network", style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer)
                    Text(
                        "DIRECT-ST-${cfg.hotspotName}", style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledIconButton({ haptic(Haptic.Tick); sheet = SettingsSheet.Network }, enabled = !running) { Icon(Icons.Rounded.Edit, "Edit network") }
            }
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(scheme.surface.copy(alpha = 0.55f)).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Password", style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer)
                Spacer(Modifier.width(12.dp))
                AnimatedContent(
                    showPass, Modifier.weight(1f), label = "pass",
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                ) { visible ->
                    Text(
                        if (visible) cfg.hotspotPass else "•".repeat(cfg.hotspotPass.length.coerceIn(1, 12)),
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton({ showPass = !showPass }) {
                    Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showPass) "Hide password" else "Show password", Modifier.size(20.dp))
                }
                IconButton({ haptic(Haptic.Confirm); clipboard.setText(AnnotatedString(cfg.hotspotPass)) }) { Icon(Icons.Rounded.ContentCopy, "Copy password", Modifier.size(20.dp)) }
            }
        } }

        Reveal(1) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsLabel("Sharing")
        SurfaceCard {
            Spacer(Modifier.height(4.dp))
            ToggleRow(Icons.Rounded.Bolt, "Root mode", "Normal internet, no proxy. Needs root.", cfg.root, !running) { update(cfg.copy(root = it)) }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.surfaceVariant)
            ToggleRow(Icons.Rounded.SwapVert, "Mobile data only", "Never use Wi-Fi as the source", cfg.cellular, !running) { update(cfg.copy(cellular = it)) }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.surfaceVariant)
            ToggleRow(Icons.Rounded.Speed, "Performance mode", "Ping first while someone games, full speed for downloads. Needs Root mode.", cfg.optimize, !running, dim = !cfg.root) { update(cfg.copy(optimize = it)) }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.surfaceVariant)
            ToggleRow(Icons.Rounded.Shield, "Block ads and trackers", "Known ad domains get no answer, for every device. Needs Root mode.", cfg.adblock, !running, dim = !cfg.root) { update(cfg.copy(adblock = it)) }
            Spacer(Modifier.height(4.dp))
        }
        } }

        Reveal(2) { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SheetRow(
                Icons.Rounded.Dns, "SOCKS5 proxy", if (cfg.proxy) "On · port ${cfg.port}" else "Off",
                RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp), { sheet = SettingsSheet.Proxy },
            ) {
                Box(Modifier.width(1.dp).height(32.dp).background(scheme.outlineVariant))
                Switch(cfg.proxy, { haptic(if (it) Haptic.On else Haptic.Off); update(cfg.copy(proxy = it)) }, Modifier.padding(horizontal = 8.dp), enabled = !running)
            }
            SheetRow(
                Icons.Rounded.Terminal, "Activity log", if (log.isEmpty()) "No activity yet" else log.last(),
                RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp), { sheet = SettingsSheet.Log },
            ) { Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(end = 10.dp), tint = scheme.onSurfaceVariant) }
        } }

        AnimatedVisibility(!running, enter = expandVertically() + fadeIn(tween(250)), exit = shrinkVertically() + fadeOut(tween(150))) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text("Changes apply the next time you start sharing", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }

    val which = sheet
    if (which != null) {
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp).animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (which) {
                    SettingsSheet.Network -> {
                        Text("Wi-Fi network", style = MaterialTheme.typography.titleLarge)
                        SettingsField(
                            cfg.hotspotName, { update(cfg.copy(hotspotName = it.trim().take(22))) }, "Network name", !running,
                            isError = !ConfigStore.validHotspotName(cfg.hotspotName), prefix = "DIRECT-ST-",
                        )
                        SettingsField(
                            cfg.hotspotPass, { update(cfg.copy(hotspotPass = it.trim().take(63))) }, "Password", !running,
                            isError = !ConfigStore.validHotspotPass(cfg.hotspotPass),
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton({ haptic(Haptic.Tick); update(cfg.copy(hotspotPass = ConfigStore.randomPassword())) }, enabled = !running) {
                                        Icon(Icons.Rounded.Refresh, "New random password")
                                    }
                                    IconButton({ showPass = !showPass }) {
                                        Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showPass) "Hide password" else "Show password")
                                    }
                                }
                            },
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Info, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                            Text("Password needs at least 8 characters", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    SettingsSheet.Proxy -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("SOCKS5 proxy", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            Switch(cfg.proxy, { haptic(if (it) Haptic.On else Haptic.Off); update(cfg.copy(proxy = it)) }, enabled = !running)
                        }
                        Text("For the Windows app or per-app setups", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        AnimatedVisibility(cfg.proxy, enter = expandVertically() + fadeIn(tween(250)), exit = shrinkVertically() + fadeOut(tween(150))) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            SettingsField(
                                if (cfg.port == 0) "" else cfg.port.toString(),
                                { update(cfg.copy(port = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)) }, "Port", !running,
                                isError = cfg.port !in 1024..65535, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Login is automatic:", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                InfoChip(Icons.Rounded.Person, Config.HOTSPOT_USER)
                                InfoChip(Icons.Rounded.Key, "Wi-Fi password")
                            }
                        } }
                    }
                    SettingsSheet.Log -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Activity log", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            if (log.isNotEmpty()) {
                                IconButton({ haptic(Haptic.Confirm); clipboard.setText(AnnotatedString(log.joinToString("\n"))) }) { Icon(Icons.Rounded.ContentCopy, "Copy log") }
                            }
                        }
                        // fixed height, so the panel is the same size whether or not there is anything to show
                        Box(
                            Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(scheme.inverseSurface).padding(14.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(
                                if (log.isEmpty()) "Nothing yet. Start sharing to see what happens here." else log.takeLast(14).joinToString("\n"),
                                fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 14, overflow = TextOverflow.Ellipsis,
                                color = scheme.inverseOnSurface,
                            )
                        }
                    }
                }
                Button({ haptic(Haptic.Tick); sheet = null }, Modifier.fillMaxWidth().height(52.dp)) { Text("Done") }
            }
        }
    }
}
