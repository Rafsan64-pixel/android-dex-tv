package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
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

    private fun dp(a: Activity, v: Int): Int =
        (v * a.resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(
        a: Activity, radiusDp: Int, fill: Int, stroke: Int, strokeDp: Float
    ): GradientDrawable {
        val d = GradientDrawable()
        d.setShape(GradientDrawable.RECTANGLE)
        d.setCornerRadius(dp(a, radiusDp).toFloat())
        d.setColor(fill)
        if (strokeDp > 0f) {
            d.setStroke(maxOf(1, (strokeDp * a.resources.displayMetrics.density).toInt()), stroke)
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

    private fun orb(a: Activity, rgb: Int, sizeDp: Int): View {
        val v = View(a)
        val d = GradientDrawable()
        d.setShape(GradientDrawable.OVAL)
        d.setGradientType(GradientDrawable.RADIAL_GRADIENT)
        d.setGradientRadius(dp(a, sizeDp / 2).toFloat())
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
        a: Activity, kind: Int, sizeDp: Int, iconDp: Int, radiusDp: Int,
        bright: Boolean, onClick: () -> Unit
    ): FrameLayout {
        val t = FrameLayout(a)
        val normal = if (bright) {
            rounded(a, radiusDp, Color.WHITE, Color.TRANSPARENT, 0f)
        } else {
            rounded(a, radiusDp, Color.argb(42, 255, 255, 255), Color.argb(95, 255, 255, 255), 1.5f)
        }
        val ring = if (bright) Color.parseColor("#FFD166") else Color.WHITE
        val focused = rounded(
            a, radiusDp,
            if (bright) Color.WHITE else Color.argb(105, 255, 255, 255),
            ring, 3.5f
        )
        t.background = states(normal, focused)
        t.isFocusable = true
        t.isClickable = true
        if (Build.VERSION.SDK_INT >= 26) t.setDefaultFocusHighlightEnabled(false)
        t.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.08f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(140).start()
        }
        t.setOnClickListener { onClick() }
        val icon = IconView(a, kind, if (bright) Color.parseColor("#5B21B6") else Color.WHITE)
        t.addView(icon, FrameLayout.LayoutParams(dp(a, iconDp), dp(a, iconDp), Gravity.CENTER))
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

        val big = dp(a, 640)
        val o1 = FrameLayout.LayoutParams(big, big, Gravity.TOP or Gravity.END)
        o1.topMargin = -dp(a, 220)
        o1.rightMargin = -dp(a, 200)
        root.addView(orb(a, Color.parseColor("#FF7AC6"), 640), o1)

        val mid = dp(a, 560)
        val o2 = FrameLayout.LayoutParams(mid, mid, Gravity.BOTTOM or Gravity.START)
        o2.bottomMargin = -dp(a, 240)
        o2.leftMargin = -dp(a, 180)
        root.addView(orb(a, Color.parseColor("#FBBF24"), 560), o2)

        // hint in the middle
        val hint = TextView(a)
        hint.text = "Choose an app to open"
        hint.textSize = 24f
        hint.setTextColor(Color.argb(170, 255, 255, 255))
        hint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        root.addView(hint, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        // desktop icons
        val column = LinearLayout(a)
        column.orientation = LinearLayout.VERTICAL
        var firstTile: View? = null
        for (p in pins) {
            val item = LinearLayout(a)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER_HORIZONTAL

            val t = tile(a, p.kind, 84, 42, 24, false) { onLaunch(p.pkg) }
            if (firstTile == null) firstTile = t

            val label = TextView(a)
            label.text = p.name
            label.textSize = 17f
            label.setTextColor(Color.WHITE)
            label.gravity = Gravity.CENTER
            label.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

            item.addView(t, LinearLayout.LayoutParams(dp(a, 84), dp(a, 84)))
            val labelParams = LinearLayout.LayoutParams(WRAP, WRAP)
            labelParams.topMargin = dp(a, 10)
            item.addView(label, labelParams)

            val itemParams = LinearLayout.LayoutParams(dp(a, 112), WRAP)
            itemParams.bottomMargin = dp(a, 28)
            column.addView(item, itemParams)
        }
        val columnParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        columnParams.leftMargin = dp(a, 72)
        columnParams.topMargin = dp(a, 56)
        root.addView(column, columnParams)

        // taskbar
        val bar = LinearLayout(a)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = rounded(a, 32, Color.argb(46, 255, 255, 255), Color.argb(96, 255, 255, 255), 1.5f)
        bar.setPadding(dp(a, 22), 0, dp(a, 22), 0)

        val start = tile(a, 4, 60, 30, 18, true) { onStart() }
        bar.addView(start, LinearLayout.LayoutParams(dp(a, 60), dp(a, 60)))

        val d1 = LinearLayout.LayoutParams(dp(a, 2), dp(a, 40))
        d1.leftMargin = dp(a, 18)
        d1.rightMargin = dp(a, 18)
        bar.addView(divider(a), d1)

        for (p in pins) {
            val t = tile(a, p.kind, 60, 30, 18, false) { onLaunch(p.pkg) }
            val tp = LinearLayout.LayoutParams(dp(a, 60), dp(a, 60))
            tp.rightMargin = dp(a, 14)
            bar.addView(t, tp)
        }

        bar.addView(View(a), LinearLayout.LayoutParams(dp(a, 36), 1))

        val dot = View(a)
        val dotShape = GradientDrawable()
        dotShape.setShape(GradientDrawable.OVAL)
        dotShape.setColor(
            if (Session.connected) Color.parseColor("#4ADE80") else Color.parseColor("#FF6B8A")
        )
        dot.background = dotShape
        val dotParams = LinearLayout.LayoutParams(dp(a, 14), dp(a, 14))
        dotParams.rightMargin = dp(a, 10)
        bar.addView(dot, dotParams)

        val status = TextView(a)
        status.text = if (Session.connected) "Phone connected" else "Not connected"
        status.textSize = 17f
        status.setTextColor(Color.WHITE)
        status.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        bar.addView(status)

        val d2 = LinearLayout.LayoutParams(dp(a, 2), dp(a, 40))
        d2.leftMargin = dp(a, 18)
        d2.rightMargin = dp(a, 18)
        bar.addView(divider(a), d2)

        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val clock = TextView(a)
        clock.text = fmt.format(Date())
        clock.textSize = 22f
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
            WRAP, dp(a, 92), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        barParams.bottomMargin = dp(a, 36)
        root.addView(bar, barParams)

        val f = firstTile
        f?.post { f.requestFocus() }
        return root
    }
}
