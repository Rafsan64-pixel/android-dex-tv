package com.androiddextv

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    val DARK_TEXT = Color.parseColor("#3B0F8C")
    val DIM = Color.argb(190, 255, 255, 255)
    val HINT = Color.argb(120, 255, 255, 255)
    val GOLD = Color.parseColor("#FFD166")

    fun dp(ctx: Context, v: Int): Int =
        (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun glass(ctx: Context, radiusDp: Int, fill: Int, stroke: Int, strokeDp: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setShape(GradientDrawable.RECTANGLE)
        d.setCornerRadius(dp(ctx, radiusDp).toFloat())
        d.setColor(fill)
        d.setStroke(maxOf(1, (strokeDp * ctx.resources.displayMetrics.density).toInt()), stroke)
        return d
    }

    private fun states(normal: GradientDrawable, focused: GradientDrawable): StateListDrawable {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), focused)
        s.addState(intArrayOf(android.R.attr.state_pressed), focused)
        s.addState(intArrayOf(), normal)
        return s
    }

    private fun focusPop(v: View) {
        v.setOnFocusChangeListener { view, hasFocus ->
            val scale = if (hasFocus) 1.05f else 1f
            view.animate().scaleX(scale).scaleY(scale).setDuration(140).start()
        }
        if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false)
    }

    fun lp(
        ctx: Context, w: Int, h: Int,
        top: Int = 0, left: Int = 0, weight: Float = 0f
    ): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = dp(ctx, top)
        p.leftMargin = dp(ctx, left)
        return p
    }

    fun text(ctx: Context, s: String, sizeSp: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(ctx)
        t.text = s
        t.textSize = sizeSp
        t.setTextColor(color)
        t.typeface = Typeface.create(
            if (bold) "sans-serif-medium" else "sans-serif",
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
        return t
    }

    fun section(ctx: Context, s: String): TextView {
        val t = text(ctx, s, 13f, DIM, true)
        t.letterSpacing = 0.14f
        return t
    }

    fun card(ctx: Context): LinearLayout {
        val c = LinearLayout(ctx)
        c.orientation = LinearLayout.VERTICAL
        c.background = glass(ctx, 28, Color.argb(34, 255, 255, 255), Color.argb(75, 255, 255, 255), 1.5f)
        c.setPadding(dp(ctx, 26), dp(ctx, 22), dp(ctx, 26), dp(ctx, 26))
        return c
    }

    fun button(ctx: Context, label: String, primary: Boolean): Button {
        val b = Button(ctx)
        b.text = label
        b.setAllCaps(false)
        b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        b.textSize = 17f
        b.minHeight = 0
        b.minimumHeight = 0
        b.minWidth = 0
        b.minimumWidth = 0
        b.stateListAnimator = null
        b.elevation = 0f
        b.setPadding(dp(ctx, 22), dp(ctx, 14), dp(ctx, 22), dp(ctx, 14))
        b.gravity = Gravity.CENTER
        if (primary) {
            b.setTextColor(DARK_TEXT)
            b.background = states(
                glass(ctx, 18, Color.argb(242, 255, 255, 255), Color.argb(0, 255, 255, 255), 1f),
                glass(ctx, 18, Color.WHITE, GOLD, 3.5f)
            )
        } else {
            b.setTextColor(Color.WHITE)
            b.background = states(
                glass(ctx, 18, Color.argb(42, 255, 255, 255), Color.argb(95, 255, 255, 255), 1.5f),
                glass(ctx, 18, Color.argb(105, 255, 255, 255), Color.WHITE, 3f)
            )
        }
        focusPop(b)
        return b
    }

    fun field(ctx: Context, hint: String, numbers: Boolean): EditText {
        val e = EditText(ctx)
        e.hint = hint
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(HINT)
        e.textSize = 17f
        e.setSingleLine(true)
        e.inputType = if (numbers) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
        e.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 14))
        e.background = states(
            glass(ctx, 16, Color.argb(34, 255, 255, 255), Color.argb(80, 255, 255, 255), 1.5f),
            glass(ctx, 16, Color.argb(75, 255, 255, 255), Color.WHITE, 3f)
        )
        e.highlightColor = Color.argb(90, 255, 255, 255)
        focusPop(e)
        return e
    }

    private fun orb(ctx: Context, rgb: Int, sizeDp: Int): View {
        val v = View(ctx)
        val d = GradientDrawable()
        d.setShape(GradientDrawable.OVAL)
        d.setGradientType(GradientDrawable.RADIAL_GRADIENT)
        d.setGradientRadius(dp(ctx, sizeDp / 2).toFloat())
        d.setColors(
            intArrayOf(
                Color.argb(170, Color.red(rgb), Color.green(rgb), Color.blue(rgb)),
                Color.argb(0, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
            )
        )
        v.background = d
        return v
    }

    fun backdrop(ctx: Context): FrameLayout {
        val f = FrameLayout(ctx)
        f.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#160A45"),
                Color.parseColor("#5B21B6"),
                Color.parseColor("#BE185D")
            )
        )
        val big = dp(ctx, 640)
        val p1 = FrameLayout.LayoutParams(big, big, Gravity.TOP or Gravity.END)
        p1.topMargin = -dp(ctx, 220)
        p1.rightMargin = -dp(ctx, 200)
        f.addView(orb(ctx, Color.parseColor("#FF7AC6"), 640), p1)

        val mid = dp(ctx, 560)
        val p2 = FrameLayout.LayoutParams(mid, mid, Gravity.BOTTOM or Gravity.START)
        p2.bottomMargin = -dp(ctx, 240)
        p2.leftMargin = -dp(ctx, 180)
        f.addView(orb(ctx, Color.parseColor("#FBBF24"), 560), p2)
        return f
    }
}
