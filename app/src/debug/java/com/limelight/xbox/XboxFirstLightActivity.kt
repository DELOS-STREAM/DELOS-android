package com.limelight.xbox

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.limelight.shell.data.qrCode
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Debug-build screen for the first contact with the owner's Xbox: sign in with a code, choose a console, count its video while the controller's
 * state goes to it (a button of the controller does not press anything on this screen then). No picture or sound. Not in release builds, and nothing in the app opens it; only the adb shell may (the manifest asks for the
 * DUMP permission, which apps do not have):
 * `adb shell am start -n io.github.meitoncz.delos.debug/com.limelight.xbox.XboxFirstLightActivity`.
 * Everything it logs is under the tag [TAG], without tokens, codes, names, ids and addresses ([XboxLog]).
 */
class XboxFirstLightActivity : Activity() {
    private val log = XboxLog { Log.i(TAG, it) }
    private val http = OkXboxHttp()
    private lateinit var store: XboxTokenStore
    private lateinit var tokens: XboxTokens
    private lateinit var column: LinearLayout
    private var consoles: List<XboxConsole> = emptyList()

    /** The work under way; what an older one still reports is ignored. */
    private var work: Thread? = null
    private var streaming = false

    /** The run that gets the controller's state, and that state; main thread. */
    private var light: XboxFirstLight? = null
    private var pad = XboxPad()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(10, 18, 12))
            isFillViewport = true
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()) else null
                @Suppress("DEPRECATION")
                if (bars != null) view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                else view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                insets
            }
        })
        store = XboxTokenStore(this, log)
        show("One moment.")
        start {
            tokens = XboxTokens(http, SystemXboxClock, store, log)
            if (tokens.signedIn) loadConsoles() else ui { notice() }
        }
    }

    /** Leaving the screen ends a stream; a sign-in goes on, because the player may approve it in another app on this device. */
    override fun onStop() {
        super.onStop()
        if (streaming) work?.interrupt()
    }

    override fun onDestroy() {
        work?.interrupt()
        super.onDestroy()
    }

    // ---- Work off the main thread ----

    private fun start(block: () -> Unit) {
        work?.interrupt()
        work = thread(name = "XboxFirstLight") {
            try {
                block()
            } catch (e: XboxException) {
                log.line("failed: ${e.message}")
                ui { failed(e) }
            } catch (e: Exception) {
                // A defect of this screen: its kind is enough, a message could quote an answer
                log.line("failed: ${e.javaClass.simpleName} at ${e.stackTrace.firstOrNull { it.className.startsWith("com.limelight") }}")
                ui { show("Something in this test screen broke (${e.javaClass.simpleName})."); button("Start over") { startOver() } }
            }
        }
    }

    /** Runs [block] on the main thread, unless other work has started or the screen is gone by then. */
    private fun ui(block: () -> Unit) {
        val from = Thread.currentThread()
        runOnUiThread { if (work === from && !isDestroyed) block() }
    }

    private fun startOver() {
        show("One moment.")
        start { if (tokens.signedIn) loadConsoles() else ui { notice() } }
    }

    private fun failed(e: XboxException) {
        if (e.failure == XboxFailure.CANCELLED) return
        show(e.failure.sentence)
        text("Step: ${e.step}\nHTTP: ${e.status ?: "none"}\nCode: ${e.code ?: "none"}", 16f)
        when (e.failure) {
            XboxFailure.CODE_EXPIRED -> button("Get a new code") { signIn() }
            XboxFailure.SIGNED_OUT, XboxFailure.DECLINED -> button("Sign in again") { signIn() }
            else -> {
                button("Try again") { startOver() }
                if (tokens.signedIn) button("Sign out") { signOut() }
            }
        }
    }

    // ---- The steps ----

    private fun notice() {
        show("DELOS is unofficial: Microsoft does not support it, and you use your account at your own risk.")
        button("I understand, sign in") { signIn() }
    }

    private fun signIn() {
        show("Getting a code from Microsoft.")
        start {
            val signIn = XboxSignIn(http, SystemXboxClock, log)
            val code = signIn.start()
            ui { showCode(code) }
            tokens.signIn(signIn.await(code))
            loadConsoles()
        }
    }

    private fun showCode(code: XboxDeviceCode) {
        show("Scan this with your phone and sign in to your Microsoft account.")
        // The code is a key to the account: not in screenshots or recordings
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val matrix = qrCode(code.qr)
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        val side = minOf(dp(280), resources.displayMetrics.widthPixels * 2 / 3, resources.displayMetrics.heightPixels * 2 / 3)
        column.addView(ImageView(this).apply {
            setImageDrawable(BitmapDrawable(resources, bitmap).apply { isFilterBitmap = false })
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "QR code of the sign-in page"
        }, LinearLayout.LayoutParams(side, side).apply { topMargin = dp(16) })
        text("Or open ${code.page} and enter this code:", 18f)
        text(code.userCode, 40f, bold = true)
        text("This screen goes on by itself when you are done.", 16f)
    }

    private fun loadConsoles() {
        ui { show("Looking for your consoles.") }
        val found = XboxFirstLight(http, tokens, store, NativeXboxTransport.FACTORY, SystemXboxClock, log, { UUID.randomUUID().toString() }).consoles()
        ui { consoles = found; showConsoles() }
    }

    private fun showConsoles() {
        streaming = false
        show(if (consoles.isEmpty()) "No console found. Turn it on and allow remote features in its settings." else "Turn the console on, then tap it.")
        for (console in consoles) button("${console.name}\n${power(console.power)}") { run(console, XboxTest.WITH_INPUT) }
        for (console in consoles) {
            button("${console.name}: HEVC declared, 2 variants (1 minute)") { probe(console, XboxCodecVariant.SECOND_ROUND) }
            button("${console.name}: all ${XboxCodecVariant.entries.size} codec variants") { probe(console, XboxCodecVariant.entries) }
        }
        button("Look again") { startOver() }
        button("Sign out") { signOut() }
    }

    private fun power(state: String) = when (state) {
        "On" -> "On"
        "Off" -> "Off: turn it on first"
        "ConnectedStandby" -> "Asleep: turn it on first"
        else -> "State: $state"
    }

    private fun signOut() {
        show("One moment.")
        start { tokens.signOut(); ui { notice() } }
    }

    private fun run(console: XboxConsole, test: XboxTest) {
        show(XboxStage.STARTING.sentence)
        streaming = true
        val light = XboxFirstLight(http, tokens, store, NativeXboxTransport.FACTORY, SystemXboxClock, log) { UUID.randomUUID().toString() }
        this.light = light.takeIf { test.withInput }
        pad = XboxPad()
        start {
            var numbers: TextView? = null
            val progress = object : XboxRun.Listener {
                override fun stage(stage: XboxStage) = ui {
                    val sentence = show(stage.sentence)
                    numbers = text("", 24f, bold = true)
                    if (stage != XboxStage.ENDING) button("Stop") { sentence.text = XboxStage.ENDING.sentence; work?.interrupt() }
                }

                override fun second(second: XboxSecond) = ui {
                    numbers?.text = "${test.seconds - second.number} s left\n${second.picture ?: "No picture yet"}\n" +
                        "${second.frames} pictures per second\n${XboxReport.rounded(second.megabits)} Mbit per second\n${second.packetsLostTotal} packets lost\n${second.input.reports} controller changes sent"
                }
            }
            val report = light.run(console, test, Locale.getDefault().toLanguageTag(), TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000, progress)
            ui { showReport(console, test, report) }
        }
    }

    private fun showReport(console: XboxConsole, shown: XboxTest, report: XboxReport) {
        streaming = false
        light = null
        show(report.verdict())
        if (report.seconds.isNotEmpty()) text(if (report.outlivedAMinute) "The session outlived a minute." else "The session did not outlive a minute.", 20f, bold = true)
        text(report.lines().drop(1).joinToString("\n\n"), 15f).gravity = Gravity.START
        for (test in XboxTest.entries) button(if (test == shown) "${test.label}: again" else test.label) { run(console, test) }
        button("Back to the consoles") { startOver() }
    }

    /** The codec test (XboxCodecProbe): each of [variants] by itself, one after another. */
    private fun probe(console: XboxConsole, variants: List<XboxCodecVariant>) {
        streaming = true
        val light = XboxFirstLight(http, tokens, store, NativeXboxTransport.FACTORY, SystemXboxClock, log) { UUID.randomUUID().toString() }
        this.light = light
        pad = XboxPad()
        show("One moment.")
        start {
            val outcome = XboxCodecProbe(light, SystemXboxClock, log).run(console, variants, Locale.getDefault().toLanguageTag(),
                TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000, object : XboxCodecProbe.Listener {
                    override fun variant(variant: XboxCodecVariant, seconds: Long, results: List<XboxCodecResult>) = ui {
                        val sentence = show("${variants.indexOf(variant) + 1} of ${variants.size}: ${variant.label}")
                        // Counts on by itself until the next variant clears the screen
                        val since = System.currentTimeMillis() - seconds * 1000
                        val time = text("", 20f)
                        time.post(object : Runnable {
                            override fun run() {
                                if (time.parent == null || isDestroyed) return
                                time.text = time((System.currentTimeMillis() - since) / 1000)
                                time.postDelayed(this, 1000)
                            }
                        })
                        results.forEach { text(it.line(), 18f) }
                        button("Stop") { sentence.text = XboxStage.ENDING.sentence; work?.interrupt() }
                    }
                })
            ui {
                streaming = false
                this.light = null
                show(outcome.stopped?.let { "The test stopped: $it" } ?: "The codec test is done.")
                text("${outcome.results.size} of ${variants.size} variants in ${time(outcome.seconds)}", 20f)
                outcome.results.forEach { text(it.line(), 20f, bold = true) }
                button("Back to the consoles") { startOver() }
                text(outcome.results.joinToString("\n\n") { r -> r.report.lines().drop(1).joinToString("\n") }, 14f).gravity = Gravity.START
            }
        }
    }

    private fun time(seconds: Long) = "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

    // ---- The controller, for a run with input ----

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val button = BUTTONS[event.keyCode]
        if (light == null || button == null || !event.isFromSource(InputDevice.SOURCE_GAMEPAD) && !event.isFromSource(InputDevice.SOURCE_DPAD)) return super.dispatchKeyEvent(event)
        change(pad.copy(buttons = if (event.action == KeyEvent.ACTION_DOWN) pad.buttons or button else pad.buttons and button.inv()))
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (light == null || !event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(event)
        fun stick(axis: Int, sign: Int = 1) = (event.getAxisValue(axis) * sign * 32767).toInt().coerceIn(-32767, 32767)
        fun trigger(vararg axes: Int) = (axes.maxOf(event::getAxisValue) * 65535).toInt().coerceIn(0, 65535)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val hat = (if (hatX < -.5f) XboxButton.LEFT else 0) or (if (hatX > .5f) XboxButton.RIGHT else 0) or
            (if (hatY < -.5f) XboxButton.UP else 0) or (if (hatY > .5f) XboxButton.DOWN else 0)
        change(XboxPad(pad.buttons and HAT.inv() or hat, trigger(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE), trigger(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS),
            stick(MotionEvent.AXIS_X), stick(MotionEvent.AXIS_Y, -1), stick(MotionEvent.AXIS_Z), stick(MotionEvent.AXIS_RZ, -1)))
        return true
    }

    private fun change(next: XboxPad) {
        if (next == pad) return
        pad = next
        light?.controller(next)
    }

    // ---- Views ----

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    /** Clears the screen and says [sentence]. */
    private fun show(sentence: String): TextView {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        column.removeAllViews()
        text("DELOS · XBOX test", 14f)
        return text(sentence, 26f, bold = true)
    }

    private fun text(value: String, size: Float, bold: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        column.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private fun button(label: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            textSize = 20f
            isAllCaps = false
            minHeight = dp(72)
            setOnClickListener { action() }
        }
        val width = minOf(dp(480), resources.displayMetrics.widthPixels - dp(48))
        column.addView(button, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        // The first button is the next step: a controller or a remote starts there
        if (column.focusedChild == null) button.requestFocus()
    }

    private companion object {
        const val TAG = "XboxFirstLight"
        const val HAT = XboxButton.UP or XboxButton.DOWN or XboxButton.LEFT or XboxButton.RIGHT
        val BUTTONS = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to XboxButton.A, KeyEvent.KEYCODE_BUTTON_B to XboxButton.B, KeyEvent.KEYCODE_BUTTON_X to XboxButton.X,
            KeyEvent.KEYCODE_BUTTON_Y to XboxButton.Y, KeyEvent.KEYCODE_BUTTON_L1 to XboxButton.LB, KeyEvent.KEYCODE_BUTTON_R1 to XboxButton.RB,
            KeyEvent.KEYCODE_BUTTON_THUMBL to XboxButton.LS, KeyEvent.KEYCODE_BUTTON_THUMBR to XboxButton.RS, KeyEvent.KEYCODE_BUTTON_START to XboxButton.MENU,
            KeyEvent.KEYCODE_BUTTON_SELECT to XboxButton.VIEW, KeyEvent.KEYCODE_BUTTON_MODE to XboxButton.XBOX, KeyEvent.KEYCODE_DPAD_UP to XboxButton.UP,
            KeyEvent.KEYCODE_DPAD_DOWN to XboxButton.DOWN, KeyEvent.KEYCODE_DPAD_LEFT to XboxButton.LEFT, KeyEvent.KEYCODE_DPAD_RIGHT to XboxButton.RIGHT)
    }
}
