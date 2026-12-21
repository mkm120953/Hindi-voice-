
package com.bolvani.tts

import android.content.ContentValues
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isExporting = false

    private lateinit var textInput: EditText
    private lateinit var statusText: TextView
    private lateinit var speedSeekBar: SeekBar
    private lateinit var pitchSeekBar: SeekBar
    private lateinit var speedValue: TextView
    private lateinit var pitchValue: TextView

    private lateinit var speakButton: Button
    private lateinit var exportButton: Button
    private lateinit var stopButton: Button

    private lateinit var hindiRadio: RadioButton
    private lateinit var englishRadio: RadioButton
    private lateinit var femaleRadio: RadioButton
    private lateinit var maleRadio: RadioButton
    private lateinit var heavyMaleRadio: RadioButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textInput = findViewById(R.id.textInput)
        statusText = findViewById(R.id.statusText)
        speedSeekBar = findViewById(R.id.speedSeekBar)
        pitchSeekBar = findViewById(R.id.pitchSeekBar)
        speedValue = findViewById(R.id.speedValue)
        pitchValue = findViewById(R.id.pitchValue)

        speakButton = findViewById(R.id.speakButton)
        exportButton = findViewById(R.id.exportButton)
        stopButton = findViewById(R.id.stopButton)

        hindiRadio = findViewById(R.id.hindiRadio)
        englishRadio = findViewById(R.id.englishRadio)
        femaleRadio = findViewById(R.id.femaleRadio)
        maleRadio = findViewById(R.id.maleRadio)
        heavyMaleRadio = findViewById(R.id.heavyMaleRadio)

        tts = TextToSpeech(this, this)

        speedSeekBar.max = 15
        speedSeekBar.progress = 5

        pitchSeekBar.max = 15
        pitchSeekBar.progress = 5

        updateValueLabels()

        speedSeekBar.setOnSeekBarChangeListener(seekListener)
        pitchSeekBar.setOnSeekBarChangeListener(seekListener)

        speakButton.setOnClickListener {
            speakText()
        }

        stopButton.setOnClickListener {
            tts?.stop()
            statusText.text = "Speech stopped"
        }

        exportButton.setOnClickListener {
            exportAudio()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            configureVoice()
            statusText.text = "BolVani is ready"
        } else {
            ttsReady = false
            statusText.text = "TTS engine initialization failed"
            Toast.makeText(
                this,
                "Please install or enable an Android TTS engine.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val seekListener = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(
            seekBar: SeekBar?,
            progress: Int,
            fromUser: Boolean
        ) {
            updateValueLabels()
            if (ttsReady) configureVoice()
        }

        override fun onStartTrackingTouch(seekBar: SeekBar?) {}

        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    private fun updateValueLabels() {
        val speed = 0.5f + (speedSeekBar.progress * 0.1f)
        val pitch = 0.5f + (pitchSeekBar.progress * 0.1f)

        speedValue.text = "Speed: %.1fx".format(speed)
        pitchValue.text = "Pitch: %.1fx".format(pitch)
    }

    private fun configureVoice() {
        val engine = tts ?: return
        if (!ttsReady) return

        val locale = if (hindiRadio.isChecked) {
            Locale("hi", "IN")
        } else {
            Locale("en", "IN")
        }

        val languageResult = engine.setLanguage(locale)

        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            statusText.text = "Selected language voice data is unavailable"
            return
        }

        val selectedVoice = when {
            femaleRadio.isChecked -> "female"
            heavyMaleRadio.isChecked -> "deep"
            else -> "male"
        }

        val availableVoices = engine.voices ?: emptySet()

        val matchingVoice = availableVoices.firstOrNull { voice ->
            voice.locale.language == locale.language &&
                when (selectedVoice) {
                    "female" -> {
                        voice.name.contains("female", true) ||
                        voice.name.contains("woman", true)
                    }
                    "deep" -> {
                        voice.name.contains("deep", true) ||
                        voice.name.contains("low", true)
                    }
                    else -> {
                        voice.name.contains("male", true) ||
                        voice.name.contains("man", true)
                    }
                }
        }

        if (matchingVoice != null) {
            engine.voice = matchingVoice
        }

        val speed = 0.5f + (speedSeekBar.progress * 0.1f)
        val pitch = 0.5f + (pitchSeekBar.progress * 0.1f)

        engine.setSpeechRate(speed)
        engine.setPitch(pitch)
    }

    private fun speakText() {
        if (!ttsReady) {
            statusText.text = "TTS engine is not ready"
            return
        }

        val text = textInput.text.toString().trim()

        if (text.isEmpty()) {
            textInput.error = "Please enter some text"
            return
        }

        configureVoice()

        val result = tts?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "bolvani_speech"
        )

        if (result == TextToSpeech.SUCCESS) {
            statusText.text = "Speaking..."
        } else {
            statusText.text = "Unable to start speech"
        }
    }

    private fun exportAudio() {
        if (!ttsReady) {
            statusText.text = "TTS engine is not ready"
            return
        }

        if (isExporting) {
            statusText.text = "Export already in progress"
            return
        }

        val text = textInput.text.toString().trim()

        if (text.isEmpty()) {
            textInput.error = "Please enter some text"
            return
        }

        configureVoice()

        val outputFile = File(cacheDir, "bolvani_audio.wav")
        if (outputFile.exists()) outputFile.delete()

        isExporting = true
        exportButton.isEnabled = false
        statusText.text = "Creating audio file..."

        tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {

                override fun onStart(utteranceId: String?) {}

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == "bolvani_export") {
                        runOnUiThread {
                            saveAudioToMusicFolder(outputFile)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == "bolvani_export") {
                        runOnUiThread {
                            finishExport("Audio export failed")
                        }
                    }
                }

                override fun onError(
                    utteranceId: String?,
                    errorCode: Int
                ) {
                    if (utteranceId == "bolvani_export") {
                        runOnUiThread {
                            finishExport("Audio export failed: $errorCode")
                        }
                    }
                }
            }
        )

        val result = tts?.synthesizeToFile(
            text,
            Bundle(),
            outputFile,
            "bolvani_export"
        )

        if (result != TextToSpeech.SUCCESS) {
            finishExport("Could not start audio export")
        }
    }

    private fun saveAudioToMusicFolder(file: File) {
        if (!file.exists() || file.length() == 0L) {
            finishExport("Generated audio file is empty")
            return
        }

        try {
            val values = ContentValues().apply {
                put(
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    "BolVani_${System.currentTimeMillis()}.wav"
                )
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Audio.Media.RELATIVE_PATH,
                        "Music/BolVani"
                    )
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }

            val uri = contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: throw Exception("Unable to create audio file")

            contentResolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: throw Exception("Unable to write audio file")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val updateValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, updateValues, null, null)
            }

            finishExport("Audio saved in Music/BolVani")

        } catch (e: Exception) {
            finishExport("Export error: ${e.message}")
        }
    }

    private fun finishExport(message: String) {
        isExporting = false
        exportButton.isEnabled = true
        statusText.text = message
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
