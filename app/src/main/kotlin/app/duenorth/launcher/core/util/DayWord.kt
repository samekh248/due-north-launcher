package app.duenorth.launcher.core.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

/** "saturday": the day name, lowercase like everything else in Due North. Pure, so it's unit-tested. */
fun dayWord(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    date.dayOfWeek.getDisplayName(TextStyle.FULL, locale).lowercase(locale)

/**
 * Today's day word, kept current: it re-checks whenever the launcher comes to
 * the front, and also wakes up at midnight if it's on screen.
 */
@Composable
fun rememberDayWord(): String {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val today by produceState(initialValue = LocalDate.now(), resumed) {
        while (true) {
            value = LocalDate.now()
            // Covered by another app: no need to wake at midnight. Coming
            // back (resumed flips to true) re-runs this and re-checks the day.
            if (!resumed) break
            val untilMidnight = Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay())
            delay(untilMidnight.toMillis() + 1_000)
        }
    }
    return dayWord(today)
}
