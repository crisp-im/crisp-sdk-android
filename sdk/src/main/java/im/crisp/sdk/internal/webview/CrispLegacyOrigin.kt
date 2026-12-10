package im.crisp.sdk.internal.webview

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * The origin the page was served on before [CrispClient.DOMAIN][im.crisp.client.CrispClient.DOMAIN]: [WebViewAssetLoader.DEFAULT_DOMAIN][androidx.webkit.WebViewAssetLoader.DEFAULT_DOMAIN],
 * shared with the other WebViews of the app, where the Web client saved its sessions (`sessionId:sessionToken`).
 *
 * Its session cookies are moved once per install by [CrispWebViewCookies.moveSessionsOnce]: never again after, as a page
 * of the app there could set one, which the chatbox would then join (e.g. once reset).
 * Its localStorage, which keeps a copy of them, is cleared once per install by a page loaded on it ([CLEANUP_HTML]),
 * as it cannot be read nor cleared natively but for the whole origin ([WebStorage.deleteOrigin][android.webkit.WebStorage.deleteOrigin]),
 * which would clear the data of the app there too.
 */
internal class CrispLegacyOrigin(private val preferences: SharedPreferences) {
    /** Whether its localStorage was cleared, see [CLEANUP_HTML]. */
    val isStorageCleared: Boolean
        get() = preferences.getBoolean(KEY_STORAGE_CLEARED, false)

    fun onStorageCleared() {
        preferences.edit { putBoolean(KEY_STORAGE_CLEARED, true) }
    }

    /** Whether its session cookies were moved, see [CrispWebViewCookies.moveSessionsOnce]. */
    val areCookiesMoved: Boolean
        get() = preferences.getBoolean(KEY_COOKIES_MOVED, false)

    fun onCookiesMoved() {
        preferences.edit { putBoolean(KEY_COOKIES_MOVED, true) }
    }

    companion object {
        const val ORIGIN = "https://appassets.androidplatform.net"

        /** The domain of the session cookies of the Web client there, the widest one accepted. */
        const val COOKIE_DOMAIN = ".androidplatform.net"

        /** The URL of the [cleanup page][CLEANUP_HTML], on [ORIGIN]. */
        const val CLEANUP_URL = "$ORIGIN/"

        /** The title of the [cleanup page][CLEANUP_HTML] once it cleared the localStorage. */
        const val CLEARED_TITLE = "crisp-sdk-storage-cleared"

        /**
         * Removes the entries of the Web client (`crisp-client/…`, with their expiration `…:e`) from the localStorage
         * of [ORIGIN], keeping those of the app, logging how many, then sets the [CLEARED_TITLE], read once the page
         * is finished.
         */
        val CLEANUP_HTML = """
            <!DOCTYPE html>
            <html><head><script>
              try {
                let removed = 0
                for (let i = localStorage.length - 1; i >= 0; i--) {
                  const key = localStorage.key(i)
                  if (key !== null && key.startsWith('crisp-client/')) {
                    localStorage.removeItem(key)
                    removed++
                  }
                }
                console.info('Removed ' + removed + ' entries of the Web client')
                document.title = '$CLEARED_TITLE'
              } catch (e) {
                console.warn('Cannot clear the entries of the Web client: ' + e)
              }
            </script></head></html>
        """.trimIndent()

        private const val NAME = "im.crisp.sdk.webview"
        private const val KEY_STORAGE_CLEARED = "legacy_origin.storage_cleared"
        private const val KEY_COOKIES_MOVED = "legacy_origin.cookies_moved"

        fun from(context: Context) =
            CrispLegacyOrigin(context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE))
    }
}
