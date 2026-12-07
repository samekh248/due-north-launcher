package app.duenorth.launcher.core.util

import android.app.ActivityOptions
import android.os.Bundle
import android.view.View
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.math.roundToInt

/*
 * Opening an app "out of" the row you tapped.
 *
 * Android can animate a new app's window growing from any rectangle on
 * screen (a "clip reveal"). We remember where each row is, and hand that
 * rectangle to the system when launching, so the app visibly opens from
 * your finger instead of popping in from nowhere.
 */

/** Where a row currently is on screen. One per row; updated as it scrolls. */
class LaunchBounds {
    var rect: Rect? = null
        internal set
}

/** Keeps [bounds] pointed at this element's position in the window. */
fun Modifier.trackLaunchBounds(bounds: LaunchBounds): Modifier =
    onGloballyPositioned { bounds.rect = it.boundsInWindow() }

/** The integer rectangle in window pixels, for the APIs that want one. */
fun LaunchBounds.toAndroidRect(): android.graphics.Rect? = rect?.let {
    android.graphics.Rect(it.left.roundToInt(), it.top.roundToInt(), it.right.roundToInt(), it.bottom.roundToInt())
}

/**
 * ActivityOptions that reveal the launched app from [bounds].
 * [view] is any view in our window (Compose's root view: `LocalView.current`).
 */
fun clipRevealOptions(view: View, bounds: LaunchBounds): Bundle? {
    val r = bounds.toAndroidRect() ?: return null
    return clipRevealOptions(view, r)
}

/** The same, from a rectangle you already have (window pixels). */
fun clipRevealOptions(view: View, r: android.graphics.Rect): Bundle =
    ActivityOptions.makeClipRevealAnimation(view, r.left, r.top, r.width(), r.height()).toBundle()

/** Compose's Rect (window pixels) as Android's integer Rect. */
fun Rect.toAndroidRect(): android.graphics.Rect =
    android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
