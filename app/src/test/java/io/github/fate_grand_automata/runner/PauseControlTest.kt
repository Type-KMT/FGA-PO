package io.github.fate_grand_automata.runner

import io.github.lib_automata.ExitManager
import io.github.lib_automata.ScriptAbortException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PauseControlTest {
    @Test
    fun secondPauseReturnsBeforeResumeAndAdvancesEpochOnlyOnce() {
        val exit = ExitManager()
        val main = Executors.newSingleThreadExecutor()
        val entered = CountDownLatch(1)
        exit.pause()
        try {
            // Model the second caller arriving after the first acquired the pause gate.
            val second = main.submit {
                entered.countDown()
                exit.pause()
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            second.get(2, TimeUnit.SECONDS)
            assertEquals(1L, exit.pauseEpoch)
            assertFalse(exit.mayTapNow)
            main.submit { exit.resume() }.get(2, TimeUnit.SECONDS)
            assertTrue(exit.mayTapNow)
            exit.pause()
            assertEquals(2L, exit.pauseEpoch)
        } finally {
            main.shutdownNow()
            exit.exit()
        }
    }

    @Test
    fun duplicateResumeDoesNotUnlockAnotherGateOrChangeEpoch() {
        val exit = ExitManager()
        exit.pause()
        exit.resume()
        exit.resume()
        assertEquals(1L, exit.pauseEpoch)
        assertTrue(exit.mayTapNow)
    }

    @Test
    fun stopWhilePausedAbortsWorkerCheckpointWithoutResume() {
        val exit = ExitManager()
        val worker = Executors.newSingleThreadExecutor()
        val entering = CountDownLatch(1)
        exit.pause()
        try {
            val stopped = worker.submit<Boolean> {
                entering.countDown()
                try {
                    exit.checkExitRequested()
                    false
                } catch (_: ScriptAbortException) {
                    true
                }
            }
            assertTrue(entering.await(5, TimeUnit.SECONDS))
            exit.exit()
            assertTrue(stopped.get(2, TimeUnit.SECONDS))
            assertFalse(exit.mayTapNow)
        } finally {
            worker.shutdownNow()
            exit.exit()
        }
    }

    @Test
    fun pausedWorkerResumesAndCanWaitAgainOnNextPause() {
        val exit = ExitManager()
        val worker = Executors.newSingleThreadExecutor()
        try {
            repeat(2) {
                exit.pause()
                val entering = CountDownLatch(1)
                val checkpoint = worker.submit {
                    entering.countDown()
                    exit.checkExitRequested()
                }
                assertTrue(entering.await(5, TimeUnit.SECONDS))
                assertFailsWith<TimeoutException> { checkpoint.get(200, TimeUnit.MILLISECONDS) }
                exit.resume()
                checkpoint.get(5, TimeUnit.SECONDS)
                assertTrue(exit.mayTapNow)
                assertEquals(it + 1L, exit.pauseEpoch)
            }
        } finally {
            exit.exit()
            worker.shutdownNow()
        }
    }
}
