package im.crisp.sdk.internal.webview

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import im.crisp.client.CrispClient
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrispAssetsLoaderTest {
    private val loader = CrispClient.assetsLoader(ApplicationProvider.getApplicationContext())

    private fun request(path: String) = loader.shouldInterceptRequest(Uri.parse("${CrispWebPage.ASSETS_ORIGIN}$path"))

    @Test fun `the crisp-client folder is served`() {
        assertNotNull(request("/assets/crisp-client/index.html"))
    }

    @Test fun `other assets are not served`() {
        assertNull(request("/assets/crisp-client"))
        assertNull(request("/assets/index.android.bundle"))
        assertNull(request("/assets/crisp-client/../crisp-client/index.html"))
        assertNull(request("/assets/crisp-client/%2E%2E/crisp-client/index.html"))
        assertNull(request("/assets/crisp-client/..%2Fcrisp-client%2Findex.html"))
        assertNull(request("/assets/crisp-client/./index.html"))
        assertNull(request("/crisp-client/index.html"))
    }
}
