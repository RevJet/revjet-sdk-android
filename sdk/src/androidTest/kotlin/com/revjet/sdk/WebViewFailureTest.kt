package com.revjet.sdk

import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.revjet.sdk.internal.TagEvents
import com.revjet.sdk.internal.WebBasedTag
import com.revjet.sdk.internal.WebBasedTagUiView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A WebView that fails is the application's to hear about, never to crash from. */
@RunWith(AndroidJUnit4::class)
class WebViewFailureTest {
    @Volatile
    private var error: Throwable? = null

    private val reported = CountDownLatch(1)

    private val events =
        object : TagEvents {
            override fun onError(error: Throwable) {
                this@WebViewFailureTest.error = error
                reported.countDown()
            }
        }

    @Test
    fun a_web_view_that_cannot_be_created_is_reported_rather_than_thrown() {
        // What the WebView provider throws while Google Play updates it
        val model = model { throw IllegalStateException("Failed to load WebView provider") }

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val view = WebBasedTagUiView(InstrumentationRegistry.getInstrumentation().targetContext, model)
            view.onHostAttached()
            view.onHostDetached()

            model.load()
        }

        assertTrue("the application should be told", reported.await(20, TimeUnit.SECONDS))
        assertTrue("it should say why: $error", error is RevJetError.WebViewUnavailable)
        assertFalse("and the tag should not be left loading", model.isLoading.value)

        model.destroy()
    }

    @Test
    fun a_renderer_that_crashes_does_not_take_the_app_down() {
        // The renderer runs in its own process, and reports its death, from Android 8
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)

        val model = model()
        val scenario = ActivityScenario.launch(TestHostActivity::class.java)
        lateinit var tagView: WebBasedTagUiView
        lateinit var crashed: WebView

        scenario.onActivity { activity ->
            tagView = WebBasedTagUiView(activity, model)
            activity.container.addView(
                tagView,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
            tagView.onHostAttached()

            crashed = model.webView
            crashed.loadUrl("chrome://crash")
        }

        assertTrue("the application should be told", reported.await(30, TimeUnit.SECONDS))
        assertTrue("it should say why: $error", error is RevJetError.WebViewRenderProcessGone)

        scenario.onActivity {
            assertEquals("the dead web view is no longer shown", null, crashed.parent)
            assertFalse(model.isLoading.value)

            // Reloading shows the ad in a new web view
            model.load()
            val replacement = model.webView
            assertNotSame(crashed, replacement)
            assertNotNull("the new web view is shown", replacement.parent)
            assertEquals(tagView, replacement.parent)

            tagView.onHostDetached()
            model.destroy()
        }

        scenario.close()
    }

    private fun model(hasRequiredWebViewFeatures: () -> Boolean = { true }) =
        WebBasedTag(
            context = InstrumentationRegistry.getInstrumentation().targetContext,
            events = events,
            tag = "tag390451",
            key = "7c2",
            plcId = "266512461",
            isScrollEnabled = false,
            updateDynamicHeight = false,
            debugMode = DebugMode.EMULATE,
            options = emptyList(),
            customParameters = emptyMap(),
            reloadsOnReachable = false,
            hasRequiredWebViewFeatures = hasRequiredWebViewFeatures,
        )
}
