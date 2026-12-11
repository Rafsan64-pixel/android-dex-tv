package com.androiddextv

import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors

object Control {
    private val executor = Executors.newSingleThreadExecutor()

    private fun send(out: OutputStream?, data: ByteArray) {
        if (out == null) return
        executor.execute {
            try {
                out.write(data)
                out.flush()
            } catch (e: Exception) { }
        }
    }

    // action: 0 = down, 1 = up, 2 = move
    fun touch(out: OutputStream?, action: Int, x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val buf = ByteBuffer.allocate(32)
        buf.put(2)
        buf.put(action.toByte())
        buf.putLong(0L)
        buf.putInt(x.coerceIn(0, w - 1))
        buf.putInt(y.coerceIn(0, h - 1))
        buf.putShort(w.toShort())
        buf.putShort(h.toShort())
        buf.putShort(if (action == 1) 0 else (-1).toShort())
        buf.putInt(0)
        buf.putInt(if (action == 1) 0 else 1)
        send(out, buf.array())
    }

    // action: 0 = down, 1 = up (same numbers as Android's KeyEvent)
    fun key(out: OutputStream?, action: Int, keyCode: Int, meta: Int) {
        val buf = ByteBuffer.allocate(14)
        buf.put(0)
        buf.put(action.toByte())
        buf.putInt(keyCode)
        buf.putInt(0)
        buf.putInt(meta)
        send(out, buf.array())
    }
}
