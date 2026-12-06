package app.duenorth.launcher.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.Telephony
import java.util.Locale

/**
 * Works out which app the user has chosen for a job ("browser", "maps"…),
 * so the home row both NAMES and OPENS that same app.
 *
 * Why this is trickier than it looks
 * ----------------------------------
 * Android has two unrelated ways to ask "which app is the browser?":
 *
 *   1. CATEGORY_APP_BROWSER: a label an app may put on its launcher activity
 *      ("I am a browser"). Optional, and many browsers (Vivaldi, for one)
 *      never add it. If only Firefox carries it, asking this way returns
 *      Firefox even when you picked Vivaldi. That was the bug.
 *
 *   2. The *default* for opening a web link. This is what Settings › Apps ›
 *      Default apps › Browser actually changes (it's the browser "role").
 *      Reading other apps' roles directly needs a system-only permission,
 *      but we can ask the same question the system asks when you tap a
 *      link: "who opens http://… by default?"
 *
 * So for each job we first try a "probe" intent (way 2), and only fall back
 * to the category label (way 1) when the user hasn't picked a default.
 *
 * ```
 *   job ──► probe default? ──yes──► that app
 *              │ no
 *              ▼
 *          category default? ──yes──► that app
 *              │ no
 *              ▼
 *          null (tapping shows Android's "open with" chooser)
 * ```
 *
 * No permissions needed: every app we can match also has a launcher icon,
 * which the manifest's <queries> already lets us see.
 */
class DefaultAppResolver(private val context: Context) {

    /** The jobs a home row can stand for, with the two ways to ask about each. */
    enum class Job(
        /** "Who opens this by default?" Null when Android has no such intent for the job. */
        val probe: Intent?,
        /** The optional "I am a …" label apps may carry. Used when the probe finds no default. */
        val category: String,
    ) {
        // Exactly the intent the system itself uses to decide what counts as a browser.
        Browser(
            Intent(Intent.ACTION_VIEW, Uri.fromParts("http", "", null)).addCategory(Intent.CATEGORY_BROWSABLE),
            Intent.CATEGORY_APP_BROWSER,
        ),
        // "Show a place on a map": answered by whichever maps app you set to open links always.
        Maps(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")), Intent.CATEGORY_APP_MAPS),
        // Calendar and music have no standard "open this" intent to probe with.
        Calendar(null, Intent.CATEGORY_APP_CALENDAR),
        Music(null, Intent.CATEGORY_APP_MUSIC),
        // Texting is a real role too; its holder is handed to us by Telephony (see packageFor).
        Messaging(null, Intent.CATEGORY_APP_MESSAGING),
    }

    private val pm: PackageManager get() = context.packageManager

    /** The package of the app the user picked for [job], or null if they haven't picked one. */
    fun packageFor(job: Job): String? {
        // The default SMS app is a role Android tells any app about, no permission needed.
        if (job == Job.Messaging) Telephony.Sms.getDefaultSmsPackage(context)?.let { return it }
        return (job.probe?.let(::defaultFor) ?: defaultFor(selector(job)))?.activityInfo?.packageName
    }

    /** "vivaldi", or null if there's no default yet. */
    fun labelFor(job: Job): String? {
        val pkg = packageFor(job) ?: return null
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().lowercase(Locale.getDefault())
        } catch (_: PackageManager.NameNotFoundException) {
            null // Uninstalled between the two calls.
        }
    }

    /**
     * The intent that opens the app for [job]: its normal launcher screen, the
     * same one its icon opens. With no default picked we hand Android the
     * category selector, and it shows its own "open with" chooser.
     */
    fun launchIntentFor(job: Job): Intent =
        packageFor(job)?.let(pm::getLaunchIntentForPackage) ?: selector(job)

    /** "Open the main screen of any app labelled [Job.category]." */
    private fun selector(job: Job): Intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, job.category)

    /**
     * Who handles [intent] by default. MATCH_DEFAULT_ONLY gives us the user's
     * choice if there is one (or the only candidate if there's just one). When
     * several apps could answer and none is the default, Android answers with
     * its own chooser, which lives in the "android" package: that means "no
     * default", so we return null.
     */
    private fun defaultFor(intent: Intent): ResolveInfo? {
        val info = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return null
        return info.takeUnless { it.activityInfo.packageName == ANDROID_CHOOSER_PACKAGE }
    }

    private companion object {
        const val ANDROID_CHOOSER_PACKAGE = "android"
    }
}
