package com.limelight.shell.ui

import android.app.Instrumentation
import android.opengl.GLES30
import android.os.Bundle
import android.util.Log
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.limelight.shell.settings.Appearance
import com.limelight.shell.settings.Palette
import com.limelight.shell.side.PlatformSide
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Every line of a launch's information keeps [TunnelText.CONTRAST] : 1 over the brightest pixel behind it, particles included: every tunnel,
 * side, palette and shape of screen, a whole flight long. Draws with the app's own [TunnelRenderer]; no screen and no stream is started:
 * `adb shell am instrument -w <app id>/com.limelight.shell.ui.TunnelTextInstrumentation` (`-e tunnel spiral` for one of them).
 */
class TunnelTextInstrumentation : Instrumentation() {
    private var only: LaunchTunnel? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        only = arguments?.getString("tunnel")?.let { name -> LaunchTunnel.entries.first { it.name.equals(name, ignoreCase = true) } }
        start()
    }

    private class Shape(val name: String, val width: Int, val height: Int, val block: Rect)

    private val shapes = listOf(
        Shape("16:9", 1280, 720, Rect(400f, 516f, 880f, 654f)), Shape("phone", 1434, 660, Rect(560f, 392f, 872f, 544f)),
        Shape("portrait", 660, 1434, Rect(170f, 1080f, 490f, 1240f)), Shape("4:3", 1032, 774, Rect(330f, 560f, 702f, 700f)),
    )

    /** Reads the picture behind the information before it is shown. */
    private class Reader(private val shape: Shape) : TunnelProbe {
        private val width = shape.block.width.toInt()
        private val height = shape.block.height.toInt()
        private val pixels = ByteBuffer.allocateDirect(width * height * 4)
        @Volatile var brightest = -1f
        @Volatile var done = CountDownLatch(1)

        override fun begin() = Unit
        override fun end() {
            pixels.clear()
            GLES30.glReadPixels(shape.block.left.toInt(), shape.height - shape.block.bottom.toInt(), width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            var most = 0f
            for (i in 0 until width * height) {
                val r = pixels.get(4 * i).toInt() and 255
                val g = pixels.get(4 * i + 1).toInt() and 255
                val b = pixels.get(4 * i + 2).toInt() and 255
                // Cheap first: only a pixel this bright can be the worst one
                if (r > 50 || g > 50 || b > 50) most = maxOf(most, Color(r, g, b).luminance())
            }
            brightest = most
        }
        override fun presented() = done.countDown()
    }

    override fun onStart() {
        val result = Bundle()
        val report = StringBuilder()
        var failed = 0
        try {
            val looks = PlatformSide.entries.map { it to Appearance() } + Palette.entries.map { PlatformSide.PC to Appearance(palette = it) }
            for (tunnel in LaunchTunnel.entries.filter { only == null || it == only }) {
                var worst = 100f
                var bare = 100f
                for (shape in shapes) for ((index, look) in looks.withIndex()) {
                    val (side, appearance) = look
                    val own = index < PlatformSide.entries.size
                    val colors = side.passageColors(appearance, null, tunnel = true)
                    val ink = colors.text2.luminance()
                    val reader = Reader(shape)
                    TunnelRenderer.probe = reader
                    val output = TunnelRenderer.open(tunnel, side.tunnelColours(colors), shape.width, shape.height, TunnelText.ceiling(colors.text2))
                    fun contrast(time: Float, place: TunnelText): Float {
                        reader.done = CountDownLatch(1)
                        output.draw(TunnelFrame(time, time * HyperspaceTravel.speed(1f), 1f, 0f, place))
                        check(reader.done.await(20, TimeUnit.SECONDS)) { "no frame of $tunnel" }
                        return (ink + .05f) / (reader.brightest + .05f)
                    }
                    val place = TunnelText.of(shape.block, shape.width.toFloat(), shape.height.toFloat())
                    var time = .5f
                    while (time <= 6f) {
                        val now = contrast(time, place)
                        worst = minOf(worst, now)
                        if (now < TunnelText.CONTRAST) {
                            failed++
                            report.append("FAIL $tunnel ${shape.name} $side ${appearance.palette} at $time: $now\n")
                        }
                        if (own) bare = minOf(bare, contrast(time, TunnelText(9f, 9f, 0f, 0f)))
                        time += if (own) .5f else 2.5f
                    }
                    output.release()
                }
                report.append("%s: %.2f, without stepping back %.2f\n".format(Locale.ROOT, tunnel.name.lowercase(), worst, bare))
            }
        } catch (e: Exception) {
            failed++
            report.append("FAIL: ").append(Log.getStackTraceString(e))
        } finally {
            TunnelRenderer.probe = null
        }
        result.putString("stream", report.append(if (failed == 0) "PASS\n" else "$failed failed\n").toString())
        finish(if (failed == 0) -1 else 0, result)
    }
}
