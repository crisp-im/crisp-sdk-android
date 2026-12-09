package im.crisp.sdk.internal.environment

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

private const val LOG_TAG = "CrispIntent"

/** Where a link of the chatbox is opened, see [openExternalUrl]. */
internal enum class LinkDestination {
    /** `http` and `https`, in a Custom Tab. */
    BROWSER,

    /** `mailto` and `tel`, in the mail and phone apps. */
    SYSTEM,

    /**
     * Any other scheme, ignored: a script (also in a frame) can open a link without the user,
     * which would open deep links of the app or of other apps (or `file://`, `content://` and `intent://` URLs).
     */
    IGNORED;

    companion object {
        fun of(uri: Uri): LinkDestination = when (uri.scheme?.lowercase()) {
            "http", "https" -> BROWSER
            "mailto", "tel" -> SYSTEM
            else -> IGNORED
        }
    }
}

/**
 * Opens [url] outside of the app, see [LinkDestination] for the schemes opened.
 *
 * Never throws, e.g. when no app handles it.
 */
internal fun openExternalUrl(context: Context, url: String) {
    val uri = url.toUri()
    try {
        when (LinkDestination.of(uri)) {
            LinkDestination.BROWSER -> CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, uri)

            LinkDestination.SYSTEM -> context.startActivity(
                if (uri.scheme.equals("mailto", ignoreCase = true)) {
                    Intent(Intent.ACTION_SENDTO, uri)
                } else {
                    Intent(Intent.ACTION_DIAL, uri)
                }
            )

            LinkDestination.IGNORED -> log(Level.WARN, LOG_TAG, "Ignored a link with scheme '${uri.scheme}'")
        }
    } catch (e: RuntimeException) {
        // ActivityNotFoundException when no app handles it, or another one from startActivity
        log(Level.WARN, LOG_TAG, "Cannot open a link with scheme '${uri.scheme}'", e)
    }
}
