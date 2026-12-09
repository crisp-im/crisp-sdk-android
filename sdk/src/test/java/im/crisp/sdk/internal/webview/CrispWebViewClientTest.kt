package im.crisp.sdk.internal.webview

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import im.crisp.sdk.internal.chatbox.CrispChatboxEvent
import im.crisp.sdk.internal.chatbox.CrispChatboxStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CrispWebViewClientTest {
    private val baseUrl = "${CrispWebPage.ASSETS_ORIGIN}/assets/crisp-client/index.html"

    private fun request(url: String, hasGesture: Boolean = true, isForMainFrame: Boolean = true) =
        object : WebResourceRequest {
            override fun getUrl(): Uri = Uri.parse(url)
            override fun isForMainFrame() = isForMainFrame
            override fun isRedirect() = false
            override fun hasGesture() = hasGesture
            override fun getMethod() = "GET"
            override fun getRequestHeaders() = emptyMap<String, String>()
        }

    private fun withClient(test: (CrispWebViewClient, WebView, List<CrispChatboxEvent>) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val store = CrispChatboxStore(backgroundScope)
            val events = mutableListOf<CrispChatboxEvent>()
            backgroundScope.launch { store.events.collect { events += it } }
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val client = CrispWebViewClient(context, store, onPageStarted = {}, onRenderProcessGone = { _, _ -> })
            client.baseUrl = baseUrl
            test(client, WebView(context), events)
        }

    @Test fun `links tapped are opened outside of the app`() = withClient { client, view, events ->
        assertTrue(client.shouldOverrideUrlLoading(view, request("https://crisp.chat")))
        assertEquals(listOf(CrispChatboxEvent.OpenExternalUrl("https://crisp.chat")), events)
    }

    @Test fun `links opened without gesture are ignored`() = withClient { client, view, events ->
        assertTrue(client.shouldOverrideUrlLoading(view, request("https://example.com", hasGesture = false)))
        assertTrue(client.shouldOverrideUrlLoading(view, request("myapp://settings", hasGesture = false, isForMainFrame = false)))
        assertTrue(events.isEmpty())
    }

    @Test fun `the page itself is not overridden`() = withClient { client, view, events ->
        assertFalse(client.shouldOverrideUrlLoading(view, request(baseUrl, hasGesture = false)))
        assertTrue(events.isEmpty())
    }

    @Test fun `main frame requests are answered with no content`() = withClient { client, view, _ ->
        val response = client.shouldInterceptRequest(view, request("https://example.com"))
        assertEquals(204, response?.statusCode)
        assertEquals(204, client.shouldInterceptRequest(view, request(baseUrl))?.statusCode)
        // The page itself, loaded from its HTML as a data: URL
        assertNull(client.shouldInterceptRequest(view, request("data:text/html;charset=utf-8;base64,")))
        assertNotNull(client.shouldInterceptRequest(view, request("$baseUrl", isForMainFrame = false)))
    }
}
