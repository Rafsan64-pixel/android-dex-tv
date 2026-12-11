package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket

object Session {
    @Volatile
    var connected = false
}

class MainActivity : Activity() {

    private var streamer: ScreenStreamer? = null
    private var cursorView: CursorView? = null
    private var videoW = 0
    private var videoH = 0
    private var cursorX = 0
    private var cursorY = 0
    private var posX = 0f
    private var posY = 0f
    private var centerDown = false

    private var upHeld = false
    private var downHeld = false
    private var leftHeld = false
    private var rightHeld = false
    private var holdSeconds = 0f
    private var frameRunning = false
    private var lastFrameNanos = 0L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val s = streamer
            val anyHeld = upHeld || downHeld || leftHeld || rightHeld
            if (s == null || !anyHeld || videoW <= 0 || videoH <= 0) {
                frameRunning = false
                return
            }
            val dt = if (lastFrameNanos == 0L) 0.016f
            else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.05f)
            lastFrameNanos = frameTimeNanos
            holdSeconds += dt

            val ramp = minOf(holdSeconds, 1.2f) / 1.2f
            val speed = (500f + ramp * 2300f) * videoW / 1920f

            var dx = 0f
            var dy = 0f
            if (leftHeld) dx -= 1f
            if (rightHeld) dx += 1f
            if (upHeld) dy -= 1f
            if (downHeld) dy += 1f
            if (dx != 0f && dy != 0f) {
                dx *= 0.7071f
                dy *= 0.7071f
            }

            posX = (posX + dx * speed * dt).coerceIn(0f, (videoW - 1).toFloat())
            posY = (posY + dy * speed * dt).coerceIn(0f, (videoH - 1).toFloat())
            cursorX = posX.toInt()
            cursorY = posY.toInt()
            moveCursor()
            if (centerDown) Control.touch(s.controlOut, 2, cursorX, cursorY, videoW, videoH)

            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun startMotion() {
        if (frameRunning) return
        frameRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun moveCursor() {
        val cv = cursorView ?: return
        cv.cx = cursorX
        cv.cy = cursorY
        cv.vw = videoW
        cv.vh = videoH
        cv.invalidate()
    }

    private fun showScreen() {
        centerDown = false
        upHeld = false
        downHeld = false
        leftHeld = false
        rightHeld = false
        holdSeconds = 0f
        cursorX = 0
        cursorY = 0
        posX = 0f
        posY = 0f
        videoW = 0
        videoH = 0

        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.BLACK)

        val surfaceView = AspectSurfaceView(this)
        surfaceView.keepScreenOn = true

        val cursor = CursorView(this, surfaceView)
        cursorView = cursor

        val overlay = TextView(this)
        overlay.setTextColor(Color.WHITE)
        overlay.textSize = 20f
        overlay.setPadding(40, 40, 40, 40)
        overlay.text = "Starting..."

        frame.addView(
            surfaceView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        frame.addView(
            cursor,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        frame.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(frame)

        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                val s = ScreenStreamer(
                    AdbManager.get(this@MainActivity),
                    holder.surface,
                    { text -> runOnUiThread { overlay.text = text } },
                    { runOnUiThread { overlay.visibility = View.GONE } },
                    { w, h ->
                        runOnUiThread {
                            if (videoW == 0 && videoH == 0) {
                                cursorX = w / 2
                                cursorY = h / 2
                                posX = cursorX.toFloat()
                                posY = cursorY.toFloat()
                            }
                            videoW = w
                            videoH = h
                            surfaceView.setVideoSize(w, h)
                            moveCursor()
                        }
                    }
                )
                streamer = s
                s.start()
            }

            override fun surfaceChanged(
                holder: SurfaceHolder, format: Int, width: Int, height: Int
            ) { }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                streamer?.stop()
            }
        })
    }

    private fun forwardable(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.isPrintingKey) return true
        return keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DEL ||
            keyCode == KeyEvent.KEYCODE_FORWARD_DEL ||
            keyCode == KeyEvent.KEYCODE_TAB ||
            keyCode == KeyEvent.KEYCODE_ESCAPE ||
            keyCode == KeyEvent.KEYCODE_SPACE ||
            keyCode == KeyEvent.KEYCODE_MOVE_HOME ||
            keyCode == KeyEvent.KEYCODE_MOVE_END ||
            keyCode == KeyEvent.KEYCODE_PAGE_UP ||
            keyCode == KeyEvent.KEYCODE_PAGE_DOWN
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val s = streamer ?: return super.onKeyDown(keyCode, event)
        val out = s.controlOut

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                upHeld = true
                startMotion()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                downHeld = true
                startMotion()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                leftHeld = true
                startMotion()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                rightHeld = true
                startMotion()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (!centerDown && videoW > 0 && videoH > 0) {
                    centerDown = true
                    Control.touch(out, 0, cursorX, cursorY, videoW, videoH)
                }
                return true
            }
        }

        if (forwardable(keyCode, event)) {
            Control.key(out, 0, keyCode, event?.metaState ?: 0)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val s = streamer ?: return super.onKeyUp(keyCode, event)
        val out = s.controlOut

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> upHeld = false
            KeyEvent.KEYCODE_DPAD_DOWN -> downHeld = false
            KeyEvent.KEYCODE_DPAD_LEFT -> leftHeld = false
            KeyEvent.KEYCODE_DPAD_RIGHT -> rightHeld = false
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (centerDown) {
                    centerDown = false
                    Control.touch(out, 1, cursorX, cursorY, videoW, videoH)
                }
                return true
            }
            else -> {
                if (forwardable(keyCode, event)) {
                    Control.key(out, 1, keyCode, event?.metaState ?: 0)
                    return true
                }
                return super.onKeyUp(keyCode, event)
            }
        }
        if (!upHeld && !downHeld && !leftHeld && !rightHeld) holdSeconds = 0f
        return true
    }

    override fun onBackPressed() {
        if (streamer != null) {
            streamer?.stop()
            streamer = null
            recreate()
        } else {
            super.onBackPressed()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("dex", MODE_PRIVATE)

        // Read the TV's real screen size
        val display = windowManager.defaultDisplay
        if (Build.VERSION.SDK_INT >= 23) {
            val m = display.mode
            Mode.tvWidth = maxOf(m.physicalWidth, m.physicalHeight)
            Mode.tvHeight = minOf(m.physicalWidth, m.physicalHeight)
        } else {
            val dm = DisplayMetrics()
            display.getRealMetrics(dm)
            Mode.tvWidth = maxOf(dm.widthPixels, dm.heightPixels)
            Mode.tvHeight = minOf(dm.widthPixels, dm.heightPixels)
        }
        val tvInfo = "TV ${Mode.tvWidth}x${Mode.tvHeight}   |   ${display.refreshRate.toInt()} Hz"

        Mode.quality = prefs.getInt("quality", 1)
        Mode.fps = prefs.getInt("fps", 60)

        // ---------- widgets ----------
        val title = Ui.text(this, "Android Dex", 40f, Color.WHITE, true)
        val subtitle = Ui.text(this, "Your phone, on the big screen.", 18f, Ui.DIM, false)
        val tvText = Ui.text(this, tvInfo, 14f, Ui.HINT, false)

        val ip = Ui.field(this, "Phone IP address", false)
        val connectPort = Ui.field(this, "Connect port", true)
        val appField = Ui.field(this, "App to open (package name)", false)
        val pairPort = Ui.field(this, "Pairing port", true)
        val pairCode = Ui.field(this, "Pairing code (6 digits)", true)

        ip.setText(prefs.getString("ip", ""))
        connectPort.setText(prefs.getString("port", ""))
        appField.setText(prefs.getString("app", "com.android.settings"))

        val status = Ui.text(
            this,
            if (Session.connected) "Connected. Ready." else "Not connected yet",
            17f, Color.WHITE, false
        )
        status.background = Ui.glass(
            this, 20, Color.argb(40, 255, 255, 255), Color.argb(80, 255, 255, 255), 1.5f
        )
        status.setPadding(Ui.dp(this, 22), Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 16))

        fun show(text: String) {
            runOnUiThread { status.text = text }
        }

        fun saveSettings() {
            prefs.edit()
                .putString("ip", ip.text.toString().trim())
                .putString("port", connectPort.text.toString().trim())
                .putString("app", appField.text.toString().trim())
                .putInt("quality", Mode.quality)
                .putInt("fps", Mode.fps)
                .apply()
        }

        fun qualityLabel(): String {
            val name = when (Mode.quality) {
                0 -> "720p"
                1 -> "1080p"
                else -> "TV native"
            }
            return "Quality: $name"
        }

        fun fpsLabel(): String = "Max FPS: ${Mode.fps}"

        val connectButton = Ui.button(this, "Connect", true)
        val qualityButton = Ui.button(this, qualityLabel(), false)
        val fpsButton = Ui.button(this, fpsLabel(), false)
        val desktopButton = Ui.button(this, "Open desktop", true)
        val mirrorButton = Ui.button(this, "Mirror", false)
        val setupToggle = Ui.button(this, "First-time setup", false)
        val pairButton = Ui.button(this, "Pair", true)
        val testButton = Ui.button(this, "Test", false)
        val sendButton = Ui.button(this, "Send helper", false)

        // ---------- actions ----------
        connectButton.setOnClickListener {
            saveSettings()
            val host = ip.text.toString().trim()
            val p = connectPort.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || p == null) {
                show("Enter your phone's IP address and connect port first")
                return@setOnClickListener
            }
            show("Connecting... allow the prompt on your phone if it appears")
            Thread {
                try {
                    val manager = AdbManager.get(this)
                    manager.connect(host, p)
                    val stream = manager.openStream("shell:getprop ro.product.model")
                    val model = stream.openInputStream().bufferedReader().use { it.readText() }.trim()
                    Session.connected = true
                    show("Connected to $model. Preparing...")
                    val ok = ServerPush.push(this, manager) { }
                    if (ok) {
                        show("Ready: $model")
                    } else {
                        show("Connected to $model, but the helper did not send. Press Connect again.")
                    }
                } catch (e: Throwable) {
                    Session.connected = false
                    show("Could not connect: $e")
                }
            }.start()
        }

        qualityButton.setOnClickListener {
            Mode.quality = (Mode.quality + 1) % 3
            qualityButton.text = qualityLabel()
            saveSettings()
        }

        fpsButton.setOnClickListener {
            Mode.fps = when (Mode.fps) {
                30 -> 60
                60 -> 120
                else -> 30
            }
            fpsButton.text = fpsLabel()
            saveSettings()
        }

        desktopButton.setOnClickListener {
            if (!Session.connected) {
                show("Press Connect first")
                return@setOnClickListener
            }
            val app = appField.text.toString().trim().ifEmpty { "com.android.settings" }
            if (!Regex("[A-Za-z0-9._]+").matches(app)) {
                show("App name can only have letters, numbers, dots and underscores")
                return@setOnClickListener
            }
            saveSettings()
            Mode.app = app
            Mode.desktop = true
            showScreen()
        }

        mirrorButton.setOnClickListener {
            if (!Session.connected) {
                show("Press Connect first")
                return@setOnClickListener
            }
            Mode.desktop = false
            showScreen()
        }

        pairButton.setOnClickListener {
            val host = ip.text.toString().trim()
            val p = pairPort.text.toString().trim().toIntOrNull()
            val code = pairCode.text.toString().trim()
            if (host.isEmpty() || p == null || code.isEmpty()) {
                show("Enter the IP, pairing port and pairing code first")
                return@setOnClickListener
            }
            show("Pairing... keep the pairing screen open on your phone")
            Thread {
                try {
                    val result: Any? = AdbManager.get(this).pair(host, p, code)
                    show("Pair result: $result")
                } catch (e: Throwable) {
                    show("Pair failed: $e")
                }
            }.start()
        }

        testButton.setOnClickListener {
            saveSettings()
            val host = ip.text.toString().trim()
            val p = connectPort.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || p == null) {
                show("Enter the IP address and connect port first")
                return@setOnClickListener
            }
            show("Testing...")
            Thread {
                try {
                    Socket().use { it.connect(InetSocketAddress(host, p), 3000) }
                    show("Phone reachable")
                } catch (e: Exception) {
                    show("Not reachable: " + e.message)
                }
            }.start()
        }

        sendButton.setOnClickListener {
            if (!Session.connected) {
                show("Press Connect first")
                return@setOnClickListener
            }
            show("Sending helper...")
            Thread {
                try {
                    val ok = ServerPush.push(this, AdbManager.get(this)) { }
                    show(if (ok) "Helper sent and verified" else "Helper did not match. Try again.")
                } catch (e: Throwable) {
                    show("Send failed: $e")
                }
            }.start()
        }

        // ---------- layout ----------
        val phoneCard = Ui.card(this)
        phoneCard.addView(Ui.section(this, "PHONE"))
        phoneCard.addView(ip, Ui.lp(this, Ui.MATCH, Ui.WRAP, 12))
        phoneCard.addView(connectPort, Ui.lp(this, Ui.MATCH, Ui.WRAP, 10))
        phoneCard.addView(connectButton, Ui.lp(this, Ui.MATCH, Ui.WRAP, 16))

        val desktopCard = Ui.card(this)
        desktopCard.addView(Ui.section(this, "DESKTOP"))
        desktopCard.addView(appField, Ui.lp(this, Ui.MATCH, Ui.WRAP, 12))

        val settingsRow = LinearLayout(this)
        settingsRow.orientation = LinearLayout.HORIZONTAL
        settingsRow.addView(qualityButton, Ui.lp(this, 0, Ui.WRAP, 0, 0, 1f))
        settingsRow.addView(fpsButton, Ui.lp(this, 0, Ui.WRAP, 0, 12, 1f))
        desktopCard.addView(settingsRow, Ui.lp(this, Ui.MATCH, Ui.WRAP, 10))

        val actionRow = LinearLayout(this)
        actionRow.orientation = LinearLayout.HORIZONTAL
        actionRow.addView(desktopButton, Ui.lp(this, 0, Ui.WRAP, 0, 0, 1f))
        actionRow.addView(mirrorButton, Ui.lp(this, 0, Ui.WRAP, 0, 12, 1f))
        desktopCard.addView(actionRow, Ui.lp(this, Ui.MATCH, Ui.WRAP, 16))

        val cards = LinearLayout(this)
        cards.orientation = LinearLayout.HORIZONTAL
        cards.addView(phoneCard, Ui.lp(this, 0, Ui.WRAP, 0, 0, 1f))
        cards.addView(desktopCard, Ui.lp(this, 0, Ui.WRAP, 0, 20, 1f))

        val setupCard = Ui.card(this)
        setupCard.visibility = View.GONE
        setupCard.addView(Ui.section(this, "FIRST-TIME SETUP"))
        setupCard.addView(pairPort, Ui.lp(this, Ui.MATCH, Ui.WRAP, 12))
        setupCard.addView(pairCode, Ui.lp(this, Ui.MATCH, Ui.WRAP, 10))
        val setupRow = LinearLayout(this)
        setupRow.orientation = LinearLayout.HORIZONTAL
        setupRow.addView(pairButton, Ui.lp(this, 0, Ui.WRAP, 0, 0, 1f))
        setupRow.addView(testButton, Ui.lp(this, 0, Ui.WRAP, 0, 12, 1f))
        setupRow.addView(sendButton, Ui.lp(this, 0, Ui.WRAP, 0, 12, 1f))
        setupCard.addView(setupRow, Ui.lp(this, Ui.MATCH, Ui.WRAP, 16))

        setupToggle.setOnClickListener {
            setupCard.visibility =
                if (setupCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(
            Ui.dp(this, 56), Ui.dp(this, 34), Ui.dp(this, 56), Ui.dp(this, 40)
        )
        column.addView(title)
        column.addView(subtitle, Ui.lp(this, Ui.WRAP, Ui.WRAP, 2))
        column.addView(tvText, Ui.lp(this, Ui.WRAP, Ui.WRAP, 4))
        column.addView(cards, Ui.lp(this, Ui.MATCH, Ui.WRAP, 22))
        column.addView(status, Ui.lp(this, Ui.MATCH, Ui.WRAP, 18))
        column.addView(setupToggle, Ui.lp(this, Ui.WRAP, Ui.WRAP, 18))
        column.addView(setupCard, Ui.lp(this, Ui.MATCH, Ui.WRAP, 14))

        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(column)

        val page = Ui.backdrop(this)
        page.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(page)

        connectButton.requestFocus()
    }
}
