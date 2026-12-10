package im.crisp.sdk.internal.webview

import android.webkit.CookieManager
import im.crisp.client.CrispClient
import im.crisp.sdk.internal.environment.Level
import im.crisp.sdk.internal.environment.log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Writes the cookies of the WebView to disk.
 *
 * The Web client saves its session in a cookie, read first when it starts, and in localStorage,
 * which the WebView both writes to disk with a delay (cookies up to about 30s).
 * If the app is killed meanwhile, the next start restores the session saved before,
 * e.g. the one reset just before (logged out). localStorage has no such API.
 */
internal object CrispWebViewCookies {
    private const val LOG_TAG = "CrispWebView"

    // `crisp-client/session/<websiteId>` and `crisp-client/session/<websiteId>/<tokenId>`, URL-encoded by the
    // Web client: `sessionId:sessionToken`. Not its `crisp-client/socket/<websiteId>` cookies, which last 2 days
    // and do not contain sensitive data
    private val SESSION_COOKIE_PREFIXES = listOf("crisp-client%2Fsession%2F", "crisp-client/session/")

    // The default lifetime of the session cookies of the Web client (its `cookieExpire`), renewed once saved again
    private const val SESSION_COOKIE_MAX_AGE_SECONDS = 15_768_000L

    // Not tied to a chatbox, so that a flush started while stopping or destroying it completes
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val areSessionsMoved = AtomicBoolean(false)

    /** Writes the cookies to disk in the background, only once a WebView is set up, then calls [onFlushed]. */
    fun flush(onFlushed: () -> Unit = {}) {
        scope.launch {
            try {
                // Blocking, may perform I/O
                CookieManager.getInstance().flush()
                onFlushed()
            } catch (e: Exception) {
                log(Level.WARN, LOG_TAG, "Cannot write the cookies to disk", e)
            }
        }
    }

    /**
     * Moves the sessions saved by the Web client on [CrispLegacyOrigin.ORIGIN] to [CrispClient.DOMAIN], once per install
     * (see [CrispLegacyOrigin.areCookiesMoved]), before the first page is loaded (once a WebView is set up),
     * so that they are restored there.
     *
     * Only their cookies, read first by the Web client: its localStorage, is only cleared, see [CrispLegacyOrigin].
     * Those already on [CrispClient.DOMAIN] are kept, e.g. saved since a move whose clean up failed.
     * Recorded once they are written to disk: tried again on the next process otherwise.
     */
    fun moveSessionsOnce(legacyOrigin: CrispLegacyOrigin) {
        if (!areSessionsMoved.compareAndSet(false, true) || legacyOrigin.areCookiesMoved) return
        try {
            val cookieManager = CookieManager.getInstance()
            val legacy = cookieManager.getCookie(CrispLegacyOrigin.ORIGIN)
            val moves = legacy?.let { sessionCookieMoves(it, cookieManager.getCookie(CrispWebPage.ASSETS_ORIGIN)) }
            if (moves.isNullOrEmpty()) {
                legacyOrigin.onCookiesMoved()
                return
            }
            for ((url, cookie) in moves) {
                cookieManager.setCookie(url, cookie)
            }
            log(Level.INFO, LOG_TAG, "Moved ${moves.count { it.url == CrispWebPage.ASSETS_ORIGIN }} sessions")
            flush(onFlushed = { legacyOrigin.onCookiesMoved() })
        } catch (e: Exception) {
            log(Level.WARN, LOG_TAG, "Cannot move the sessions saved before", e)
        }
    }

    /** A cookie to set on a URL, see [CookieManager.setCookie]. */
    internal data class CookieWrite(val url: String, val cookie: String)

    /**
     * The cookies to set to move the session cookies of [legacyCookies] (a `Cookie` header, `name=value; …`,
     * see [CookieManager.getCookie]) to [CrispClient.DOMAIN], if not in [currentCookies] already, and to delete them
     * from [CrispLegacyOrigin.ORIGIN].
     *
     * Set with the attributes of the Web client, on the domain it chooses ([CrispClient.DOMAIN], the widest one
     * accepted), as a cookie with another domain or path would be another cookie of the same name.
     */
    internal fun sessionCookieMoves(legacyCookies: String, currentCookies: String?): List<CookieWrite> {
        val current = parseCookies(currentCookies.orEmpty()).map { it.first }.toSet()
        return parseCookies(legacyCookies)
            .filter { (name, _) -> SESSION_COOKIE_PREFIXES.any { name.startsWith(it) } }
            .flatMap { (name, value) ->
                listOfNotNull(
                    CookieWrite(
                        CrispWebPage.ASSETS_ORIGIN,
                        "$name=$value; domain=${CrispClient.DOMAIN}; path=/; " +
                            "max-age=$SESSION_COOKIE_MAX_AGE_SECONDS; samesite=lax",
                    ).takeIf { name !in current },
                    // On the domain and path it was set with, otherwise another cookie
                    CookieWrite(CrispLegacyOrigin.ORIGIN, "$name=; domain=${CrispLegacyOrigin.COOKIE_DOMAIN}; path=/; max-age=0"),
                    CookieWrite(CrispLegacyOrigin.ORIGIN, "$name=; path=/; max-age=0"),
                )
            }
    }

    private fun parseCookies(header: String): List<Pair<String, String>> =
        header.split(';').mapNotNull { pair ->
            val trimmed = pair.trim()
            val separator = trimmed.indexOf('=')
            if (separator <= 0) null else trimmed.substring(0, separator) to trimmed.substring(separator + 1)
        }
}
