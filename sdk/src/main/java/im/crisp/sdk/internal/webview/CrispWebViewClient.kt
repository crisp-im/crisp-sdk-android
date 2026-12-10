package im.crisp.sdk.internal.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import im.crisp.client.CrispClient.assetsLoader
import im.crisp.sdk.internal.chatbox.CrispChatboxStore
import im.crisp.sdk.internal.chatbox.CrispChatboxEvent
import im.crisp.sdk.internal.environment.Level
import im.crisp.sdk.internal.environment.log

@SuppressLint("MissingOnRenderProcessGone")
internal class CrispWebViewClient(
    context: Context,
    private val store: CrispChatboxStore,
    private val onPageStarted: (view: WebView) -> Unit,
    private val onPageFinished: (view: WebView, url: String?) -> Unit = { _, _ -> },
    private val onRenderProcessGone: (view: WebView, didCrash: Boolean) -> Unit
): WebViewClient() {
    companion object {
        private const val LOG_TAG = "CrispWebView"
    }

    internal var baseUrl: String? = null
    private val assetLoader: WebViewAssetLoader = assetsLoader(context)

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        // The chatbox page is loaded from its HTML (see CrispWebView.load), as a data: URL, never requested:
        // another main frame request is a navigation away from it, not cancelled by shouldOverrideUrlLoading
        // (e.g. a form POST, also refused by the Content Security Policy). Answered with No Content,
        // so that the WebView stays on the page. The page cannot navigate the main frame to a data: URL itself.
        if (request.isForMainFrame && !request.url.scheme.equals("data", ignoreCase = true)) {
            log(Level.WARN, LOG_TAG, "Cancelled a navigation of the chatbox page away from it, to ${request.url.scheme}://${request.url.host}")
            return WebResourceResponse(null, null, 204, "No Content", null, null)
        }
        return assetLoader.shouldInterceptRequest(request.url)
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest
    ): Boolean {
        val url = request.url.toString()
        if (url == baseUrl) return false
        // Opened outside of the app only when tapped: a script (also in a frame, e.g. embedded in a helpdesk
        // article) could open links without the user otherwise. Every link tapped reports its gesture,
        // in messages, helpdesk articles and their frames (checked on a device, crisp-client 4.15.3).
        if (request.hasGesture()) {
            store.emitEvent(CrispChatboxEvent.OpenExternalUrl(url))
        } else {
            log(Level.WARN, LOG_TAG, "Ignored a link opened without user gesture")
        }
        return true
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        if (view != null) {
            onPageStarted(view)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        if (view != null) {
            // The property: `onPageFinished(view, url)` would call this method again
            onPageFinished.invoke(view, url)
        }
    }

    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        if (view != null) {
            val didCrash = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || (detail?.didCrash() ?: true)
            onRenderProcessGone(view, didCrash)
        }
        return true
    }
}
