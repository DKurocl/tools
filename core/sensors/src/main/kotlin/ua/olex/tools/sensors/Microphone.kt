package ua.olex.tools.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/** The few calls the microphone needs, so a test can stand in for the hardware. */
interface Recorder {
    fun start()
    /** Blocks until samples are available; returns the count, or a negative error code. */
    fun read(buffer: ShortArray): Int
    fun stop()
    fun release()
}

fun interface RecorderFactory {
    fun create(sampleRate: Int, unprocessed: Boolean): Recorder
}

/**
 * Microphone blocks as a flow. The recorder is created when collection starts and stopped and released
 * in a finally block when it ends, so leaving the sound tool or the app always closes the microphone.
 * Nothing is written anywhere: the samples exist only for the meter.
 */
class Microphone(private val factory: RecorderFactory, val sampleRate: Int = 48_000, private val unprocessedSupported: Boolean = false) {
    /** About 100 ms of mono 16-bit samples per block. */
    fun blocks(): Flow<ShortArray> = flow {
        val recorder = factory.create(sampleRate, unprocessedSupported)
        try {
            recorder.start()
            val buffer = ShortArray(sampleRate / 10)
            while (currentCoroutineContext().isActive) {
                val n = recorder.read(buffer)
                if (n < 0) throw IOException("The microphone stopped (error $n)")
                if (n > 0) emit(buffer.copyOf(n))
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        /** The real microphone: the unprocessed source when the phone offers it (no gain control or noise suppression), else the plain one. */
        fun of(context: Context): Microphone {
            val audio = context.getSystemService(AudioManager::class.java)
            val unprocessed = audio?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            return Microphone(AudioRecordFactory, 48_000, unprocessed)
        }
    }
}

private object AudioRecordFactory : RecorderFactory {
    // The app asks for RECORD_AUDIO before this is reached; the sound page does not open without it.
    @SuppressLint("MissingPermission")
    override fun create(sampleRate: Int, unprocessed: Boolean): Recorder {
        val minimum = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord.Builder()
            .setAudioSource(if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.MIC)
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
            .setBufferSizeInBytes(maxOf(minimum, sampleRate / 10 * 4))
            .build()
        check(record.state == AudioRecord.STATE_INITIALIZED) { "The microphone is busy or unavailable" }
        return object : Recorder {
            override fun start() = record.startRecording()
            override fun read(buffer: ShortArray) = record.read(buffer, 0, buffer.size)
            override fun stop() = record.stop()
            override fun release() = record.release()
        }
    }
}
