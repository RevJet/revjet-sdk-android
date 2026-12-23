package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import com.revjet.sdk.RevJetSDK
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ClickResolverTest {
    private val events = mutableListOf<String>()

    @After
    fun tearDown() {
        RevJetSDK.setClickTimeoutMillis(10_000)
    }

    private fun TestScope.resolver(
        timeoutMillis: Long = 10_000,
        resolve: suspend (String) -> String,
    ) = ClickResolver(backgroundScope, { timeoutMillis }, resolve)

    /** Unlike `advanceUntilIdle`, this also runs what the background scope has pending. */
    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun ClickResolver.click() =
        open(
            "https://ads.revjet.com/click/1",
            onStart = { events += "start" },
            onResolved = { events += "click $it" },
            onError = { events += "error ${it::class.simpleName}" },
        )

    @Test
    fun `a click is reported as it starts, and then where it leads`() =
        runTest {
            val clicks =
                resolver {
                    delay(700)
                    "https://example.com/product"
                }

            clicks.click()
            assertEquals("the start is reported before the click is followed", listOf("start"), events)

            settle()
            assertEquals(listOf("start", "click https://example.com/product"), events)
        }

    @Test
    fun `a click made while another is followed is ignored`() =
        runTest {
            val clicks =
                resolver {
                    delay(700)
                    "https://example.com/product"
                }

            clicks.click()
            advanceTimeBy(100)
            clicks.click()
            clicks.click()
            settle()

            assertEquals(listOf("start", "click https://example.com/product"), events)
        }

    @Test
    fun `the next click is followed once the first has ended`() =
        runTest {
            val clicks = resolver { "https://example.com/product" }

            clicks.click()
            settle()
            clicks.click()
            settle()

            assertEquals(2, events.count { it == "start" })
            assertEquals(4, events.size)
        }

    @Test
    fun `a click that takes too long ends in an error`() =
        runTest {
            val clicks = resolver(timeoutMillis = 2_000) { awaitCancellation() }

            clicks.click()
            advanceTimeBy(1_999)
            assertEquals(listOf("start"), events)

            advanceTimeBy(2)
            assertEquals(listOf("start", "error ClickTimedOut"), events)
            assertFalse("the next click should be accepted", clicks.isResolving)
        }

    @Test
    fun `a click that fails ends in one error`() =
        runTest {
            val clicks = resolver { throw RevJetError.NoRedirectURL(IOException("offline")) }

            clicks.click()
            settle()

            assertEquals(listOf("start", "error NoRedirectURL"), events)
        }

    @Test
    fun `a click on a destroyed tag reports nothing`() =
        runTest {
            val scope = CoroutineScope(coroutineContext + Job())
            val clicks = ClickResolver(scope, { 10_000 }) { "https://example.com/product" }
            scope.cancel()

            clicks.click()
            settle()

            assertEquals(emptyList<String>(), events)
            assertFalse(clicks.isResolving)
        }

    @Test
    fun `a tag destroyed during a click accepts no more of them and stays unlocked`() =
        runTest {
            val scope = CoroutineScope(coroutineContext + Job())
            val clicks = ClickResolver(scope, { 10_000 }) { awaitCancellation() }

            clicks.click()
            runCurrent()
            scope.cancel()
            settle()

            assertEquals(listOf("start"), events)
            assertFalse(clicks.isResolving)
        }

    @Test
    fun `what the click handler throws is reported as an error`() =
        runTest {
            val clicks = resolver { "market://details?id=app" }

            clicks.open(
                "https://ads.revjet.com/click/1",
                onStart = { events += "start" },
                onResolved = { throw IllegalStateException("nothing can open it") },
                onError = { events += "error ${it::class.simpleName}" },
            )
            settle()

            assertEquals(listOf("start", "error IllegalStateException"), events)
        }

    @Test
    fun `a click timeout that is not positive is ignored`() {
        RevJetSDK.setClickTimeoutMillis(3_000)
        RevJetSDK.setClickTimeoutMillis(0)
        RevJetSDK.setClickTimeoutMillis(-1)

        assertEquals(3_000, RevJetSDK.clickTimeoutMillis)
        assertTrue(
            RevJetError
                .ClickTimedOut(3_000)
                .message
                .orEmpty()
                .contains("3000"),
        )
    }
}
