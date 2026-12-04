package com.androiddextv

import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import java.io.InputStream

class ScreenStreamer(
    private val manager: AdbManager,
    private val surface: Surface,
    private val log: (String) -> Unit,
    private val onFirstFrame: () -> Unit,
    private val onSize: (Int, Int) -> Unit
) {
    companion object {
        const val SERVER_VERSION = "5.0.1"
    }

    @Volatile private var running = false
    @Volatile private var lastServerLine = ""
    private var codec: MediaCodec? = null
    private val closers = mutableListOf<() -> Unit>()
    private var pts = 0L
    private var firstFrameShown = false

    fun start() {
        running = true
        Thread {
            try {
                run()
            } catch (e: Throwable) {
                if (running) log("Stream error: $e")
            } finally {
                release()
            }
        }.start()
    }

    fun stop() {
        running = false
        closeAll()
    }

    @Synchronized
    private fun closeAll() {
        for (closer in closers) {
            try { closer() } catch (e: Exception) { }
        }
        closers.clear()
    }

    private fun release() {
        closeAll()
        try { codec?.stop() } catch (e: Exception) { }
        try { codec?.release() } catch (e: Exception) { }
        codec = null
    }

    private fun run() {
        log("Starting scrcpy server on the phone...")
        val command = "CLASSPATH=${ServerPush.REMOTE_PATH} app_process / " +
            "com.genymobile.scrcpy.Server $SERVER_VERSION " +
            "tunnel_forward=true audio=false control=false cleanup=false " +
            "raw_stream=true max_size=1920" +
            (if (Mode.desktop) " new_display=1920x1080/240 start_app=com.android.settings" else "")
        val shell = manager.openStream("shell:$command")
        closers.add { shell.close() }

        Thread {
            try {
                val reader = shell.openInputStream().bufferedReader()
                while (running) {
                    val line = reader.readLine() ?: break
                    lastServerLine = line
                }
            } catch (e: Exception) { }
        }.start()

        val buffer = ByteArray(65536)
        var input: InputStream? = null
        var firstRead = 0
        for (attempt in 1..20) {
            if (!running) return
            Thread.sleep(500)
            try {
                val s = manager.openStream("localabstract:scrcpy")
                val i = s.openInputStream()
                val n = i.read(buffer)
                if (n > 0) {
                    closers.add { s.close() }
                    input = i
                    firstRead = n
                    break
                }
                s.close()
            } catch (e: Exception) { }
            log("Waiting for the server to start... ($attempt)\n$lastServerLine")
        }
        val stream = input
        if (stream == null) {
            log("Could not get video from the phone.\nServer said: $lastServerLine")
            return
        }

        val format = MediaFormat.createVideoFormat("video/avc", 1920, 1080)
        format.setInteger(MediaFormat.KEY_MAX_WIDTH, 1920)
        format.setInteger(MediaFormat.KEY_MAX_HEIGHT, 1920)
        val c = MediaCodec.createDecoderByType("video/avc")
        c.configure(format, surface, null, 0)
        c.start()
        codec = c

        var acc = ByteArray(1 shl 20)
        var accLen = 0
        var n = firstRead
        while (running) {
            if (accLen + n > acc.size) {
                acc = acc.copyOf(maxOf(acc.size * 2, accLen + n))
            }
            System.arraycopy(buffer, 0, acc, accLen, n)
            accLen += n

            var first = findStart(acc, accLen, 0)
            if (first >= 0) {
                while (true) {
                    val second = findStart(acc, accLen, first + 3)
                    if (second < 0) break
                    feed(c, acc, first, second - first)
                    first = second
                }
                System.arraycopy(acc, first, acc, 0, accLen - first)
                accLen -= first
            } else if (accLen > 512 * 1024) {
                accLen = 0
            }

            n = stream.read(buffer)
            if (n < 0) break
        }
        if (running) log("Video stream ended.\nServer said: $lastServerLine")
    }

    private fun findStart(data: ByteArray, len: Int, from: Int): Int {
        var i = from
        while (i + 3 <= len) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) {
                return if (i > 0 && data[i - 1] == 0.toByte()) i - 1 else i
            }
            i++
        }
        return -1
    }

    private fun feed(c: MediaCodec, data: ByteArray, offset: Int, size: Int) {
        var index = -1
        while (running && index < 0) {
            drain(c)
            index = c.dequeueInputBuffer(10000)
        }
        if (index < 0) return
        val inputBuffer = c.getInputBuffer(index) ?: return
        inputBuffer.clear()
        inputBuffer.put(data, offset, size)
        c.queueInputBuffer(index, 0, size, pts, 0)
        pts += 16666
        drain(c)
    }

    private fun drain(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val out = c.dequeueOutputBuffer(info, 0)
            if (out >= 0) {
                c.releaseOutputBuffer(out, true)
                if (!firstFrameShown) {
                    firstFrameShown = true
                    onFirstFrame()
                }
            } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = c.outputFormat
                var w = f.getInteger(MediaFormat.KEY_WIDTH)
                var h = f.getInteger(MediaFormat.KEY_HEIGHT)
                if (f.containsKey("crop-left") && f.containsKey("crop-right") &&
                    f.containsKey("crop-top") && f.containsKey("crop-bottom")
                ) {
                    w = f.getInteger("crop-right") - f.getInteger("crop-left") + 1
                    h = f.getInteger("crop-bottom") - f.getInteger("crop-top") + 1
                }
                onSize(w, h)
            } else if (out == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                // nothing to do
            } else {
                break
            }
        }
    }
}
