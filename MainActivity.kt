package com.bolvani.tts

import android.content.ContentValues
import android.net.Uri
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var exportFile: File? = null
    private lateinit var textInput: EditText
    private lateinit var statusText: TextView
    private lateinit var speedSeekBar: SeekBar
    private lateinit var pitchSeekBar: SeekBar
    private lateinit var speedValue: TextView
    private lateinit var pitchValue: TextView
    private lateinit var speakButton: Button
    private lateinit var exportButton: Button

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

        speedSeekBar.setOnSeekBarChangeListener(seekListener { value ->
            speedValue.text = "Speed: %.1fx".format(value)
        })
        pitchSeekBar.setOnSeekBarChangeListener(seekListener { value ->
            pitchValue.text = "Pitch: %.1fx".format(value)
        })

        speakButton.setOnClickListener { speak() }
        findViewById<Button>(R.id.stopButton).setOnClickListener {
            tts?.stop()
            statusText.text = "Speech stopped."
        }
        exportButton.setOnClickListener { exportAudio() }

        tts = TextToSpeech(this, this)
    }

    private fun seekListener(update: (Float) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            update(0.5f + progress / 100f)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            statusText.text = "Speech engine initialization failed. Check Android TTS settings."
            return
        }
        ready = true
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                runOnUiThread { statusText.text = "Speaking..." }
            }
            override fun onDone(utteranceId: String?) {
                runOnUiThread {
                    if (utteranceId == "bolvani_export") finishExport()
                    else statusText.text = "Finished."
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread { statusText.text = "Speech processing error." }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                runOnUiThread { statusText.text = "Speech error: $errorCode" }
            }
        })
        configureVoice()
        statusText.text = "Ready. Enter text to begin."
    }

    private fun configureVoice() {
        val engine = tts ?: return
        val hindi = findViewById<RadioButton>(R.id.hindiRadio).isChecked
        val locale = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            statusText.text = "Selected language voice is not installed. Install it in Android Text-to-speech settings."
        }

        val selectedVoice = when {
            findViewById<RadioButton>(R.id.femaleRadio).isChecked -> "female"
            findViewById<RadioButton>(R.id.heavyMaleRadio).isChecked -> "deep"
            else -> "male"
        }
        val voices = engine.voices ?: emptySet()
        val matching = voices.firstOrNull { voice ->
            voice.locale.language == locale.language &&
                (if (selectedVoice == "female") {
                    voice.name.contains("female", true) || voice.name.contains("woman", true)
                } else {
                    voice.name.contains("male", true) || voice.name.contains("man", true)
                })
        }
        if (matching != null) engine.voice = matching

        val speed = 0.5f + speedSeekBar.progress / 100f
        val pitchBase = 0.5f + pitchSeekBar.progress / 100f
        val stylePitch = when (selectedVoice) {
            "female" -> 1.12f
            "deep" -> 0.78f
            else -> 0.95f
        }
        engine.setSpeechRate(speed)
        engine.setPitch((pitchBase * stylePitch).coerceIn(0.5f, 2.0f))
    }

    private fun speak() {
        if (!ready) {
            statusText.text = "Speech engine is not ready yet."
            return
        }
        val text = textInput.text.toString().trim()
        if (text.isEmpty()) {
            textInput.error = "Please enter some text"
            return
        }
        configureVoice()
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bolvani_speak")
        if (result == TextToSpeech.ERROR) statusText.text = "Unable to start speech."
    }

    private fun exportAudio() {
        if (!ready) {
            statusText.text = "Speech engine is not ready yet."
            return
        }
        val text = textInput.text.toString().trim()
        if (text.isEmpty()) {
            textInput.error = "Please enter some text"
            return
        }
        configureVoice()
        val file = File(cacheDir, "bolvani_${System.currentTimeMillis()}.wav")
        exportFile = file
        val result = tts?.synthesizeToFile(text, Bundle(), file, "bolvani_export")
        if (result == TextToSpeech.ERROR) {
            exportFile = null
            statusText.text = "Audio export could not be started."
        } else {
            statusText.text = "Creating WAV audio..."
        }
    }

    private fun finishExport() {
        val source = exportFile ?: return
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "BolVani_${System.currentTimeMillis()}.wav")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/BolVani")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val resolver = contentResolver
            val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create audio file")
            resolver.openOutputStream(uri)?.use { output ->
                FileInputStream(source).use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Could not write audio file")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            source.delete()
            exportFile = null
            runOnUiThread {
                statusText.text = "WAV saved in Music/BolVani."
                Toast.makeText(this, "Audio exported successfully", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            runOnUiThread { statusText.text = "Export failed: ${e.message}" }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
