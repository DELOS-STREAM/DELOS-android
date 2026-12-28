package com.limelight.xbox

import com.limelight.nvstream.av.video.VideoDecoderRenderer
import com.limelight.nvstream.jni.MoonBridge

/**
 * The pictures of a stream into the decoder [renderer], which is set up from the first keyframe's own size: the answer of the console names
 * another profile, level and size than it sends. A keyframe of another size changes the decoder before it. Called from one thread.
 */
internal class XboxVideo(private val renderer: VideoDecoderRenderer, private val framesPerSecond: Int, private val log: XboxLog,
                         private val started: (width: Int, height: Int) -> Unit) {
    private var width = 0
    private var height = 0

    /** Whether the renderer was set up, so that it has to be stopped and cleaned up. */
    @Volatile var running = false
        private set

    /** False when the decoder needs a keyframe. Throws [XboxException] when it cannot be set up. */
    fun picture(frame: XboxVideoFrame): Boolean {
        val sps = frame.sps
        val pps = frame.pps
        val type = if (sps != null && pps != null) MoonBridge.FRAME_TYPE_IDR else MoonBridge.FRAME_TYPE_PFRAME
        if (!running) {
            if (sps == null) return false
            log.line("video: ${frame.width} × ${frame.height}, setting up the decoder")
            renderer.setFrameTimesAreNanoTime()
            if (renderer.setup(MoonBridge.VIDEO_FORMAT_H264, frame.width, frame.height, framesPerSecond) != 0) throw XboxException(XboxFailure.DECODER, STAGE)
            renderer.start()
            running = true
            width = frame.width
            height = frame.height
            started(width, height)
        } else if (sps != null && (frame.width != width || frame.height != height)) {
            val from = System.nanoTime()
            width = frame.width
            height = frame.height
            renderer.changeSize(width, height)
            log.line("video: now $width × $height, the decoder changed in ${(System.nanoTime() - from) / 1_000_000} ms")
        }
        fun submit(data: ByteArray, size: Int, kind: Int) = renderer.submitDecodeUnit(data, size, kind, frame.number, type, 0.toChar(), frame.firstUs,
            frame.completeUs) != MoonBridge.DR_NEED_IDR
        if (sps != null && pps != null && !(submit(sps, sps.size, MoonBridge.BUFFER_TYPE_SPS) && submit(pps, pps.size, MoonBridge.BUFFER_TYPE_PPS))) return false
        return submit(frame.data, frame.size, MoonBridge.BUFFER_TYPE_PICDATA)
    }

    /** Once no [picture] comes any more. */
    fun close() {
        if (!running) return
        running = false
        renderer.stop()
        renderer.cleanup()
    }

    companion object {
        /** The stage of the stream loader and of the failure text; "video" in it blames the decoder. */
        const val STAGE = "video stream"
    }
}
