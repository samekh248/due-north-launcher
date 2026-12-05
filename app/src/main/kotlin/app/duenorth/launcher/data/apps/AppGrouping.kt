package app.duenorth.launcher.data.apps

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * Pure functions (no Android types) for sorting and grouping the A–Z list.
 * Keeping them pure makes them trivially unit-testable: see AppGroupingTest.
 */
object AppGrouping {

    /** Heading for labels that don't start with a Latin letter (digits, emoji, other scripts). */
    const val OTHER = "#"

    /**
     * The heading a label belongs under: "É" → "E", "über" → "U", "7zip" → "#".
     * Accents are stripped by decomposing ("é" → "e" + "◌́") and keeping the base letter.
     */
    fun initialOf(label: String): String {
        val first = label.trim().firstOrNull() ?: return OTHER
        val base = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first()
        val upper = base.uppercaseChar()
        return if (upper in 'A'..'Z') upper.toString() else OTHER
    }

    /**
     * Sorts apps the way a human expects (locale-aware, case-insensitive),
     * then groups them under their initial. "#" always comes last.
     */
    fun <T> group(
        items: List<T>,
        label: (T) -> String,
        locale: Locale = Locale.getDefault(),
    ): List<Pair<String, List<T>>> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        return items
            .sortedWith { a, b -> collator.compare(label(a), label(b)) }
            .groupBy { initialOf(label(it)) }
            .toList()
            .sortedWith(compareBy({ it.first == OTHER }, { it.first }))
    }
}
