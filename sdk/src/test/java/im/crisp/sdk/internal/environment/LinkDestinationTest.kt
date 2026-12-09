package im.crisp.sdk.internal.environment

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LinkDestinationTest {
    private fun destination(url: String) = LinkDestination.of(Uri.parse(url))

    @Test fun `web links open in the browser`() {
        assertEquals(LinkDestination.BROWSER, destination("https://crisp.chat"))
        assertEquals(LinkDestination.BROWSER, destination("http://example.com/path?q=1"))
        assertEquals(LinkDestination.BROWSER, destination("HTTPS://EXAMPLE.COM"))
    }

    @Test fun `mail and phone links open in the system`() {
        assertEquals(LinkDestination.SYSTEM, destination("mailto:support@example.com"))
        assertEquals(LinkDestination.SYSTEM, destination("tel:+33123456789"))
    }

    @Test fun `other schemes are ignored`() {
        assertEquals(LinkDestination.IGNORED, destination("httpx://example.com"))
        assertEquals(LinkDestination.IGNORED, destination("myapp://settings"))
        assertEquals(LinkDestination.IGNORED, destination("intent://scan/#Intent;scheme=zxing;end"))
        assertEquals(LinkDestination.IGNORED, destination("market://details?id=app"))
        assertEquals(LinkDestination.IGNORED, destination("sms:+33123456789"))
        assertEquals(LinkDestination.IGNORED, destination("file:///data/data/app/file"))
        assertEquals(LinkDestination.IGNORED, destination("content://app.provider/file"))
        assertEquals(LinkDestination.IGNORED, destination("javascript:alert(1)"))
        assertEquals(LinkDestination.IGNORED, destination("relative/path"))
    }
}
