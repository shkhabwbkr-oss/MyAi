package com.example.myai

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var keyBox: EditText
    private lateinit var logView: TextView
    private lateinit var micBtn: Button
    private lateinit var stopBtn: Button
    private lateinit var tts: TextToSpeech

    private var continuous = false
    private val history = mutableListOf<Pair<String, String>>()
    private val prefs by lazy { getSharedPreferences("myai", MODE_PRIVATE) }

    private val micLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (spoken.isNullOrBlank()) {
                append("(کچھ سنائی نہیں دیا)")
                if (continuous) startListening()
            } else {
                ask(spoken)
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening() else append("مائیک کی اجازت نہیں ملی")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        keyBox = findViewById(R.id.keyBox)
        logView = findViewById(R.id.logView)
        micBtn = findViewById(R.id.micBtn)
        stopBtn = findViewById(R.id.stopBtn)
        keyBox.setText(prefs.getString("api_key", ""))

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts.language = Locale("ur", "PK")
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onError(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                // جواب ختم ہونے کے بعد خود دوبارہ سنیں، جب تک بات چیت جاری ہو
                if (continuous) runOnUiThread { startListening() }
            }
        })

        stopBtn.setOnClickListener {
            continuous = false
            tts.stop()
            append("بات چیت روک دی گئی")
        }

        micBtn.setOnClickListener {
            saveKey()
            continuous = true
            val granted = ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) startListening()
            else permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onPause() {
        super.onPause()
        saveKey()
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }

    private fun saveKey() {
        prefs.edit().putString("api_key", keyBox.text.toString().trim()).apply()
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "بولیں...")
        try {
            micLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "اس فون پر اسپیچ ریکگنیشن دستیاب نہیں ہے", Toast.LENGTH_LONG).show()
        }
    }

    private fun ask(text: String) {
        val key = keyBox.text.toString().trim()
        if (key.isEmpty()) {
            append("پہلے اوپر API key ڈالیں")
            return
        }
        append("آپ: $text")
        history.add("user" to text)

        thread {
            ClaudeClient.send(key, history.toList()) { result ->
                runOnUiThread {
                    result.onSuccess { reply ->
                        history.add("assistant" to reply)
                        append("AI: $reply")
                        tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "reply")
                    }.onFailure { e ->
                        history.removeLastOrNull()
                        append("خرابی: ${e.message}")
                    }
                }
            }
        }
    }

    private fun append(line: String) {
        logView.append(line + "\n\n")
    }
}
