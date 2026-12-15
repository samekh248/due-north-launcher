package app.duenorth.launcher.core.designsystem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.duenorth.launcher.data.settings.Hand
import app.duenorth.launcher.data.settings.LauncherSettings

/*
 * The theme makes the design tokens available to every composable below it,
 * through "CompositionLocals" (like React context). Read them with
 * `DueNorthTheme.colors`, `DueNorthTheme.type`, `DueNorthTheme.motion`.
 */

private val LocalColors = staticCompositionLocalOf { dueNorthColors(true, AccentColor.Orange, false) }
private val LocalTypography = staticCompositionLocalOf { DueNorthTypography() }
private val LocalMotion = staticCompositionLocalOf { MotionPolicy(fullMotion = true, ambientMotion = true) }
private val LocalTextScale = staticCompositionLocalOf { 1f }
private val LocalHand = staticCompositionLocalOf { Hand.Both }

object DueNorthTheme {
    val colors: DueNorthColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: DueNorthTypography
        @Composable @ReadOnlyComposable get() = LocalTypography.current
    val motion: MotionPolicy
        @Composable @ReadOnlyComposable get() = LocalMotion.current
    /** Multiplier for list text, from settings › accessibility › text size. */
    val textScale: Float
        @Composable @ReadOnlyComposable get() = LocalTextScale.current
    /** settings › accessibility › one-handed: where rows, the arrow and search sit. */
    val hand: Hand
        @Composable @ReadOnlyComposable get() = LocalHand.current
}

/**
 * Draws [content] in the sporty face (Kanit italic, see [sporty]) when [enabled]:
 * workout mode's home uses it. Only the text styles change; colours, motion and sizes stay.
 */
@Composable
fun SportyType(enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!enabled) return content()
    val type = LocalTypography.current
    CompositionLocalProvider(LocalTypography provides remember(type) { type.sporty() }, content = content)
}

@Composable
fun DueNorthTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    // isSystemInDarkTheme() reads the current Configuration, which Compose
    // updates when Android's dark theme flips. MainActivity declares
    // configChanges="uiMode" in the manifest, so that flip reaches us as a
    // plain recomposition instead of Android destroying and rebuilding the
    // whole Activity. That's what lets the colours below cross-fade.
    val dark = settings.themeMode.isDark(systemIsDark = isSystemInDarkTheme())
    val target = dueNorthColors(
        dark = dark,
        accent = settings.activeAccent, // the mode's own accent, or look's
        highContrast = settings.highContrast,
        glow = settings.showGlow,
        glassAlpha = settings.glass.tintAlpha,
        glassFallbackAlpha = settings.glass.fallbackAlpha,
        iconColor = settings.iconColor,
    )
    // Switching mode, accent or icon colour in settings, or the system going dark at
    // sunset, cross-fades every colour (spec: "applies live"). A cross-fade
    // is allowed under reduce motion, so this ignores that setting.
    val colors = animateColors(target)

    val systemAnimationsOff = rememberSystemAnimationsOff()
    val powerSave = rememberPowerSaveMode()
    val motion = MotionPolicy(
        fullMotion = !settings.reduceMotion && !systemAnimationsOff,
        ambientMotion = !settings.reduceMotion && !systemAnimationsOff && !powerSave && settings.glowDrift,
    )

    SystemBarIcons(dark = dark)

    // Material 3 is only here so stock widgets (text field cursor, selection
    // handles) pick up our colours. Due North draws its own components.
    val materialScheme = if (dark) {
        darkColorScheme(primary = target.accent, background = target.background, onBackground = target.text)
    } else {
        lightColorScheme(primary = target.accentText, background = target.background, onBackground = target.text)
    }
    MaterialTheme(colorScheme = materialScheme) {
        CompositionLocalProvider(
            LocalColors provides colors,
            LocalTypography provides remember(dark, settings.hand) {
                dueNorthTypography(lightTheme = !dark, alignRight = settings.hand == Hand.Right)
            },
            LocalHand provides settings.hand,
            LocalMotion provides motion,
            LocalTextScale provides settings.textSize.scale,
            LocalIndication provides PressFade, // replaces Material's ripple everywhere
            content = content,
        )
    }
}

/** Animates each colour token toward [target]. */
@Composable
private fun animateColors(target: DueNorthColors): DueNorthColors {
    @Composable
    fun animate(color: Color) = animateColorAsState(color, tween(DueNorthMotion.THEME_CHANGE_MS), label = "theme").value
    return target.copy(
        background = animate(target.background),
        text = animate(target.text),
        textSecondary = animate(target.textSecondary),
        accent = animate(target.accent),
        accentText = animate(target.accentText),
        wellFill = animate(target.wellFill),
        wellFallback = animate(target.wellFallback),
        wellHighlight = animate(target.wellHighlight),
        wellLip = animate(target.wellLip),
        glowAccent = animate(target.glowAccent),
        glowViolet = animate(target.glowViolet),
        homeIcon = animate(target.homeIcon),
        ghost = animate(target.ghost),
        marquee = animate(target.marquee),
        hairline = animate(target.hairline),
        swatchEdge = animate(target.swatchEdge),
        fieldFill = animate(target.fieldFill),
        fieldEdge = animate(target.fieldEdge),
        fieldEdgeFocused = animate(target.fieldEdgeFocused),
        bevelHighlight = animate(target.bevelHighlight),
        bevelShadow = animate(target.bevelShadow),
    )
}

/** Dark status-bar icons on the light theme, light icons on the dark theme. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(dark) {
        val style = if (dark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

/**
 * True when the user turned on "Remove animations" (Android Settings ›
 * Accessibility). Re-checked every time the launcher comes back to the front.
 */
@Composable
private fun rememberSystemAnimationsOff(): Boolean {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    return remember(resumed) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** True while battery saver is on. Updates live via a system broadcast. */
@Composable
private fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val powerManager = remember { context.getSystemService(PowerManager::class.java) }
    var powerSave by remember { mutableStateOf(powerManager.isPowerSaveMode) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                powerSave = powerManager.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED, // system broadcasts still arrive; other apps can't spoof it
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    return powerSave
}
