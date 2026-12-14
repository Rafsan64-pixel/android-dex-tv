package com.androiddextv

import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class ScreenStreamer(
    private val manager: AdbManager,
    private val surface: Surface,
    private val log: (String) -> Unit,
    private val onFirstFrame: () -> Unit,
    private val onSize: (Int, Int) -> Unit
) {
    companion object {
        const val SERVER_VERSION = "5.0.1"
        const val CODEC_H264 = 0x68323634
    }

    @Volatile private var running = false
    @Volatile private var lastServerLine = ""
    @Volatile var controlOut: OutputStream? = null
    private var codec: MediaCodec? = null
    private val closers = mutableListOf<() -> Unit>()
    private var firstFrameShown = false
    private val serverLog = StringBuilder()

    private fun addLog(line: String) {
        synchronized(serverLog) {
            serverLog.append(line).append('\n')
            if (serverLog.length > 1500) {
                serverLog.delete(0, serverLog.length - 1500)
            }
        }
    }

    private fun snapshotLog(): String = synchronized(serverLog) { serverLog.toString() }

    fun start() {
        running = true
        Thread {
            try {
                run()
            } catch (e: Throwable) {
                if (running) log("Stream error: $e\nServer said: $lastServerLine")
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
        controlOut = null
    }

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02x".format(it) }

    private fun int32(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun readFully(input: InputStream, count: Int): ByteArray {
        val data = ByteArray(count)
        var done = 0
        while (done < count) {
            val n = input.read(data, done, count - done)
            if (n < 0) throw IOException("Stream closed")
            done += n
        }
        return data
    }

    private fun startCodec(width: Int, height: Int) {
        val format = MediaFormat.createVideoFormat("video/avc", width, height)
        format.setInteger(MediaFormat.KEY_MAX_WIDTH, 4096)
        format.setInteger(MediaFormat.KEY_MAX_HEIGHT, 4096)
        val c = MediaCodec.createDecoderByType("video/avc")
        c.configure(format, surface, null, 0)
        c.start()
        codec = c
    }

    private fun run() {
        log("Starting scrcpy server on the phone...")
        val args = Mode.serverArgs()
        addLog("ARGS:$args")
        val command = "CLASSPATH=${ServerPush.REMOTE_PATH} app_process / " +
            "com.genymobile.scrcpy.Server $SERVER_VERSION " +
            "tunnel_forward=true audio=false cleanup=false" +
            args
        val shell = manager.openStream("shell:$command")
        closers.add { shell.close() }

        Thread {
            try {
                val reader = shell.openInputStream().bufferedReader()
                while (running) {
                    val line = reader.readLine() ?: break
                    lastServerLine = line
                    addLog(line)
                }
            } catch (e: Exception) { }
        }.start()

        // Open the video socket first, then the control socket
        var video: InputStream? = null
        for (attempt in 1..20) {
            if (!running) return
            Thread.sleep(500)
            try {
                val videoStream = manager.openStream("localabstract:scrcpy")
                val controlStream = manager.openStream("localabstract:scrcpy")
                val videoIn = videoStream.openInputStream()
                val dummy = videoIn.read()
                if (dummy >= 0) {
                    closers.add { videoStream.close() }
                    closers.add { controlStream.close() }
                    video = videoIn
                    controlOut = controlStream.openOutputStream()
                    break
                }
                videoStream.close()
                controlStream.close()
            } catch (e: Exception) { }
            log("Waiting for the server to start... ($attempt)\n$lastServerLine")
        }
        val input = video
        if (input == null) {
            log("Could not connect to the phone's server.\n" + snapshotLog())
            return
        }

        val nameBytes = readFully(input, 64)
        val deviceName = String(nameBytes).trim { it == '\u0000' || it == ' ' }
        val codecId = int32(readFully(input, 4), 0)
        if (codecId != CODEC_H264) {
            log("Unexpected video codec id: 0x" + Integer.toHexString(codecId) +
                "\nDevice: $deviceName\nServer said: $lastServerLine")
            return
        }
        log("Connected to $deviceName. Waiting for video...")

        var ptsUs: Long
        while (running) {
            val header = readFully(input, 12)
            val first = header[0].toInt() and 0xFF

            if ((first and 0x80) != 0) {
                // session packet: video width and height
                val w = int32(header, 4)
                val h = int32(header, 8)
                if (w in 1..8192 && h in 1..8192) {
                    onSize(w, h)
                    if (codec == null) startCodec(w, h)
                } else {
                    log("Odd session packet: " + hex(header))
                }
                continue
            }

            val isConfig = (first and 0x40) != 0
            val isKey = (first and 0x20) != 0
            ptsUs = (first and 0x1F).toLong()
            for (i in 1..7) {
                ptsUs = (ptsUs shl 8) or (header[i].toLong() and 0xFF)
            }
            val size = int32(header, 8)
            if (size < 0 || size > 10_000_000) {
                log("Bad packet size $size\nHeader: " + hex(header) + "\nServer said: $lastServerLine")
                return
            }
            val payload = readFully(input, size)
            if (codec == null) startCodec(1920, 1080)
            val c = codec ?: return
            feed(c, payload, ptsUs, isConfig, isKey)
        }
    }

    private fun feed(c: MediaCodec, data: ByteArray, ptsUs: Long, config: Boolean, key: Boolean) {
        var index = -1
        while (running && index < 0) {
            drain(c)
            index = c.dequeueInputBuffer(10000)
        }
        if (index < 0) return
        val inputBuffer = c.getInputBuffer(index) ?: return
        inputBuffer.clear()
        inputBuffer.put(data, 0, data.size)
        var flags = 0
        if (config) flags = flags or MediaCodec.BUFFER_FLAG_CODEC_CONFIG
        if (key) flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        c.queueInputBuffer(index, 0, data.size, ptsUs, flags)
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
                    log("Server log:\n" + snapshotLog())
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
