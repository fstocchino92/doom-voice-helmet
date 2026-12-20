package com.latveria.doomcontrol

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

import org.json.JSONObject
import org.json.JSONArray
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

import java.util.Locale
import java.text.Normalizer

@SuppressLint("MissingPermission")
class VictorEngine(
    private val context: Context,
    private val onCommand: (String) -> Boolean,
    private val onStatus: (String) -> Unit,
    private val onHeard: (String) -> Unit
) : RecognitionListener {

    private val handler =
        Handler(Looper.getMainLooper())

    private val audioManager =
        context.getSystemService(
            Context.AUDIO_SERVICE
        ) as AudioManager

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speech: SpeechService? = null
    private var tts: TextToSpeech? = null

    private var running = false
    private var speaking = false
    private var voiceReady = false
    private var closed = false
    private var loading = false
    private var session = 0

    private val commands = mapOf(
        "accendi gli occhi" to "NORMALE",
        "spegni gli occhi" to "SPENTO",
        "modalita normale" to "NORMALE",
        "modalita riposo" to "RIPOSO",
        "modalita battaglia" to "BATTAGLIA",
        "carica energia" to "ENERGIA",
        "modalita energia" to "ENERGIA",
        "modalita mistica" to "MISTICA",
        "modalita minaccia" to "MINACCIA",
        "modalita fantasma" to "FANTASMA",
        "modalita cuore" to "CUORE",
        "modalita reattore" to "REATTORE",
        "modalita cinema" to "SPENTO",
        "attivazione" to "ATTIVAZIONE"
    )

    init {

        tts = TextToSpeech(context) { result ->

            handler.post {

                if (closed) return@post

                if (result == TextToSpeech.SUCCESS) {

                    val engine = tts

                    val voice = engine?.voices
                        ?.firstOrNull {
                            it.locale.language == "it" &&
                            !it.isNetworkConnectionRequired
                        }

                    if (voice != null) {

                        engine.voice = voice
                        engine.setPitch(0.65f)
                        engine.setSpeechRate(0.85f)

                        engine.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(
                                    AudioAttributes
                                        .USAGE_VOICE_COMMUNICATION
                                )
                                .setContentType(
                                    AudioAttributes
                                        .CONTENT_TYPE_SPEECH
                                )
                                .build()
                        )

                        voiceReady = true

                        onStatus(
                            "Voce italiana offline pronta"
                        )

                    } else {

                        onStatus(
                            "Installare una voce italiana offline"
                        )
                    }

                } else {

                    onStatus("Sintesi vocale non disponibile")
                }
            }
        }

        tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {

                override fun onStart(id: String?) {}

                override fun onDone(id: String?) {
                    handler.post {
                        resumeListening(id)
                    }
                }

                override fun onError(id: String?) {
                    handler.post {
                        resumeListening(id)
                    }
                }
            }
        )
    }

    private fun normalize(text: String): String {

        return Normalizer.normalize(
            text.lowercase(Locale.ITALIAN),
            Normalizer.Form.NFD
        )
            .replace(
                Regex("\\p{M}+"),
                ""
            )
            .trim()
    }

    fun audioDevices(): List<AudioDeviceInfo> {

        return audioManager
            .availableCommunicationDevices
            .filter {
                it.type ==
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type ==
                    AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type ==
                    AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type ==
                    AudioDeviceInfo.TYPE_USB_HEADSET
            }
    }

    fun selectAudio(device: AudioDeviceInfo): Boolean {

        stop()

        audioManager.mode =
            AudioManager.MODE_IN_COMMUNICATION

        val success = try {
            audioManager.setCommunicationDevice(device)
        } catch (error: Exception) {
            audioManager.mode = AudioManager.MODE_NORMAL
            onStatus("Selezione audio non riuscita: ${error.message}")
            return false
        }

        if (success) {

            onStatus(
                "Audio selezionato: ${device.productName}"
            )

        } else {

            audioManager.mode = AudioManager.MODE_NORMAL
            onStatus("Selezione audio non riuscita")
        }

        return success
    }

    fun start() {

        if (closed || running) return

        running = true
        session++

        if (model != null) {

            listen()
            return
        }

        if (loading) return

        loading = true

        onStatus("Caricamento modello italiano...")

        StorageService.unpack(
            context,
            "vosk-model-small-it-0.22",
            "victor-model",
            { loadedModel ->

                loading = false

                if (closed) {

                    loadedModel.close()

                } else {

                    model = loadedModel

                    if (running) listen()
                }
            },
            { error ->

                loading = false
                running = false

                onStatus(
                    "Errore modello: ${error.message}"
                )
            }
        )
    }

    private fun listen() {

        if (!running || speaking || closed)
            return

        if (speech != null)
            return

        val activeModel = model ?: return

        try {

            val grammar = JSONArray()

            commands.keys.forEach {

                grammar.put("victor $it")

                grammar.put(
                    "victor " +
                    it.replace("modalita", "modalità")
                )
            }

            grammar.put("victor")
            grammar.put("victor [unk]")
            grammar.put("[unk]")

            recognizer = Recognizer(
                activeModel,
                16000f,
                grammar.toString()
            )

            recognizer?.setWords(true)

            speech = SpeechService(
                recognizer!!,
                16000f
            )

            speech?.startListening(this)

            onStatus("VICTOR IN ASCOLTO")

        } catch (e: Exception) {

            stop()

            onStatus(
                "Errore microfono: ${e.message}"
            )
        }
    }

    private fun stopListening() {

        speech?.stop()
        speech?.shutdown()
        speech = null

        recognizer?.close()
        recognizer = null
    }

    fun speak(text: String) {

        if (closed || speaking) return

        if (!voiceReady) {

            onStatus("Victor: $text")
            return
        }

        speaking = true

        stopListening()

        onStatus("VICTOR: $text")

        val result = tts?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            session.toString()
        )

        if (result != TextToSpeech.SUCCESS) {

            resumeListening(session.toString())
        }
    }

    private fun resumeListening(id: String?) {

        if (closed || id != session.toString())
            return

        speaking = false

        if (running) {

            handler.postDelayed({

                if (running && !speaking) {

                    listen()
                }

            }, 250)
        }
    }

    override fun onResult(hypothesis: String?) {

        if (!running || speaking || closed)
            return

        try {

            val json = JSONObject(
                hypothesis ?: "{}"
            )

            val text = normalize(
                json.optString("text")
            )

            if (text.isBlank()) return

            onHeard(text)

            val parts = text.split(" ")

            if (parts.firstOrNull() != "victor")
                return

            val words = json.optJSONArray("result")
                ?: return

            if (words.length() == 0) return

            val wakeConfidence = words
                .getJSONObject(0)
                .optDouble("conf", 0.0)

            if (wakeConfidence < 0.75) return

            if (parts.size == 1) {

                speak("In attesa di ordini.")
                return
            }

            val command = text
                .removePrefix("victor")
                .trim()

            var confidence = 0.0

            for (i in 0 until words.length()) {

                confidence += words
                    .getJSONObject(i)
                    .optDouble("conf", 0.0)
            }

            confidence /= words.length()

            val mode = commands[command]

            if (
                mode == null ||
                text.contains("[unk]") ||
                confidence < 0.75
            ) {

                speak(
                    "Comando non riconosciuto. " +
                    "Ripetere l'ordine."
                )

                return
            }

            if (!onCommand(mode)) {
                speak("LED non collegati.")
            } else {
                speak(
                    if (mode == "SPENTO")
                        "Illuminazione disattivata."
                    else
                        "Modalità " +
                        mode.lowercase(Locale.ITALIAN) +
                        " attivata."
                )
            }

        } catch (e: Exception) {

            onStatus("Errore riconoscimento")
        }
    }

    override fun onPartialResult(
        hypothesis: String?
    ) {}

    override fun onFinalResult(
        hypothesis: String?
    ) {}

    override fun onError(error: Exception?) {

        if (running && !speaking) {

            stop()

            onStatus(
                "Errore audio: ${error?.message}"
            )
        }
    }

    override fun onTimeout() {

        stop()

        onStatus("Ascolto terminato")
    }

    fun stop() {

        running = false
        speaking = false
        session++

        tts?.stop()
        stopListening()

        audioManager.clearCommunicationDevice()
        audioManager.mode = AudioManager.MODE_NORMAL

        onStatus("Victor in standby")
    }

    fun close() {

        closed = true

        stop()

        handler.removeCallbacksAndMessages(null)

        model?.close()
        model = null

        tts?.shutdown()
        tts = null
    }
}
