package tc.engine.play

import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-121 (`docs/plans/2026-12-18-app-121-auto-deploy-crash.md`, step 2): an error on the game thread ends the game on [Prompt.Failed] and the thread
 * ends; nothing is left uncaught (on Android an uncaught error on any thread closes the whole app). Stopping a game is not a failure.
 */
class SessionFailureTest {
    private val data = TestShared.data
    private fun session() = InteractiveSession(data, Warband("me", listOf("lieutenant", "yeoman", "yeoman")), Warband("ai", listOf("yuzbasi", "janissary")),
        Scenario.SKIRMISH, 1, 0, manualDeploy = true).noPause()

    private fun <T> catchingUncaught(body: (MutableList<Throwable>) -> T): T {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught += e }
        try { return body(uncaught) } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
    }

    @Test fun anErrorOnTheGameThreadEndsOnAFailedPrompt() = catchingUncaught { uncaught ->
        val s = session()
        val failed = CountDownLatch(1)
        // the listener runs on the game thread: one that throws stands for any error in the engine during deployment
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> throw IllegalStateException("test: broken deployment")
                is Prompt.Failed -> { failed.countDown(); throw IllegalStateException("test: a listener that throws again is ignored") }
                else -> {}
            }
        }
        s.start()
        assertTrue(failed.await(10, TimeUnit.SECONDS), "no Failed prompt, at ${s.prompt::class.simpleName}")
        val end = System.currentTimeMillis() + 3000
        while (s.running && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue(!s.running, "the game thread ended")
        val p = assertIs<Prompt.Failed>(s.prompt)
        assertEquals("IllegalStateException: test: broken deployment", p.message)
        assertTrue("SessionFailureTest" in p.details, p.details)
        assertIs<IllegalStateException>(s.failure)
        assertTrue(uncaught.isEmpty(), uncaught.toString())
    }

    @Test fun stoppingAGameIsNotAFailure() = catchingUncaught { uncaught ->
        val s = session()
        val deploy = CountDownLatch(1)
        s.listener = { p -> if (p is Prompt.Deploy) deploy.countDown() }
        s.start()
        assertTrue(deploy.await(10, TimeUnit.SECONDS))
        s.stopAndWait()
        assertIs<Prompt.Deploy>(s.prompt)
        assertNull(s.failure)
        assertTrue(uncaught.isEmpty(), uncaught.toString())
    }

    /**
     * APP-121 (0.2.511 crash log): the deployment list on screen read the engine's own list of models still to place, which Deploy rest then emptied
     * under it (IndexOutOfBoundsException in the list's layout). A Deploy prompt's [Prompt.Deploy.remaining] never changes after it is published.
     */
    @Test fun aDeployPromptsListDoesNotChangeAfterDeployRest() = catchingUncaught { uncaught ->
        val s = session()
        val first = java.util.concurrent.atomic.AtomicReference<Prompt.Deploy?>(null)
        var size = 0
        val reached = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> if (first.get() == null) { first.set(p); size = p.remaining.size; s.deployRest() }
                is Prompt.PickModel, is Prompt.PickAction, is Prompt.GameOver -> reached.countDown()
                Prompt.Starting, Prompt.Watching -> {}
                else -> s.answerSuggested(p)
            }
        }
        s.start()
        assertTrue(reached.await(20, TimeUnit.SECONDS), "no Activation, at ${s.prompt::class.simpleName}")
        s.stopAndWait()
        assertTrue(size > 0)
        assertEquals(size, first.get()!!.remaining.size, "the prompt's list was emptied by the deployment")
        assertTrue(uncaught.isEmpty(), uncaught.toString())
    }
}
