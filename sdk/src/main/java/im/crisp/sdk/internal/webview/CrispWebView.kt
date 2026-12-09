package im.crisp.sdk.internal.webview

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.webkit.WebView
import androidx.annotation.VisibleForTesting
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewOutcomeReceiver
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import androidx.webkit.WebViewStartupException
import im.crisp.client.CrispClient
import im.crisp.client.CrispClient.MissingAssetsError
import im.crisp.sdk.api.CrispConfig
import im.crisp.sdk.internal.bridge.CrispClientBridge
import im.crisp.sdk.internal.bridge.js.WebViewBridge
import im.crisp.sdk.internal.chatbox.CrispChatboxStore
import im.crisp.sdk.internal.environment.Level
import im.crisp.sdk.internal.environment.getUserLocales
import im.crisp.sdk.internal.environment.isDebuggable
import im.crisp.sdk.internal.environment.log
import im.crisp.sdk.ui.EdgeToEdge
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal class CrispWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.webViewStyle,
) : WebView(context, attrs, defStyleAttr) {
    companion object {
        private const val LOG_TAG = "CrispWebView"

        // How long a page ready may wait to be drawn, see runWhenDrawn
        private const val VISUAL_STATE_TIMEOUT_MS = 1_000L

        // How long the chatbox page may wait for the storage of the legacy origin to be cleared, see clearLegacyStorage
        private const val LEGACY_CLEANUP_TIMEOUT_MS = 2_000L

        // region Startup

        private const val START_UP_THREAD_NAME = "CrispWebViewStartUp"

        private val isStartedUp = AtomicBoolean(false)
        private val isStartedUpWithUiThreadTasks = AtomicBoolean(false)

        // A thread per task, catching what it throws (e.g. no WebView provider), which would crash the app
        private val startUpExecutor = Executor { command ->
            thread(name = START_UP_THREAD_NAME) {
                try {
                    command.run()
                } catch (e: Exception) {
                    log(Level.WARN, LOG_TAG, "Cannot start WebView up", e)
                }
            }
        }

        /**
         * Starts the WebView provider up ahead of time, as the first WebView of the process takes long to create.
         *
         * Once per process, as WebView stays started up, or once more to run the UI thread tasks.
         */
        fun startUp(context: Context, shouldRunUiThreadTasks: Boolean) {
            val isFirst = if (shouldRunUiThreadTasks) {
                isStartedUp.set(true)
                isStartedUpWithUiThreadTasks.compareAndSet(false, true)
            } else {
                isStartedUp.compareAndSet(false, true)
            }
            if (!isFirst) return
            val config = WebViewStartUpConfig.Builder(startUpExecutor)
                .setShouldRunUiThreadStartUpTasks(shouldRunUiThreadTasks)
                .build()
            // Started synchronously on the background thread if WebView cannot start up asynchronously
            WebViewCompat.startUpWebView(
                context.applicationContext,
                config,
                object : WebViewOutcomeReceiver<WebViewStartUpResult, WebViewStartupException> {
                    override fun onResult(result: WebViewStartUpResult) {
                        val message = if (shouldRunUiThreadTasks) {
                            "WebView started up, blocking the UI thread for " +
                                    "${result.totalTimeInUiThreadMillis ?: "?"}ms"
                        } else {
                            "WebView started up, without UI thread tasks"
                        }
                        log(Level.DEBUG, LOG_TAG, message)
                    }

                    override fun onError(error: WebViewStartupException) {
                        log(Level.WARN, LOG_TAG, "Cannot start WebView up", error)
                    }
                }
            )
        }

        // endregion

        /**
         * Tests only: installs the bridge without WebView provider (Robolectric, where `WEB_MESSAGE_LISTENER`
         * is not supported), giving it to the test, which posts the messages of the page to it.
         */
        @VisibleForTesting
        internal var testBridgeListener: ((CrispWebView, WebViewBridge) -> Unit)? = null
    }

    private lateinit var crispWebViewClient: CrispWebViewClient

    /** Typed calls to the Web client, `null` when the WebView cannot receive messages from the page. */
    internal var clientBridge: CrispClientBridge? = null
        private set

    // Rejects its pending calls when the page is replaced or destroyed, see clear(), load() and destroy()
    private var webViewBridge: WebViewBridge? = null

    fun setupWebView(
        store: CrispChatboxStore,
        onRenderProcessGone: (didCrash: Boolean) -> Unit
    ) {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        setLayerType(LAYER_TYPE_HARDWARE, null)
        settings.apply {
            setWebContentsDebuggingEnabled(context.isDebuggable)
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // The page is served by the asset loader, it loads no file:// or content:// URL,
            // see WebViewAssetLoader. Files chosen for upload are still read, see onShowFileChooser.
            allowFileAccess = false
            allowContentAccess = false
        }

        // Helpdesk links target is '_self' which opens in their iframe, change to '_blank' to open a CustomTab instead.
        // Works on 99% of devices, the other 1% will open in iframe as Crisp client already does...
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                this,
                """
                document.addEventListener('click', function(event) {
                    const link = event.target.closest('a');
                    if (link && link.href && link.target == '_self') {
                        link.target = '_blank';
                    }
                }, true);
                """.trimIndent(),
                setOf("*")
            )
        }

        crispWebViewClient = CrispWebViewClient(
            context,
            store,
            onPageStarted = { view -> if (view == this) topSafeAreaInsetDp = null },
            onPageFinished = { view, url -> if (view == this) onPageFinished(url) },
            onRenderProcessGone = { view, didCrash -> if (view == this) onRenderProcessGone(didCrash) }
        )
        webViewClient = crispWebViewClient
        webChromeClient = CrispWebChromeClient(store)

        // WebView must be min v118 for Crisp widget to work properly, see CrispWebViewVersion.MIN_WEBVIEW_MAJOR
        // (checked by CrispWebViewSupport before loading, which also guarantees WEB_MESSAGE_LISTENER)
        val testBridgeListener = testBridgeListener
        if (testBridgeListener != null || WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            val bridge = WebViewBridge(this).also { webViewBridge = it }
            if (testBridgeListener != null) {
                testBridgeListener(this, bridge)
            } else {
                WebViewCompat.addWebMessageListener(
                    this,
                    WebViewBridge.JS_OBJECT_NAME,
                    setOf(CrispWebPage.ASSETS_ORIGIN)
                ) { _, message, sourceOrigin, isMainFrame, _ ->
                    // The origin is already checked by the rules above, but CrispNative is also injected in
                    // frames of the page with this origin (e.g. srcdoc), which must not reach the bridge
                    if (isMainFrame && CrispWebPage.isAssetsOrigin(sourceOrigin)) {
                        message.data?.let(bridge::onMessage)
                    } else {
                        log(Level.WARN, LOG_TAG, "Dropped a message that does not come from the chatbox page")
                    }
                }
            }
            clientBridge = CrispClientBridge(bridge.evaluator, bridge.events).also {
                it.bindTo(store, whenDrawn = ::runWhenDrawn)
            }
        }
    }

    override fun destroy() {
        cancelPendingLoad()
        webViewBridge?.rejectPendingCalls()
        super.destroy()
    }

    // region loading

    @Throws(CrispClientException::class)
    fun load(config: CrispConfig) {
        webViewBridge?.rejectPendingCalls()
        // The events of the current page are dropped from now on,
        // even if the next one cannot be loaded
        webViewBridge?.endPage()
        checkWebViewSupport()

        val assetsUrl = try {
            CrispClient.assetsURL(context).toString()
        } catch (e: MissingAssetsError) {
            throw CrispClientException.AssetsMissing(e)
        }

        val htmlContent = loadIndexHtml(config, assetsUrl, pageId = webViewBridge?.startPage().orEmpty())
        val baseUrl = "$assetsUrl/index.html"
        crispWebViewClient.baseUrl = baseUrl
        // Before the Web client restores its session, from a cookie first
        CrispWebViewCookies.moveSessionsOnce(legacyOrigin)

        val loadPage = { loadDataWithBaseURL(baseUrl, htmlContent, "text/html", "UTF-8", null) }
        when {
            // Already clearing it: loaded once it is done instead of the page requested before
            pendingLoad != null -> pendingLoad = loadPage
            legacyOrigin.isStorageCleared -> loadPage()
            else -> clearLegacyStorage(then = loadPage)
        }
    }

    // region legacy origin

    private val legacyOrigin by lazy { CrispLegacyOrigin.from(context) }

    /** The page to load once the localStorage of the legacy origin is cleared, see [clearLegacyStorage]. */
    private var pendingLoad: (() -> Unit)? = null

    // Not View.postDelayed, which waits for the view to be attached
    private val mainHandler = Handler(Looper.getMainLooper())
    private val legacyCleanupTimeout = Runnable {
        log(Level.WARN, LOG_TAG, "Cannot clear the storage of the legacy origin in time")
        runPendingLoad()
    }

    /**
     * Clears the localStorage of the [legacy origin][CrispLegacyOrigin] with its cleanup page, then runs [then],
     * once it is finished, or after [LEGACY_CLEANUP_TIMEOUT_MS] (cleared again on the next load).
     */
    private fun clearLegacyStorage(then: () -> Unit) {
        pendingLoad = then
        loadDataWithBaseURL(
            CrispLegacyOrigin.CLEANUP_URL,
            CrispLegacyOrigin.CLEANUP_HTML,
            "text/html",
            "UTF-8",
            CrispLegacyOrigin.CLEANUP_URL,
        )
        mainHandler.removeCallbacks(legacyCleanupTimeout)
        mainHandler.postDelayed(legacyCleanupTimeout, LEGACY_CLEANUP_TIMEOUT_MS)
    }

    private fun onPageFinished(url: String?) {
        // Another page finished meanwhile, e.g. the one replaced (the cleanup page reports its history URL)
        if (pendingLoad == null || url != CrispLegacyOrigin.CLEANUP_URL) return
        // Only set once its script cleared the storage: cleared again on the next load otherwise
        if (title == CrispLegacyOrigin.CLEARED_TITLE) {
            legacyOrigin.onStorageCleared()
            log(Level.DEBUG, LOG_TAG, "Cleared the storage of the legacy origin")
        } else {
            log(Level.WARN, LOG_TAG, "Cannot clear the storage of the legacy origin")
        }
        runPendingLoad()
    }

    private fun runPendingLoad() {
        val load = pendingLoad ?: return
        cancelPendingLoad()
        load()
    }

    private fun cancelPendingLoad() {
        pendingLoad = null
        mainHandler.removeCallbacks(legacyCleanupTimeout)
    }

    // endregion

    @Throws(CrispClientException.HtmlMissing::class)
    private fun loadIndexHtml(config: CrispConfig, assetsUrl: String, pageId: String): String {
        val index = try {
            context.assets.open(CrispClient.CRISP_CLIENT_PATH + "/index.html").use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).readText()
            }
        } catch (e: Exception) {
            throw CrispClientException.HtmlMissing(e)
        }

        val scriptNonce = CrispWebPage.newScriptNonce()
        // Values inserted in attributes are escaped, see CrispWebPage.escapeAttribute
        return CrispWebPage.render(
            index,
            mapOf(
                "CONTENT_SECURITY_POLICY" to CrispWebPage.contentSecurityPolicy(scriptNonce),
                "SCRIPT_NONCE" to scriptNonce,
                "WEBSITE_ID" to config.websiteId,
                "SESSION_ID" to (config.sessionId ?: ""),
                "TOKEN_ID" to (config.tokenId ?: ""),
                "USER_LOCALES" to "${getUserLocales(context)}",
                "PRESENTATION" to config.presentation.name,
                "MOBILE_SDK_ENABLED" to "true",
                "ASSETS_URL" to assetsUrl,
            ).mapValues { (_, value) -> CrispWebPage.escapeAttribute(value) } + mapOf(
                // In scripts: a UUID, and the generated JS of the Web client
                "PAGE_ID" to pageId,
                "CRISP_CLIENT_JS" to CrispClient.generatedJS(),
            )
        )
    }

    /**
     * Stops restoring the session passed in [load] (see [sessionId][CrispConfig]), once joined,
     * as the Web client initializes again with it when it resets its session in the page
     * (e.g. purged by an operator), which would restore it instead of starting a new one.
     */
    internal fun clearSessionId() {
        // No optional chaining, see index.html
        evaluateJavascript(
            "(function () { " +
                "var crisp = document.getElementById('crisp'); " + 
                "if (crisp) { crisp.removeAttribute('session-id'); } " +
            "})();",
            null
        )
    }

    /** The id of the next visual state callback, see [runWhenDrawn] */
    private var nextVisualStateRequestId = 0L

    /**
     * Runs [action] once the current page is drawn,
     * e.g. to hide the loading view once the page is ready, or never if another page starts meanwhile.
     *
     * Until the page draws its first frame, the WebView keeps showing the last frame of the previous one,
     * e.g. the previous session when reloading once reset, which would be seen while the loading view fades out.
     *
     * Not waited for more than [VISUAL_STATE_TIMEOUT_MS], as the WebView is only drawn while shown,
     * e.g. not while the host is stopped, nor detached or hidden.
     */
    internal fun runWhenDrawn(action: () -> Unit) {
        val pageId = webViewBridge?.pageId ?: return
        var hasRun = false
        val runOnce = {
            if (!hasRun && webViewBridge?.pageId == pageId) {
                hasRun = true
                action()
            }
        }
        if (!isAttachedToWindow || !isShown) {
            runOnce()
            return
        }
        postVisualStateCallback(
            nextVisualStateRequestId++,
            object : VisualStateCallback() {
                override fun onComplete(requestId: Long) = runOnce()
            }
        )
        postDelayed({
            if (!hasRun && webViewBridge?.pageId == pageId) {
                log(Level.DEBUG, LOG_TAG, "Page not drawn within ${VISUAL_STATE_TIMEOUT_MS}ms, ready anyway")
            }
            runOnce()
        }, VISUAL_STATE_TIMEOUT_MS)
    }

    fun clear() {
        cancelPendingLoad()
        webViewBridge?.rejectPendingCalls()
        webViewBridge?.endPage()
        stopLoading()
        loadUrl("about:blank")
    }

    @Throws(CrispClientException.WebViewUnsupported::class)
    private fun checkWebViewSupport() {
        when (val support = CrispWebViewSupport.check(context)) {
            is CrispWebViewSupport.Result.Supported -> Unit
            // Do not block a WebView we know nothing about, but leave a trace if the chat then misbehaves
            is CrispWebViewSupport.Result.Unknown -> log(
                Level.WARN,
                LOG_TAG,
                "Cannot read the WebView version (${support.versionName}), " +
                        "loading anyway: WebView ${CrispWebViewVersion.MIN_WEBVIEW_MAJOR} or later is required",
            )

            is CrispWebViewSupport.Result.TooOld ->
                throw CrispClientException.WebViewTooOld(support.installed, support.required)

            is CrispWebViewSupport.Result.Unavailable -> throw CrispClientException.WebViewUnavailable()
        }
    }

    // endregion

    // region overscroll

    /**
     * Called when a touch scroll pulls the page past its top, as it cannot scroll up anymore.
     *
     * Chromium reports it when the scrolled element is the page itself,
     * or an element already at its top when the gesture started. A gesture scrolling a list stays with it, even once at its top.
     */
    internal var onOverscrollTop: (() -> Unit)? = null

    /**
     * Whether this view is moved down with its sheet (dragged, or sliding out), see [getLocationInWindow].
     */
    internal var isMovingWithSheet = false

    override fun overScrollBy(
        deltaX: Int,
        deltaY: Int,
        scrollX: Int,
        scrollY: Int,
        scrollRangeX: Int,
        scrollRangeY: Int,
        maxOverScrollX: Int,
        maxOverScrollY: Int,
        isTouchEvent: Boolean
    ): Boolean {
        if (deltaY < 0 && scrollY <= 0) {
            onOverscrollTop?.invoke()
        }
        return super.overScrollBy(
            deltaX,
            deltaY,
            scrollX,
            scrollY,
            scrollRangeX,
            scrollRangeY,
            maxOverScrollX,
            maxOverScrollY,
            isTouchEvent
        )
    }

    // From Android 11, the page shrinks its viewport to the part of this view inside the window,
    // which would keep the composer at the bottom while the sheet moves down.
    // This view is reported where it was instead.
    override fun getLocationInWindow(outLocation: IntArray) {
        super.getLocationInWindow(outLocation)
        if (isMovingWithSheet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            outLocation[1] = minOf(outLocation[1], rootView.height - height)
        }
    }

    // endregion

    // region fixes

    // The top safe area last set on the current page, reset when another page starts
    private var topSafeAreaInsetDp: Int? = null

    /**
     * Sets the top safe area of the page to the system bars, if it does not include them on its own.
     *
     * Only when it changes, as called on each insets change: they can change once the page is ready,
     * e.g. when an activity hiding the status bar (camera) returns to this one.
     */
    internal fun fixSafeArea(edgeToEdge: EdgeToEdge) {
        // Before Android 11 or WebView 140, the safe area does not include the system bars, add them
        if (!CrispWebViewSupport.reportsSafeArea(context) && edgeToEdge.top) {
            val topSystemInset = ViewCompat.getRootWindowInsets(this)?.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )?.top ?: 0
            val topSystemInsetDp = (topSystemInset / resources.displayMetrics.density).toInt()
            if (topSystemInsetDp == topSafeAreaInsetDp) return
            topSafeAreaInsetDp = topSystemInsetDp

            val insetTopCss = "document.documentElement.style.setProperty(" +
                    "'--crisp-override-env-safe-area-inset-top', " +
                    "'${topSystemInsetDp}px'" +
                    ");"
            evaluateJavascript(insetTopCss, null)
        }
    }

    // endregion
}
