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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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

    @Test
    fun realHome() {
        val app = inst.targetContext.applicationContext as DueNorthApplication
        val repo = app.container.settingsRepository
        runBlocking { withTimeout(15_000) { repo.settings.first { it != null } } }
        repo.update { it.copy(marqueeText = "gggyyy jumpy quippy gyp", themeMode = ThemeMode.Dark) }
        Thread.sleep(2_000)
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(3_000)
            repeat(4) { i ->
                shot("home_$i")
                Thread.sleep(1_500)
            }
        }
    }

    @Test
    fun bareVariants() {
        val style = DueNorthTypography().marquee
        val text = "gggyyy jumpy"
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    Column(Modifier.fillMaxSize().background(Color.Black)) {
                        Spacer(Modifier.height(80.dp))
                        // 1: plain Text. Red line = bottom of its box.
                        Text(text, style = style, color = Color.White, maxLines = 1, softWrap = false, modifier = Modifier.boxEdge())
                        Spacer(Modifier.height(40.dp))
                        // 2: Text on its own layer inside a custom Layout (like MarqueeLine).
                        LayeredLine { Text(text, style = style, color = Color.White, maxLines = 1, softWrap = false, modifier = Modifier.boxEdge()) }
                        Spacer(Modifier.height(40.dp))
                        // 3: the same inside AnimatedContent with its default (clipping) size transform.
                        AnimatedContent(targetState = text, label = "probe") { t ->
                            LayeredLine { Text(t, style = style, color = Color.White, maxLines = 1, softWrap = false, modifier = Modifier.boxEdge()) }
                        }
                    }
                }
            }
            Thread.sleep(3_000)
            shot("bare")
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
