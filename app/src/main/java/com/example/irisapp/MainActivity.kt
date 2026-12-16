package com.example.irisapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

@SuppressLint("ClickableViewAccessibility")
class MainActivity : AppCompatActivity() {

    // Features tab text
    private lateinit var statusText: TextView
    private lateinit var heardText: TextView

    // Home tab
    private lateinit var homeScreen: View
    private lateinit var featuresScreen: View
    private lateinit var homeTitle: TextView
    private lateinit var homeHeard: TextView
    private lateinit var orb: OrbView

    // Bottom bar icons that change colour
    private lateinit var navHome: ImageView
    private lateinit var navFeatures: ImageView

    private lateinit var speech: SpeechManager
    private lateinit var tts: TextToSpeech
    private val parser = CommandParser()

    private val activeColor = Color.parseColor("#4B47A5")
    private val inactiveColor = Color.parseColor("#94A3B8")

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) speech.start() else say("Microphone permission is needed")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        heardText = findViewById(R.id.heardText)
        homeScreen = findViewById(R.id.homeScreen)
        featuresScreen = findViewById(R.id.featuresScreen)
        homeTitle = findViewById(R.id.homeTitle)
        homeHeard = findViewById(R.id.homeHeard)
        orb = findViewById(R.id.orbView)
        navHome = findViewById(R.id.navHome)
        navFeatures = findViewById(R.id.navFeatures)

        // The app's voice
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts.setLanguage(Locale("en", "IN"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.US)
                }
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread { orb.state = OrbState.IDLE }
                    }
                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread { orb.state = OrbState.IDLE }
                    }
                })
            }
        }

        // The app's ears
        speech = SpeechManager(
            this,
            onState = { s ->
                setStatus(s)
                orb.state = if (s.startsWith("Processing")) OrbState.THINKING else OrbState.LISTENING
            },
            onPartial = { setHeard(it) },
            onFinal = { text ->
                setHeard(text)
                orb.setLevel(0f)
                orb.state = OrbState.THINKING
                execute(parser.parse(text))
            },
            onFail = { say(it) },
            onLevel = { orb.setLevel(it) }
        )

        // Mic button and the orb both start listening
        val mic = findViewById<View>(R.id.micButton)
        pressable(mic, pressed = 0.92f, hover = 1.08f)
        mic.setOnClickListener { startListening() }
        orb.setOnClickListener { startListening() }

        // Cards and bottom icons: tapping does the same as saying the command
        val taps = mapOf(
            R.id.cardNavigation to CommandIntent.NAVIGATE,
            R.id.cardCurrency to CommandIntent.CURRENCY,
            R.id.cardEmergency to CommandIntent.EMERGENCY,
            R.id.cardRead to CommandIntent.READ_TEXT,
            R.id.cardSurroundings to CommandIntent.SURROUNDINGS,
            R.id.navHome to CommandIntent.HOME,
            R.id.navFeatures to CommandIntent.FEATURES,
            R.id.navEmergency to CommandIntent.EMERGENCY,
            R.id.navSettings to CommandIntent.SETTINGS
        )
        taps.forEach { (id, intent) ->
            val v = findViewById<View>(id)
            pressable(v, pressed = 0.95f, hover = 1.03f)
            v.setOnClickListener { execute(Command(intent)) }
        }
    }

    private fun startListening() {
        tts.stop()
        when {
            !speech.isAvailable() ->
                say("Speech recognition is not available on this phone")
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED -> speech.start()
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // One place that decides what each command does (voice or tap)
    private fun execute(cmd: Command) {
        val reply = when (cmd.intent) {
            CommandIntent.EMERGENCY -> "Emergency contact selected"
            CommandIntent.NAVIGATE ->
                if (cmd.arg != null) "Navigating to ${cmd.arg}" else "Where do you want to go?"
            CommandIntent.CURRENCY -> "Hold a note in front of the camera"
            CommandIntent.READ_TEXT -> "Point the camera at the text"
            CommandIntent.SURROUNDINGS -> "Checking your surroundings"
            CommandIntent.HOME -> {
                showHome(true)
                "You are on the home screen"
            }
            CommandIntent.FEATURES -> {
                showHome(false)
                "Opening features"
            }
            CommandIntent.SETTINGS -> "Opening settings"
            CommandIntent.UNKNOWN ->
                "Sorry, I did not understand. Try navigation, currency, read text, or emergency"
        }
        say(reply)
    }

    // Switch between the Home tab and the Features tab
    private fun showHome(show: Boolean) {
        val incoming = if (show) homeScreen else featuresScreen
        val outgoing = if (show) featuresScreen else homeScreen
        if (incoming.visibility == View.VISIBLE) return
        outgoing.visibility = View.GONE
        incoming.alpha = 0f
        incoming.visibility = View.VISIBLE
        incoming.animate().alpha(1f).setDuration(250).start()
        navHome.imageTintList = ColorStateList.valueOf(if (show) activeColor else inactiveColor)
        navFeatures.imageTintList = ColorStateList.valueOf(if (show) inactiveColor else activeColor)
    }

    // Both tabs show the same text, so it is correct whichever tab is open
    private fun setStatus(text: String) {
        statusText.text = text
        homeTitle.text = text
    }

    private fun setHeard(text: String) {
        heardText.text = text
        homeHeard.text = text
    }

    private fun say(message: String) {
        setStatus(message)
        val result = tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "iris")
        orb.state = if (result == TextToSpeech.ERROR) OrbState.IDLE else OrbState.SPEAKING
    }

    // Shrinks a little when pressed, grows a little on mouse hover
    private fun pressable(v: View, pressed: Float, hover: Float) {
        fun scaleTo(s: Float) {
            v.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> scaleTo(pressed)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> scaleTo(1f)
            }
            false
        }
        v.setOnHoverListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_HOVER_ENTER -> scaleTo(hover)
                MotionEvent.ACTION_HOVER_EXIT -> scaleTo(1f)
            }
            false
        }
    }

    override fun onDestroy() {
        speech.stop()
        tts.shutdown()
        super.onDestroy()
    }
}