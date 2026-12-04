package com.androiddextv

import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors

object Control {
    private val executor = Executors.newSingleThreadExecutor()

    private fun message(action: Int, x: Int, y: Int, w: Int, h: Int): ByteArray {
        val buf = ByteBuffer.allocate(32)
        buf.put(2)                          // inject touch event
        buf.put(action.toByte())            // 0 down, 1 up, 2 move
        buf.putLong(0L)                     // pointer id
        buf.putInt(x)
        buf.putInt(y)
        buf.putShort(w.toShort())
        buf.putShort(h.toShort())
        buf.putShort(if (action == 1) 0 else (-1).toShort())  // pressure
        buf.putInt(0)                       // action button
        buf.putInt(if (action == 1) 0 else 1)                 // buttons
        return buf.array()
    }

    fun tap(out: OutputStream?, x: Int, y: Int, w: Int, h: Int) {
        if (out == null || w <= 0 || h <= 0) return
        executor.execute {
            try {
                out.write(message(0, x, y, w, h))
                out.flush()
                Thread.sleep(60)
                out.write(message(1, x, y, w, h))
                out.flush()
            } catch (e: Exception) { }
        }
    }
}
