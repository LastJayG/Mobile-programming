package com.example.calculator

import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.os.Bundle
import android.graphics.Color
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
class MainActivity : AppCompatActivity() {

    private lateinit var tvDisplay: TextView
    private lateinit var rootLayout: LinearLayout
    private lateinit var gridLayout: GridLayout

    private var currentInput = ""
    private var firstOperand = 0.0
    private var operator = ""
    private var isNewInput = false

    private lateinit var soundPool: SoundPool
    private var clickSoundId: Int = 0

    private val db = FirebaseFirestore.getInstance()
    private val remoteConfig = FirebaseRemoteConfig.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        setContentView(R.layout.activity_main)

        rootLayout = findViewById(R.id.rootLayout)
        gridLayout = findViewById(R.id.gridLayout)
        tvDisplay = findViewById(R.id.tvDisplay)

        setupSoundPool()
        setupRemoteConfig()
        setupButtons()
        loadHistory()
        setupFCM()
    }

    // ───── SoundPool ─────
    private fun setupSoundPool() {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()
        clickSoundId = soundPool.load(this, R.raw.click, 1)
    }

    // ───── Remote Config (тема) ─────
    private fun setupRemoteConfig() {
        val settings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(0)
            .build()
        remoteConfig.setConfigSettingsAsync(settings)
        remoteConfig.setDefaultsAsync(mapOf(
            "bg_color" to "#1C1C1E",
            "button_color" to "#3A3A3C",
            "operator_color" to "#FF9F0A"
        ))

        remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
            val success: Boolean = task.isSuccessful
            if (success) {
                applyTheme()
            }
        }
    }

    private fun applyTheme() {
        val bgColor = remoteConfig.getString("bg_color")
        val buttonColor = remoteConfig.getString("button_color")
        val operatorColor = remoteConfig.getString("operator_color")

        // Фон
        rootLayout.setBackgroundColor(Color.parseColor(bgColor))

        // Цвет статус бара
        window.statusBarColor = Color.parseColor(bgColor)

        // Цвет кнопок
        val buttonIds = listOf(
            R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4,
            R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9,
            R.id.btnDot, R.id.btnClear, R.id.btnPercent
        )
        val operatorIds = listOf(
            R.id.btnPlus, R.id.btnMinus, R.id.btnMultiply,
            R.id.btnDivide, R.id.btnEquals
        )

        buttonIds.forEach { id ->
            findViewById<Button>(id).setBackgroundColor(Color.parseColor(buttonColor))
        }
        operatorIds.forEach { id ->
            findViewById<Button>(id).setBackgroundColor(Color.parseColor(operatorColor))
        }
    }

    // ───── FCM ─────
    private fun setupFCM() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                android.util.Log.d("FCM", "Token: $token")
            }
        }
    }

    // ───── Firestore история ─────
    private fun saveToHistory(expression: String, result: String) {
        val entry = hashMapOf(
            "expression" to expression,
            "result" to result,
            "timestamp" to System.currentTimeMillis()
        )
        db.collection("history").add(entry)
    }

    private fun loadHistory() {
        db.collection("history")
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val last = documents.documents[0]
                    val expr = last.getString("expression") ?: ""
                    val res = last.getString("result") ?: ""
                    Toast.makeText(this, "Последнее: $expr = $res", Toast.LENGTH_SHORT).show()
                }
            }
    }

    // ───── Кнопки ─────
    private fun setupButtons() {
        val numberButtons = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2",
            R.id.btn3 to "3", R.id.btn4 to "4", R.id.btn5 to "5",
            R.id.btn6 to "6", R.id.btn7 to "7", R.id.btn8 to "8",
            R.id.btn9 to "9"
        )

        for ((id, digit) in numberButtons) {
            findViewById<Button>(id).setOnClickListener {
                playClick(); appendDigit(digit)
            }
        }

        findViewById<Button>(R.id.btnPlus).setOnClickListener { playClick(); setOperator("+") }
        findViewById<Button>(R.id.btnMinus).setOnClickListener { playClick(); setOperator("-") }
        findViewById<Button>(R.id.btnMultiply).setOnClickListener { playClick(); setOperator("×") }
        findViewById<Button>(R.id.btnDivide).setOnClickListener { playClick(); setOperator("÷") }
        findViewById<Button>(R.id.btnEquals).setOnClickListener { playClick(); calculate() }
        findViewById<Button>(R.id.btnClear).setOnClickListener { playClick(); clear() }
        findViewById<Button>(R.id.btnDot).setOnClickListener { playClick(); appendDot() }
        findViewById<Button>(R.id.btnPercent).setOnClickListener { playClick(); percent() }
    }

    private fun playClick() {
        soundPool.play(clickSoundId, 1f, 1f, 0, 0, 1f)
    }

    private fun appendDigit(digit: String) {
        if (isNewInput) { currentInput = ""; isNewInput = false }
        currentInput += digit
        tvDisplay.text = currentInput
    }

    private fun appendDot() {
        if (!currentInput.contains(".")) {
            if (currentInput.isEmpty()) currentInput = "0"
            currentInput += "."
            tvDisplay.text = currentInput
        }
    }

    private fun setOperator(op: String) {
        if (currentInput.isNotEmpty()) firstOperand = currentInput.toDouble()
        operator = op
        isNewInput = true
    }

    private fun calculate() {
        if (operator.isEmpty() || currentInput.isEmpty()) return
        val secondOperand = currentInput.toDouble()
        val expression = "$firstOperand $operator $secondOperand"

        val result = when (operator) {
            "+" -> firstOperand + secondOperand
            "-" -> firstOperand - secondOperand
            "×" -> firstOperand * secondOperand
            "÷" -> {
                if (secondOperand == 0.0) {
                    tvDisplay.text = "Error"
                    isNewInput = true
                    return
                }
                firstOperand / secondOperand
            }
            else -> return
        }

        currentInput = if (result == result.toLong().toDouble()) {
            result.toLong().toString()
        } else {
            result.toString()
        }

        tvDisplay.text = currentInput
        saveToHistory(expression, currentInput) // ← сохраняем в Firebase
        operator = ""
        isNewInput = true
    }

    private fun clear() {
        currentInput = ""; firstOperand = 0.0; operator = ""; isNewInput = false
        tvDisplay.text = "0"
    }

    private fun percent() {
        if (currentInput.isNotEmpty()) {
            val value = currentInput.toDouble() / 100
            currentInput = value.toString()
            tvDisplay.text = currentInput
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        soundPool.release()
    }
}