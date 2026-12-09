package im.crisp.sdk.internal.webview

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrispWebPageTest {
    @Test fun `attribute values are escaped`() {
        assertEquals(
            "&#39;&gt;&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt; &amp;amp;",
            CrispWebPage.escapeAttribute("'><script>alert(\"x\")</script> &amp;"),
        )
        assertEquals("user_42-é", CrispWebPage.escapeAttribute("user_42-é"))
    }

    @Test fun `placeholders are replaced in a single pass`() {
        val rendered = CrispWebPage.render(
            "token-id='{{TOKEN_ID}}' session-id='{{SESSION_ID}}' other='{{UNKNOWN}}' {{ x }}",
            mapOf("TOKEN_ID" to "{{SESSION_ID}}", "SESSION_ID" to "session_a"),
        )
        // The placeholder in a value stays as is, unknown ones too
        assertEquals("token-id='{{SESSION_ID}}' session-id='session_a' other='{{UNKNOWN}}' {{ x }}", rendered)
    }

    @Test fun `the policy only lets scripts with the nonce or from the assets run`() {
        val policy = CrispWebPage.contentSecurityPolicy("nonce_a")
        val directives = policy.split("; ").associate { it.substringBefore(' ') to it.substringAfter(' ') }

        assertEquals("'none'", directives["default-src"])
        assertEquals("'nonce-nonce_a' https://crisp-sdk.invalid", directives["script-src"])
        assertEquals("'none'", directives["object-src"])
        assertEquals("'none'", directives["base-uri"])
        assertEquals("'none'", directives["form-action"])
        assertFalse(policy.contains("unsafe-eval"))
    }

    @Test fun `the policy survives in an escaped attribute`() {
        val policy = CrispWebPage.contentSecurityPolicy(CrispWebPage.newScriptNonce())
        val escaped = CrispWebPage.escapeAttribute(policy)
        assertFalse(escaped.contains('\''))
        assertEquals(policy, escaped.replace("&#39;", "'"))
    }

    @Test fun `nonces are new for each page`() {
        assertTrue(CrispWebPage.newScriptNonce() != CrispWebPage.newScriptNonce())
    }

    @Test fun `only the assets origin is the page origin`() {
        assertTrue(CrispWebPage.isAssetsOrigin(Uri.parse("https://crisp-sdk.invalid")))
        assertTrue(CrispWebPage.isAssetsOrigin(Uri.parse("https://crisp-sdk.invalid/")))
        assertTrue(CrispWebPage.isAssetsOrigin(Uri.parse("HTTPS://Crisp-SDK.invalid:443")))
        assertFalse(CrispWebPage.isAssetsOrigin(Uri.parse("http://crisp-sdk.invalid")))
        assertFalse(CrispWebPage.isAssetsOrigin(Uri.parse("https://crisp-sdk.invalid:8443")))
        assertFalse(CrispWebPage.isAssetsOrigin(Uri.parse("https://crisp-sdk.invalid.evil.com")))
        // The default domain of WebViewAssetLoader, shared with the other WebViews of the app
        assertFalse(CrispWebPage.isAssetsOrigin(Uri.parse("https://appassets.androidplatform.net")))
        assertFalse(CrispWebPage.isAssetsOrigin(Uri.parse("https://game.crisp.chat")))
        assertFalse(CrispWebPage.isAssetsOrigin(null))
    }

    @Test fun `downloads are over https only`() {
        assertTrue(isDownloadUrl("https://storage.crisp.chat/users/upload/file.pdf"))
        assertTrue(isDownloadUrl("HTTPS://example.com/file.pdf"))
        assertFalse(isDownloadUrl("http://example.com/file.pdf"))
        assertFalse(isDownloadUrl("file:///data/data/app/shared_prefs/secrets.xml"))
        assertFalse(isDownloadUrl("content://app.provider/file"))
        assertFalse(isDownloadUrl("httpsx://example.com"))
    }
}
