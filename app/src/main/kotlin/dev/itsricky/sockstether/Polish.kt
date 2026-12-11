package dev.itsricky.sockstether

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

// ------------------------------------------------------------------------------------------ font

/** Plus Jakarta Sans (SIL Open Font License), bundled so it looks the same on every phone. */
val AppFont = FontFamily(
    Font(R.font.plus_jakarta_sans_light, FontWeight.Light),
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

val AppTypography: Typography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = AppFont),
        displayMedium = t.displayMedium.copy(fontFamily = AppFont),
        displaySmall = t.displaySmall.copy(fontFamily = AppFont),
        headlineLarge = t.headlineLarge.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.copy(fontFamily = AppFont),
        bodyMedium = t.bodyMedium.copy(fontFamily = AppFont),
        bodySmall = t.bodySmall.copy(fontFamily = AppFont),
        labelLarge = t.labelLarge.copy(fontFamily = AppFont, fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.copy(fontFamily = AppFont, fontWeight = FontWeight.Medium),
        labelSmall = t.labelSmall.copy(fontFamily = AppFont, fontWeight = FontWeight.Medium),
    )
}

// ------------------------------------------------------------------------------------------ popups

/** A popup shown over the whole app: an icon, a title, what went wrong, and an optional fix button. */
data class Notice(
    val icon: ImageVector,
    val title: String,
    val message: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
    val onDismiss: (() -> Unit)? = null,
)

object Notices {
    val current = MutableStateFlow<Notice?>(null)
    fun show(n: Notice) { current.value = n }
    fun dismiss() {
        val n = current.value ?: return
        current.value = null
        n.onDismiss?.invoke()
    }
}

/** Put this once at the top of the app. Pops the current [Notices] notice with a bouncy icon. */
@Composable
internal fun NoticeHost() {
    val notice by Notices.current.collectAsState()
    var last by remember { mutableStateOf<Notice?>(null) }
    if (notice != null) last = notice
    val open = notice != null
    // once the exit animation has played, drop the dialog window so it can't swallow touches
    LaunchedEffect(open) { if (!open) { delay(300); if (Notices.current.value == null) last = null } }
    val n = last ?: return
    val haptic = rememberHaptics()
    LaunchedEffect(n) { haptic(Haptic.Reject) }

    // The window is full-screen and the card is centred inside it. A wrap-content dialog whose card starts out empty
    // (it animates in) could be laid out against the bottom edge, so we never let the window size depend on the card.
    Dialog(onDismissRequest = { Notices.dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(open) { shown = open }
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Notices.dismiss() }
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(160)) + scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), initialScale = 0.7f),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.9f),
        ) {
            val scheme = MaterialTheme.colorScheme
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(scheme.surfaceContainerHigh)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // icon pops in, then wobbles once so it reads as "something's wrong"
                val pop = remember { Animatable(0.3f) }
                val wobble = remember { Animatable(0f) }
                LaunchedEffect(n) {
                    pop.snapTo(0.3f)
                    pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
                }
                LaunchedEffect(n) {
                    delay(260)
                    for (a in listOf(10f, -8f, 5f, -3f, 0f)) wobble.animateTo(a, tween(70))
                }
                Box(
                    Modifier.size(84.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = wobble.value }
                        .clip(CircleShape).background(scheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(n.icon, null, Modifier.size(44.dp), tint = scheme.onErrorContainer) }

                Spacer(Modifier.height(20.dp))
                Text(n.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(n.message, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))

                val act = n.action
                if (n.actionLabel != null && act != null) {
                    Button({ Notices.dismiss(); act() }, Modifier.fillMaxWidth().height(52.dp)) { Text(n.actionLabel) }
                    TextButton({ Notices.dismiss() }, Modifier.fillMaxWidth()) { Text("Dismiss") }
                } else {
                    Button({ Notices.dismiss() }, Modifier.fillMaxWidth().height(52.dp)) { Text("Got it") }
                }
            }
        }
        }
    }
}

fun errorNotice(title: String, message: String, icon: ImageVector = Icons.Rounded.ErrorOutline, onDismiss: (() -> Unit)? = null) =
    Notice(icon, title, message, onDismiss = onDismiss)

// ------------------------------------------------------------------------------------------ motion

/** True while a screen is shown as a back-gesture destination: it is already on screen, so it must not fade in again. */
internal val LocalInstantReveal = androidx.compose.runtime.compositionLocalOf { false }

/** Fades and slides its content up a moment after it first appears. It takes its space from the start, so the layout never shifts. */
@Composable
internal fun Reveal(index: Int, content: @Composable () -> Unit) {
    val instant = LocalInstantReveal.current
    val t = remember { Animatable(if (instant) 1f else 0f) }
    LaunchedEffect(Unit) { if (!instant) { delay(60L + index * 70L); t.animateTo(1f, tween(450)) } }
    Box(Modifier.graphicsLayer { alpha = t.value; translationY = (1f - t.value) * 24.dp.toPx() }) { content() }
}

/** Springs the element in a touch while it is pressed, for rows and chips that have no press feedback of their own. */
@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource, to: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) to else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "pressScale")
    return graphicsLayer { scaleX = k; scaleY = k }
}

// ------------------------------------------------------------------------------------------ haptics

/** The few kinds of feedback the app uses. Each maps to the richest system effect the phone's Android version has. */
internal enum class Haptic { Tick, On, Off, Confirm, Reject }

/** Returns a function that buzzes the phone. Follows the system's touch-feedback setting, so it stays quiet if the user turned that off. */
@Composable
internal fun rememberHaptics(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { h: Haptic ->
            val sdk = Build.VERSION.SDK_INT
            view.performHapticFeedback(
                when (h) {
                    Haptic.Tick -> if (sdk >= 27) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.VIRTUAL_KEY
                    Haptic.On -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.VIRTUAL_KEY
                    Haptic.Off -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
                    Haptic.Confirm -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
                    Haptic.Reject -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
                },
            )
        }
    }
}
