package im.crisp.sdk.internal.webview

import im.crisp.sdk.internal.webview.CrispWebViewCookies.CookieWrite
import org.junit.Assert.assertEquals
import org.junit.Test

class CrispWebViewCookiesTest {
    private val legacy = "https://appassets.androidplatform.net"
    private val current = "https://crisp-sdk.invalid"

    private fun moved(name: String, value: String) = CookieWrite(
        current,
        "$name=$value; domain=crisp-sdk.invalid; path=/; max-age=15768000; samesite=lax",
    )

    private fun deleted(name: String) = listOf(
        CookieWrite(legacy, "$name=; domain=.androidplatform.net; path=/; max-age=0"),
        CookieWrite(legacy, "$name=; path=/; max-age=0"),
    )

    @Test fun `the sessions are moved, with and without tokenId`() {
        val website = "crisp-client%2Fsession%2Fwebsite_a"
        val token = "crisp-client%2Fsession%2Fwebsite_a%2Ftoken_a"
        assertEquals(
            listOf(moved(website, "session_a:token==")) + deleted(website) +
                listOf(moved(token, "session_b:tok")) + deleted(token),
            CrispWebViewCookies.sessionCookieMoves(
                "crisp-client%2Fsocket%2Fwebsite_a=1; $website=session_a:token==; app=1; $token=session_b:tok",
                null,
            ),
        )
    }

    @Test fun `the sessions already moved are kept`() {
        val website = "crisp-client/session/website_a"
        assertEquals(
            deleted(website),
            CrispWebViewCookies.sessionCookieMoves("$website=session_old", "$website=session_new"),
        )
    }

    @Test fun `nothing is moved without session`() {
        assertEquals(emptyList<CookieWrite>(), CrispWebViewCookies.sessionCookieMoves("", null))
        assertEquals(
            emptyList<CookieWrite>(),
            CrispWebViewCookies.sessionCookieMoves("crisp-client%2Fsocket%2Fwebsite_a=1; app_session=1", null),
        )
    }
}
