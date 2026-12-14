package com.androiddextv

object Mode {
    @Volatile
    var desktop = false

    @Volatile
    var app = "com.android.settings"

    // 0 = 720p, 1 = 1080p, 2 = TV native
    @Volatile
    var quality = 1

    @Volatile
    var fps = 60

    @Volatile
    var tvWidth = 1920

    @Volatile
    var tvHeight = 1080

    fun sizeFor(q: Int): Pair<Int, Int> {
        val aspect = tvHeight.toFloat() / tvWidth.toFloat()
        val w = when (q) {
            0 -> 1280
            1 -> 1920
            else -> tvWidth
        }
        val h = ((w * aspect).toInt() / 2) * 2
        return Pair(w, h)
    }

    fun bitrate(w: Int, h: Int, fps: Int): Int {
        val bits = (w.toLong() * h * fps / 10L).toInt()
        return bits.coerceIn(4_000_000, 30_000_000)
    }

    fun serverArgs(): String {
        val size = sizeFor(quality)
        val w = size.first
        val h = size.second
        val args = StringBuilder()
        args.append(" max_size=").append(maxOf(w, h))
        args.append(" max_fps=").append(fps)
        args.append(" video_bit_rate=").append(bitrate(w, h, fps))
        if (desktop) {
            val dpi = (240f * w / 1920f).toInt().coerceIn(160, 640)
            args.append(" new_display=").append(w).append("x").append(h).append("/").append(dpi)
            args.append(" vd_system_decorations=false")
            args.append(" start_app=").append(app)
        }
        return args.toString()
    }
}
