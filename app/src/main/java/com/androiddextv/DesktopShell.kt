package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Session {
    @Volatile
    var connected = false
}

class Pin(val name: String, val pkg: String, val kind: Int)

object DesktopShell {

    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    // Everything is sized relative to a 1080-pixel-tall screen
    private fun scale(a: Activity): Float {
        val m = a.resources.displayMetrics
        return minOf(m.widthPixels, m.heightPixels) / 1080f
    }

    private fun u(a: Activity, v: Int): Int = maxOf(1, (v * scale(a)).toInt())

    private fun textPx(t: TextView, a: Activity, size: Int) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale(a))
    }

    private fun rounded(
        a: Activity, radius: Int, fill: Int, stroke: Int, strokeSize: Float
    ): GradientDrawable {
        val d = GradientDrawable()
        d.setShape(GradientDrawable.RECTANGLE)
        d.setCornerRadius(u(a, radius).toFloat())
        d.setColor(fill)
        if (strokeSize > 0f) {
            d.setStroke(maxOf(1, (strokeSize * scale(a)).toInt()), stroke)
        }
        return d
    }

    private fun states(normal: GradientDrawable, focused: GradientDrawable): StateListDrawable {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), focused)
        s.addState(intArrayOf(android.R.attr.state_pressed), focused)
        s.addState(intArrayOf(), normal)
        return s
    }

    private fun orb(a: Activity, rgb: Int, size: Int): View {
        val v = View(a)
        val d = GradientDrawable()
        d.setShape(GradientDrawable.OVAL)
        d.setGradientType(GradientDrawable.RADIAL_GRADIENT)
        d.setGradientRadius(u(a, size / 2).toFloat())
        d.setColors(
            intArrayOf(
                Color.argb(150, Color.red(rgb), Color.green(rgb), Color.blue(rgb)),
                Color.argb(0, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
            )
        )
        v.background = d
        return v
    }

    private fun tile(
        a: Activity, kind: Int, icon: Int, radius: Int,
        bright: Boolean, onClick: () -> Unit
    ): FrameLayout {
        val t = FrameLayout(a)
        val normal = if (bright) {
            rounded(a, radius, Color.WHITE, Color.TRANSPARENT, 0f)
        } else {
            rounded(a, radius, Color.argb(42, 255, 255, 255), Color.argb(95, 255, 255, 255), 1.5f)
        }
        val ring = if (bright) Color.parseColor("#FFD166") else Color.WHITE
        val focused = rounded(
            a, radius,
            if (bright) Color.WHITE else Color.argb(105, 255, 255, 255),
            ring, 2.5f
        )
        t.background = states(normal, focused)
        t.isFocusable = true
        t.isClickable = true
        if (Build.VERSION.SDK_INT >= 26) t.setDefaultFocusHighlightEnabled(false)
        t.setOnFocusChangeListener { v, hasFocus ->
            val s = if (hasFocus) 1.08f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(140).start()
        }
        t.setOnClickListener { onClick() }
        val iconView = IconView(a, kind, if (bright) Color.parseColor("#5B21B6") else Color.WHITE)
        t.addView(iconView, FrameLayout.LayoutParams(u(a, icon), u(a, icon), Gravity.CENTER))
        return t
    }

    private fun divider(a: Activity): View {
        val v = View(a)
        v.setBackgroundColor(Color.argb(77, 255, 255, 255))
        return v
    }

    fun build(
        a: Activity,
        pins: List<Pin>,
        onLaunch: (String) -> Unit,
        onStart: () -> Unit
    ): View {
        val root = FrameLayout(a)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#160A45"),
                Color.parseColor("#5B21B6"),
                Color.parseColor("#BE185D")
            )
        )

        val big = u(a, 560)
        val o1 = FrameLayout.LayoutParams(big, big, Gravity.TOP or Gravity.END)
        o1.topMargin = -u(a, 200)
        o1.rightMargin = -u(a, 180)
        root.addView(orb(a, Color.parseColor("#FF7AC6"), 560), o1)

        val mid = u(a, 480)
        val o2 = FrameLayout.LayoutParams(mid, mid, Gravity.BOTTOM or Gravity.START)
        o2.bottomMargin = -u(a, 200)
        o2.leftMargin = -u(a, 150)
        root.addView(orb(a, Color.parseColor("#FBBF24"), 480), o2)

        val hint = TextView(a)
        hint.text = "Choose an app to open"
        textPx(hint, a, 18)
        hint.setTextColor(Color.argb(150, 255, 255, 255))
        hint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        root.addView(hint, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        val launch: (Pin) -> Unit = { p ->
            Toast.makeText(a, "Opening " + p.name + "...", Toast.LENGTH_SHORT).show()
            onLaunch(p.pkg)
        }

        // desktop icons
        val column = LinearLayout(a)
        column.orientation = LinearLayout.VERTICAL
        var firstTile: View? = null
        for (p in pins) {
            val item = LinearLayout(a)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER_HORIZONTAL

            val t = tile(a, p.kind, 28, 16, false) { launch(p) }
            if (firstTile == null) firstTile = t

            val label = TextView(a)
            label.text = p.name
            textPx(label, a, 13)
            label.setTextColor(Color.WHITE)
            label.gravity = Gravity.CENTER
            label.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

            item.addView(t, LinearLayout.LayoutParams(u(a, 56), u(a, 56)))
            val labelParams = LinearLayout.LayoutParams(WRAP, WRAP)
            labelParams.topMargin = u(a, 6)
            item.addView(label, labelParams)

            val itemParams = LinearLayout.LayoutParams(u(a, 84), WRAP)
            itemParams.bottomMargin = u(a, 18)
            column.addView(item, itemParams)
        }
        val columnParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        columnParams.leftMargin = u(a, 48)
        columnParams.topMargin = u(a, 40)
        root.addView(column, columnParams)

        // taskbar
        val bar = LinearLayout(a)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = rounded(a, 20, Color.argb(46, 255, 255, 255), Color.argb(96, 255, 255, 255), 1.2f)
        bar.setPadding(u(a, 14), 0, u(a, 14), 0)

        val start = tile(a, 4, 20, 12, true) { onStart() }
        bar.addView(start, LinearLayout.LayoutParams(u(a, 38), u(a, 38)))

        val d1 = LinearLayout.LayoutParams(u(a, 2), u(a, 24))
        d1.leftMargin = u(a, 10)
        d1.rightMargin = u(a, 10)
        bar.addView(divider(a), d1)

        for (p in pins) {
            val t = tile(a, p.kind, 20, 12, false) { launch(p) }
            val tp = LinearLayout.LayoutParams(u(a, 38), u(a, 38))
            tp.rightMargin = u(a, 8)
            bar.addView(t, tp)
        }

        bar.addView(View(a), LinearLayout.LayoutParams(u(a, 24), 1))

        val dot = View(a)
        val dotShape = GradientDrawable()
        dotShape.setShape(GradientDrawable.OVAL)
        dotShape.setColor(
            if (Session.connected) Color.parseColor("#4ADE80") else Color.parseColor("#FF6B8A")
        )
        dot.background = dotShape
        val dotParams = LinearLayout.LayoutParams(u(a, 9), u(a, 9))
        dotParams.rightMargin = u(a, 7)
        bar.addView(dot, dotParams)

        val status = TextView(a)
        status.text = if (Session.connected) "Phone connected" else "Not connected"
        textPx(status, a, 13)
        status.setTextColor(Color.WHITE)
        status.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        bar.addView(status)

        val d2 = LinearLayout.LayoutParams(u(a, 2), u(a, 24))
        d2.leftMargin = u(a, 10)
        d2.rightMargin = u(a, 10)
        bar.addView(divider(a), d2)

        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val clock = TextView(a)
        clock.text = fmt.format(Date())
        textPx(clock, a, 15)
        clock.setTextColor(Color.WHITE)
        clock.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        bar.addView(clock)
        clock.postDelayed(object : Runnable {
            override fun run() {
                if (clock.isAttachedToWindow) {
                    clock.text = fmt.format(Date())
                    clock.postDelayed(this, 15000)
                }
            }
        }, 15000)

        val barParams = FrameLayout.LayoutParams(
            WRAP, u(a, 52), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        barParams.bottomMargin = u(a, 22)
        root.addView(bar, barParams)

        val f = firstTile
        f?.post { f.requestFocus() }
        return root
    }
}
