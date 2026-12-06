package app.duenorth.launcher.core.designsystem

import androidx.compose.ui.graphics.ColorMatrix

/*
 * Acrylic's luminosity layer, as one colour matrix.
 *
 * Microsoft's Acrylic puts a grey layer in "luminosity" blend mode between
 * the blur and the tint. It keeps each colour's hue and saturation but
 * moves its brightness towards the grey's. The result: a bright glow behind
 * the glass stays orange, but it's no longer bright enough to wash out text.
 *
 *   before:  ░░▒▒▓▓██▓▓▒▒░░   (dark corners, blinding glow)
 *   after:   ▒▒▒▒▓▓▓▓▓▓▒▒▒▒   (same colours, brightness evened out)
 *
 * The maths, per pixel (L = perceived brightness, 0–255):
 *
 *   L   = 0.2126·R + 0.7152·G + 0.0722·B
 *   R'  = R + s·(target − L)     (same for G and B)
 *
 * Adding the same amount to R, G and B shifts brightness without changing
 * hue, and it's linear, so it fits in a ColorMatrix. That means it runs inside
 * the same GPU RenderEffect chain as the blur: no extra pass, no extra cost.
 */

private const val LumR = 0.2126f
private const val LumG = 0.7152f
private const val LumB = 0.0722f

/**
 * @param strength 0 = no change, 1 = every pixel at [target] brightness.
 * @param target the brightness to pull towards, 0 (black) – 1 (white).
 */
fun luminosityMatrix(strength: Float, target: Float): ColorMatrix {
    val s = strength.coerceIn(0f, 1f)
    val offset = s * target.coerceIn(0f, 1f) * 255f // ColorMatrix offsets are in 0–255 units
    // Each row: R' (or G', B') = a·R + b·G + c·B + 0·A + offset.
    fun row(own: Int) = floatArrayOf(
        (if (own == 0) 1f else 0f) - s * LumR,
        (if (own == 1) 1f else 0f) - s * LumG,
        (if (own == 2) 1f else 0f) - s * LumB,
        0f,
        offset,
    )
    return ColorMatrix(row(0) + row(1) + row(2) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
}

/**
 * Chains two colour matrices into one: the result does [this] first, then [next].
 * Written out by hand (rather than ColorMatrix's `*=`) so the order is obvious.
 *
 * A ColorMatrix is 4 rows × 5 columns: R, G, B, A weights plus an offset.
 */
fun ColorMatrix.then(next: ColorMatrix): ColorMatrix {
    val out = FloatArray(20)
    for (row in 0 until 4) {
        for (col in 0 until 5) {
            // next's row applied to this matrix's outputs (and its offset added at the end).
            var sum = if (col == 4) next[row, 4] else 0f
            for (k in 0 until 4) sum += next[row, k] * this[k, col]
            out[row * 5 + col] = sum
        }
    }
    return ColorMatrix(out)
}
