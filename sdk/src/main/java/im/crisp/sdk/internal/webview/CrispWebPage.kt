package im.crisp.sdk.internal.webview

import android.net.Uri
import androidx.webkit.WebViewAssetLoader
import java.util.UUID

/**
 * Renders `index.html` (`assets/crisp-client`), the page of the chatbox, from its `{{KEY}}` placeholders.
 */
internal object CrispWebPage {
    /** The origin of the page, served by the asset loader, see [CrispClient.assetsLoader][im.crisp.client.CrispClient.assetsLoader]. */
    const val ASSETS_ORIGIN = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}"
    private const val CRISP_HOSTS = "https://crisp.chat https://*.crisp.chat"

    private val PLACEHOLDER = Regex("""\{\{([A-Z_]+)\}\}""")

    /** Whether [uri] has the origin of the page, see [ASSETS_ORIGIN]. */
    fun isAssetsOrigin(uri: Uri?): Boolean =
        uri != null && uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals(WebViewAssetLoader.DEFAULT_DOMAIN, ignoreCase = true) &&
                (uri.port == -1 || uri.port == 443)

    /** A new nonce, for each page load: the page runs an inline script only if its `nonce` attribute has it. */
    fun newScriptNonce(): String = UUID.randomUUID().toString()

    /**
     * The Content Security Policy of the page: scripts limited to the bundled Web client and the inline scripts
     * with [scriptNonce], requests from scripts limited to Crisp's hosts.
     *
     * Images, media and frames are allowed from any `https` host, as messages and helpdesk articles embed content
     * from hosts we don't know (e.g. a helpdesk on a custom domain, loaded in a frame).
     * Inline styles are allowed, as the Web client injects the styles of its components without nonce.
     * `form-action 'none'` also prevents a form from navigating the page away, see [CrispWebViewClient].
     *
     * Same policy as the iOS SDK, with the assets origin in place of its scheme.
     */
    fun contentSecurityPolicy(scriptNonce: String): String = listOf(
        "default-src 'none'",
        "script-src 'nonce-$scriptNonce' $ASSETS_ORIGIN",
        "style-src 'unsafe-inline' $ASSETS_ORIGIN",
        "font-src data: $ASSETS_ORIGIN $CRISP_HOSTS",
        "img-src data: blob: https: $ASSETS_ORIGIN",
        "media-src data: https: $ASSETS_ORIGIN",
        "frame-src https:",
        "connect-src data: $ASSETS_ORIGIN $CRISP_HOSTS wss://*.crisp.chat https://hugo.ai",
        "worker-src blob: $ASSETS_ORIGIN",
        "object-src 'none'",
        "base-uri 'none'",
        "form-action 'none'",
    ).joinToString("; ")

    /**
     * Replaces each `{{KEY}}` of [template] that has a value in [values], keeping the others as is.
     *
     * In a single pass, never looking into the values inserted,
     * so that a value containing a placeholder stays as is.
     */
    fun render(template: String, values: Map<String, String>): String =
        PLACEHOLDER.replace(template) { match -> values[match.groupValues[1]] ?: match.value }

    /**
     * Escapes [value] for a quoted HTML attribute, as some are supplied by the app (e.g. the token id),
     * which would end the attribute and add markup to the page otherwise.
     */
    fun escapeAttribute(value: String): String = buildString(value.length) {
        for (char in value) {
            when (char) {
                '&' -> append("&amp;")
                '\'' -> append("&#39;")
                '"' -> append("&quot;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(char)
            }
        }
    }
}
