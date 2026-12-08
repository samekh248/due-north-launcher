package app.duenorth.launcher

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.duenorth.launcher.core.designsystem.DueNorthTheme
import app.duenorth.launcher.core.designsystem.components.DueNorthShell
import app.duenorth.launcher.core.designsystem.components.ShellChrome
import app.duenorth.launcher.data.settings.LauncherSettings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.duenorth.launcher.core.designsystem.DueNorthTypography
import app.duenorth.launcher.data.settings.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * TEMPORARY diagnostic (not for merge): screenshots the real home screen with
 * scrolling text, plus bare variants of the same text, so we can see exactly
 * where the tails of g / y get cut. CI pulls the PNGs off the emulator.
 */
@RunWith(AndroidJUnit4::class)
class MarqueeClipProbe {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val outDir by lazy {
        File(inst.targetContext.getExternalFilesDir(null), "probe").apply { mkdirs() }
    }

    private fun shot(name: String) {
        val bmp = inst.uiAutomation.takeScreenshot()
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Only sets the scrolling text; CI then starts home with `am start` and screenshots it. */
    @Test
    fun seedSettings() {
        val app = inst.targetContext.applicationContext as DueNorthApplication
        val repo = app.container.settingsRepository
        runBlocking { withTimeout(15_000) { repo.settings.first { it != null } } }
        repo.update { it.copy(marqueeText = "gggyyy jumpy quippy gyp", themeMode = ThemeMode.Dark) }
        Thread.sleep(3_000) // saved in the background
    }

    @Test
    fun bareVariants() {
        val style = DueNorthTypography().marquee
        val text = "gggyyy jumpy"
        var step by mutableIntStateOf(0)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val dark = LauncherSettings(themeMode = ThemeMode.Dark)
                    when (step) {
                        // 0: replica of Marquee (AnimatedContent clip=false > Layout > tall box > Text), white.
                        0 -> Box(Modifier.fillMaxSize().background(Color.Black)) { MarqueeReplica(text, style) }
                        // 1: same replica under the shell's two full-screen graphics layers.
                        1 -> Box(Modifier.fillMaxSize().background(Color.Black)) {
                            Box(Modifier.fillMaxSize().graphicsLayer { renderEffect = null }) {
                                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f; translationX = 0f }) { MarqueeReplica(text, style) }
                            }
                        }
                        // 2: the real shell, scrolling text only (no day word).
                        2 -> DueNorthTheme(dark) {
                            DueNorthShell(ShellChrome(title = null, marquee = text, arrowLabel = "x"), null, {}) {}
                        }
                        // 3: the real shell with the day word too.
                        else -> DueNorthTheme(dark) {
                            DueNorthShell(ShellChrome(title = null, marquee = text, ghostWord = "tuesday", arrowLabel = "x"), null, {}) {}
                        }
                    }
                }
            }
            for (n in 0..3) {
                // Not onActivity: it can wait for the main thread to go idle, which never
                // happens while the text scrolls.
                android.os.Handler(android.os.Looper.getMainLooper()).post { step = n }
                Thread.sleep(3_000)
                shot("variant_${n}a")
                Thread.sleep(2_000)
                shot("variant_${n}b")
            }
        }
    }
}

private fun Modifier.boxEdge() = drawBehind {
    drawLine(Color.Red, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), strokeWidth = 2f)
    drawLine(Color.Green, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2f)
}

@Composable
private fun LayeredLine(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val line = measurables.single().measure(Constraints(maxHeight = constraints.maxHeight))
        layout(constraints.maxWidth, line.height) { line.placeWithLayer(0, 0) { translationX = 40f } }
    }
}

@Composable
private fun MarqueeReplica(text: String, style: androidx.compose.ui.text.TextStyle) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { (androidx.compose.animation.fadeIn() togetherWith androidx.compose.animation.fadeOut()) using androidx.compose.animation.SizeTransform(clip = false) },
        label = "replica",
        modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
    ) { t ->
        Layout(
            content = {
                Text(t, style = style, color = Color.White, maxLines = 1, softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                    modifier = Modifier.boxEdge())
            },
            modifier = Modifier.fillMaxWidth(),
        ) { measurables, constraints ->
            val line = measurables.single().measure(Constraints(maxHeight = constraints.maxHeight))
            layout(constraints.maxWidth, line.height) { line.placeRelative(60, 0) }
        }
    }
}
