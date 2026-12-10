package im.crisp.sdk.internal.webview

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import im.crisp.sdk.api.CrispConfig
import im.crisp.sdk.internal.chatbox.CrispChatboxStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.Duration

// Robolectric runs no page: the cleanup page never finishes on its own, nor sets its title
@RunWith(AndroidJUnit4::class)
class CrispLegacyOriginTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val legacyOrigin = CrispLegacyOrigin.from(context)
    private lateinit var webView: CrispWebView

    @Before fun setUp() {
        webView = CrispWebView(context).apply { setupWebView(CrispChatboxStore()) { } }
    }

    private val lastBaseUrl get() = shadowOf(webView).lastLoadDataWithBaseURL?.baseUrl

    private fun finishPage(url: String) {
        webView.webViewClient.onPageFinished(webView, url)
    }

    @Test fun `the storage is cleared before the first page`() {
        webView.load(CrispConfig("website"))
        assertEquals(CrispLegacyOrigin.CLEANUP_URL, lastBaseUrl)
        assertEquals(CrispLegacyOrigin.CLEANUP_HTML, shadowOf(webView).lastLoadDataWithBaseURL.data)
    }

    @Test fun `the page is loaded once the cleanup page finished, cleared again if it could not`() {
        webView.load(CrispConfig("website"))
        // Another page finishing meanwhile does not load it
        finishPage("about:blank")
        assertEquals(CrispLegacyOrigin.CLEANUP_URL, lastBaseUrl)

        finishPage(CrispLegacyOrigin.CLEANUP_URL)
        assertTrue(lastBaseUrl!!.endsWith("/crisp-client/index.html"))
        // Its title is not set: not cleared
        assertFalse(legacyOrigin.isStorageCleared)
    }

    @Test fun `the page is loaded after the timeout`() {
        webView.load(CrispConfig("website"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertTrue(lastBaseUrl!!.endsWith("/crisp-client/index.html"))
        assertFalse(legacyOrigin.isStorageCleared)
    }

    @Test fun `only the last page requested is loaded`() {
        webView.load(CrispConfig("website_a"))
        webView.load(CrispConfig("website_b"))
        assertEquals(CrispLegacyOrigin.CLEANUP_URL, lastBaseUrl)
        finishPage(CrispLegacyOrigin.CLEANUP_URL)
        assertTrue(shadowOf(webView).lastLoadDataWithBaseURL.data.contains("website-id='website_b'"))
    }

    @Test fun `a page cleared meanwhile is not loaded`() {
        webView.load(CrispConfig("website"))
        webView.clear()
        finishPage(CrispLegacyOrigin.CLEANUP_URL)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(CrispLegacyOrigin.CLEANUP_URL, lastBaseUrl)
    }

    @Test fun `nothing is cleared once done`() {
        legacyOrigin.onStorageCleared()
        webView.load(CrispConfig("website"))
        assertTrue(lastBaseUrl!!.endsWith("/crisp-client/index.html"))
    }
}
