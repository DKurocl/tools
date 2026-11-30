package ua.olex.tools.sensors

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicrophoneTest {
    private class FakeRecorder(val failAfter: Int = -1) : Recorder {
        val started = AtomicInteger(); val stopped = AtomicInteger(); val released = AtomicInteger(); val reads = AtomicInteger()
        override fun start() { started.incrementAndGet() }
        override fun read(buffer: ShortArray): Int {
            val n = reads.incrementAndGet()
            if (failAfter in 0 until n) return -3
            Thread.sleep(2)
            for (i in buffer.indices) buffer[i] = (i % 100).toShort()
            return buffer.size
        }
        override fun stop() { stopped.incrementAndGet() }
        override fun release() { released.incrementAndGet() }
    }

    @Test fun nothingOpensUntilTheFlowIsCollected() {
        var created = 0
        val mic = Microphone({ _, _ -> created++; FakeRecorder() })
        mic.blocks()
        assertEquals(0, created)
    }

    @Test fun blocksAreAboutAHundredMillisecondsAndTheMicrophoneClosesWhenCollectionEnds() = runBlocking {
        val recorder = FakeRecorder()
        val mic = Microphone({ _, _ -> recorder }, sampleRate = 48_000)
        val blocks = withTimeout(5_000) { mic.blocks().take(3).toList() }
        assertEquals(3, blocks.size)
        assertTrue(blocks.all { it.size == 4800 })
        assertEquals(1, recorder.started.get())
        assertEquals("stopped", 1, recorder.stopped.get())
        assertEquals("released", 1, recorder.released.get())
    }

    @Test fun cancellingTheCollectorReleasesTheMicrophone() = runBlocking {
        val recorder = FakeRecorder()
        val mic = Microphone({ _, _ -> recorder })
        val received = AtomicInteger()
        val job = launch(Dispatchers.Default) { mic.blocks().collect { received.incrementAndGet() } }
        withTimeout(5_000) { while (received.get() < 2) kotlinx.coroutines.delay(5) }
        job.cancelAndJoin()
        assertEquals(1, recorder.stopped.get())
        assertEquals("microphone left open", 1, recorder.released.get())
        val readsAtStop = recorder.reads.get()
        kotlinx.coroutines.delay(50)
        assertEquals("reading continued after the stop", readsAtStop, recorder.reads.get())
    }

    @Test fun aReadErrorEndsTheFlowWithAnIoErrorAndStillReleases() = runBlocking {
        val recorder = FakeRecorder(failAfter = 1)
        val mic = Microphone({ _, _ -> recorder })
        val error = runCatching { withTimeout(5_000) { mic.blocks().toList() } }.exceptionOrNull()
        assertTrue("expected an IOException, got $error", error is java.io.IOException)
        assertEquals(1, recorder.started.get())
        assertEquals(1, recorder.stopped.get())
        assertEquals(1, recorder.released.get())
    }
}
