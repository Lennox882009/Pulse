package app.pulse.data

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

enum class LiveState { Connecting, Listening, Thinking, Speaking, Error, Closed }

/**
 * Una conversazione a voce con Gemini Live: microfono → WebSocket → altoparlante.
 * Gli eventi (testi trascritti, chiamate di funzione) arrivano da [onEvent], dal thread della rete.
 */
class LiveSession(
    context: Context,
    private val apiKey: String,
    private val model: String,
    private val system: String,
    private val onState: (LiveState) -> Unit,
    private val onEvent: (LiveEvent) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build()

    @Volatile private var ws: WebSocket? = null
    @Volatile private var handle: String? = null
    @Volatile private var ready = false
    @Volatile private var closed = false
    @Volatile private var speaking = false
    @Volatile private var turnDone = true
    @Volatile var muted = false
    private var useLanguage = true
    private var reconnects = 0
    private var audioStarted = false
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private val playQueue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var micLevel = 0f
    @Volatile private var outLevel = 0f
    private var oldMode = AudioManager.MODE_NORMAL
    private var oldSpeaker = false

    fun start() {
        onState(LiveState.Connecting)
        oldMode = audioManager.mode
        @Suppress("DEPRECATION")
        oldSpeaker = audioManager.isSpeakerphoneOn
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = true
        connect()
    }

    fun stop() {
        if (closed) return
        closed = true
        runCatching { ws?.close(1000, "fine") }
        runCatching { record?.stop() }
        runCatching { record?.release() }
        runCatching { track?.pause(); track?.flush(); track?.release() }
        record = null
        track = null
        audioManager.mode = oldMode
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = oldSpeaker
        client.dispatcher.executorService.shutdown()
        onState(LiveState.Closed)
    }

    /** Fa vedere una foto al coach e lo invita a commentarla. */
    fun sendPhoto(base64: String) {
        ws?.send(LiveProtocol.imageChunk(base64))
        ws?.send(LiveProtocol.textInput("Ti ho appena mandato una foto: guardala e rispondimi in base a quello che ti sto dicendo."))
    }

    fun sendToolResponse(id: String, name: String, result: String) {
        ws?.send(LiveProtocol.toolResponse(id, name, result))
    }

    private fun connect() {
        ready = false
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + apiKey.trim()
        ws = client.newWebSocket(
            Request.Builder().url(url).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(LiveProtocol.setup(model, system, handle, if (useLanguage) "it-IT" else null))
                }

                override fun onMessage(webSocket: WebSocket, text: String) = receive(webSocket, text)

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) = receive(webSocket, bytes.utf8())

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = ended(webSocket, reason)

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                    ended(webSocket, t.message ?: "connessione persa")
            },
        )
    }

    private fun ended(socket: WebSocket, reason: String) {
        if (closed || socket !== ws) return
        when {
            !ready && useLanguage -> {
                useLanguage = false
                connect()
            }
            handle != null && reconnects < 3 -> {
                reconnects++
                connect()
            }
            else -> {
                onError(if (reason.isBlank()) "La conversazione vocale si è interrotta." else "Conversazione vocale interrotta: ${reason.take(160)}")
                onState(LiveState.Error)
                stop()
            }
        }
    }

    private fun receive(socket: WebSocket, json: String) {
        if (closed || socket !== ws) return
        for (e in LiveProtocol.parse(json) { Base64.decode(it, Base64.DEFAULT) }) {
            when (e) {
                is LiveEvent.SetupComplete -> {
                    ready = true
                    reconnects = 0
                    startAudio()
                    if (!speaking) onState(LiveState.Listening)
                }
                is LiveEvent.Audio -> {
                    turnDone = false
                    if (!speaking) {
                        speaking = true
                        onState(LiveState.Speaking)
                    }
                    playQueue.put(e.pcm)
                }
                is LiveEvent.Interrupted -> {
                    playQueue.clear()
                    runCatching { track?.pause(); track?.flush(); track?.play() }
                    speaking = false
                    turnDone = true
                    onState(LiveState.Listening)
                }
                is LiveEvent.TurnComplete -> turnDone = true
                is LiveEvent.InText -> if (!speaking) onState(LiveState.Thinking)
                is LiveEvent.GoAway -> {
                    val old = ws
                    connect()
                    runCatching { old?.close(1000, "riconnessione") }
                }
                is LiveEvent.Handle -> handle = e.handle
                else -> {}
            }
            onEvent(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudio() {
        if (audioStarted) return
        audioStarted = true
        val minIn = AudioRecord.getMinBufferSize(LiveProtocol.IN_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, LiveProtocol.IN_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, 6400),
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            onError("Non riesco ad usare il microfono.")
            onState(LiveState.Error)
            stop()
            return
        }
        runCatching { AcousticEchoCanceler.create(rec.audioSessionId)?.enabled = true }
        runCatching { NoiseSuppressor.create(rec.audioSessionId)?.enabled = true }
        record = rec
        val minOut = AudioTrack.getMinBufferSize(LiveProtocol.OUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val tr = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(LiveProtocol.OUT_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setBufferSizeInBytes(maxOf(minOut, 24000))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = tr
        tr.play()
        rec.startRecording()

        Thread({
            val shorts = ShortArray(1600)
            while (!closed) {
                val n = rec.read(shorts, 0, shorts.size)
                if (n <= 0) continue
                micLevel = level(shorts, n)
                if (ready && !muted) {
                    val bytes = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until n) bytes.putShort(shorts[i])
                    ws?.send(LiveProtocol.audioChunk(Base64.encodeToString(bytes.array(), Base64.NO_WRAP)))
                }
                onLevel(if (speaking) outLevel else if (muted) 0f else micLevel)
            }
        }, "pulse-live-mic").start()

        Thread({
            while (!closed) {
                val chunk = playQueue.poll(100, TimeUnit.MILLISECONDS)
                if (chunk == null) {
                    outLevel *= 0.6f
                    if (speaking && turnDone) {
                        speaking = false
                        onState(LiveState.Listening)
                    }
                    continue
                }
                val s = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val arr = ShortArray(s.remaining())
                s.get(arr)
                outLevel = level(arr, arr.size)
                runCatching { tr.write(chunk, 0, chunk.size) }
            }
        }, "pulse-live-out").start()
    }

    private fun level(a: ShortArray, n: Int): Float {
        var sum = 0.0
        for (i in 0 until n) sum += a[i].toDouble() * a[i]
        val rms = sqrt(sum / n) / 32768.0
        return (rms * 7.0).coerceIn(0.0, 1.0).toFloat()
    }
}
