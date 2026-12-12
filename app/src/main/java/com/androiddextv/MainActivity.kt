package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : Activity() {

    private var streamer: ScreenStreamer? = null
    private var cursorView: CursorView? = null
    private var inShell = false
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
            val speed = (260f + ramp * 1000f) * videoW / 1920f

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

    private fun field(hint: String, numbers: Boolean): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.GRAY)
        e.inputType = if (numbers) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
        return e
    }

    private fun moveCursor() {
        val cv = cursorView ?: return
        cv.cx = cursorX
        cv.cy = cursorY
        cv.vw = videoW
        cv.vh = videoH
        cv.invalidate()
    }

    private fun showDesktop() {
        inShell = true
        val prefs = getSharedPreferences("dex", MODE_PRIVATE)
        val custom = prefs.getString("app", "com.android.settings") ?: "com.android.settings"
        val wanted = listOf(
            Pin("Chrome", "com.android.chrome", 0),
            Pin("YouTube", "com.google.android.youtube", 1),
            Pin("Files", "com.google.android.documentsui", 2),
            Pin("Settings", "com.android.settings", 3),
            Pin("Other", custom, 5)
        )
        Thread {
            var listing: String? = null
            if (Session.connected) {
                try {
                    val s = AdbManager.get(this).openStream("shell:pm list packages")
                    listing = s.openInputStream().bufferedReader().use { it.readText() }
                    try { s.close() } catch (e: Exception) { }
                } catch (e: Throwable) { }
            }
            val text = listing
            var pins = wanted
            if (text != null && text.contains("package:")) {
                val installed = text.lines().map { it.trim().removePrefix("package:") }.toSet()
                val filtered = wanted.filter { installed.contains(it.pkg) }
                if (filtered.isNotEmpty()) pins = filtered
            }
            runOnUiThread {
                if (!inShell) return@runOnUiThread
                setContentView(
                    DesktopShell.build(
                        this,
                        pins,
                        { pkg ->
                            if (Regex("[A-Za-z0-9._]+").matches(pkg)) {
                                Mode.app = pkg
                                Mode.desktop = true
                                showScreen()
                            }
                        },
                        {
                            inShell = false
                            recreate()
                        }
                    )
                )
            }
        }.start()
    }

    private fun showDesktopOld() {
        inShell = true
        val prefs = getSharedPreferences("dex", MODE_PRIVATE)
        val custom = prefs.getString("app", "com.android.settings") ?: "com.android.settings"
        val pins = listOf(
            Pin("Chrome", "com.android.chrome", 0),
            Pin("YouTube", "com.google.android.youtube", 1),
            Pin("Files", "com.google.android.documentsui", 2),
            Pin("Settings", "com.android.settings", 3),
            Pin("Other", custom, 5)
        )
        setContentView(
            DesktopShell.build(
                this,
                pins,
                { pkg ->
                    if (Regex("[A-Za-z0-9._]+").matches(pkg)) {
                        Mode.app = pkg
                        Mode.desktop = true
                        showScreen()
                    }
                },
                {
                    inShell = false
                    recreate()
                }
            )
        )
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
            if (inShell) showDesktop() else recreate()
        } else if (inShell) {
            inShell = false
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
        var tvInfo = ""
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
        tvInfo = "TV screen: ${Mode.tvWidth}x${Mode.tvHeight} at ${display.refreshRate.toInt()} Hz"

        Mode.quality = prefs.getInt("quality", 1)
        Mode.fps = prefs.getInt("fps", 60)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(120, 40, 120, 40)

        val title = TextView(this)
        title.text = "Android Dex TV"
        title.textSize = 36f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER

        val tvText = TextView(this)
        tvText.text = tvInfo
        tvText.textSize = 18f
        tvText.setTextColor(Color.GRAY)
        tvText.gravity = Gravity.CENTER

        val ip = field("Phone IP (example 192.168.1.20)", false)
        val connectPort = field("Connect port (main Wireless debugging screen)", true)
        val appField = field("App for desktop screen (package name)", false)
        val pairPort = field("Pairing port (from pairing code screen)", true)
        val pairCode = field("Pairing code (6 digits)", true)

        ip.setText(prefs.getString("ip", ""))
        connectPort.setText(prefs.getString("port", ""))
        appField.setText(prefs.getString("app", "com.android.settings"))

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
            val size = Mode.sizeFor(Mode.quality)
            val name = when (Mode.quality) {
                0 -> "720p"
                1 -> "1080p"
                else -> "TV native"
            }
            return "Quality: $name (${size.first}x${size.second}) - press to change"
        }

        val qualityButton = Button(this)
        qualityButton.text = qualityLabel()
        qualityButton.setOnClickListener {
            Mode.quality = (Mode.quality + 1) % 3
            qualityButton.text = qualityLabel()
            saveSettings()
        }

        val fpsButton = Button(this)
        fpsButton.text = "Max FPS: ${Mode.fps} - press to change"
        fpsButton.setOnClickListener {
            Mode.fps = when (Mode.fps) {
                30 -> 60
                60 -> 120
                else -> 30
            }
            fpsButton.text = "Max FPS: ${Mode.fps} - press to change"
            saveSettings()
        }

        val testButton = Button(this)
        testButton.text = "1. Test connection"
        val pairButton = Button(this)
        pairButton.text = "2. Pair (only needed once)"
        val connectButton = Button(this)
        connectButton.text = "3. Connect and read phone model"
        val pushButton = Button(this)
        pushButton.text = "4. Send scrcpy server to phone"
        val screenButton = Button(this)
        screenButton.text = "5. Mirror phone screen (Back exits)"
        val desktopButton = Button(this)
        desktopButton.text = "6. DESKTOP screen on TV (Back exits)"

        val status = TextView(this)
        status.text = "Not tested yet"
        status.textSize = 22f
        status.setTextColor(Color.LTGRAY)
        status.gravity = Gravity.CENTER

        fun show(text: String) {
            runOnUiThread { status.text = text }
        }

        testButton.setOnClickListener {
            saveSettings()
            val host = ip.text.toString().trim()
            val p = connectPort.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || p == null) {
                show("Enter the IP and connect port first")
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

        pairButton.setOnClickListener {
            val host = ip.text.toString().trim()
            val p = pairPort.text.toString().trim().toIntOrNull()
            val code = pairCode.text.toString().trim()
            if (host.isEmpty() || p == null || code.isEmpty()) {
                show("Enter IP, pairing port and pairing code first")
                return@setOnClickListener
            }
            show("Pairing... keep the pairing screen open on the phone")
            Thread {
                try {
                    val result: Any? = AdbManager.get(this).pair(host, p, code)
                    show("Pair result: $result")
                } catch (e: Throwable) {
                    show("Pair failed: " + e)
                }
            }.start()
        }

        connectButton.setOnClickListener {
            saveSettings()
            val host = ip.text.toString().trim()
            val p = connectPort.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || p == null) {
                show("Enter the IP and connect port first")
                return@setOnClickListener
            }
            show("Connecting... allow the prompt on the phone if it appears")
            Thread {
                try {
                    val manager = AdbManager.get(this)
                    val result: Any? = manager.connect(host, p)
                    val stream = manager.openStream("shell:getprop ro.product.model")
                    val model = stream.openInputStream().bufferedReader().use { it.readText() }
                    Session.connected = true
                    show("Connect result: $result\nPhone model: " + model.trim())
                } catch (e: Throwable) {
                    Session.connected = false
                    show("Connect failed: " + e)
                }
            }.start()
        }

        pushButton.setOnClickListener {
            show("Working... (do step 3 first)")
            Thread {
                try {
                    val ok = ServerPush.push(this, AdbManager.get(this)) { show(it) }
                    if (ok) {
                        show("Server file is on the phone and the checksum matches")
                    } else {
                        show("Server file did not match. Try again.")
                    }
                } catch (e: Throwable) {
                    show("Send failed: " + e)
                }
            }.start()
        }

        screenButton.setOnClickListener {
            inShell = false
            Mode.desktop = false
            showScreen()
        }

        desktopButton.setOnClickListener {
            val app = appField.text.toString().trim().ifEmpty { "com.android.settings" }
            if (!Regex("[A-Za-z0-9._]+").matches(app)) {
                show("Package name can only have letters, numbers, dots and underscores")
                return@setOnClickListener
            }
            saveSettings()
            Mode.app = app
            Mode.desktop = true
            showDesktop()
        }

        // Make Down/Up follow the same order you see on screen
        val chain = listOf<View>(
            ip, connectPort, appField, qualityButton, fpsButton,
            pairPort, pairCode, testButton, pairButton, connectButton,
            pushButton, screenButton, desktopButton
        )
        for (v in chain) v.id = View.generateViewId()
        for (i in chain.indices) {
            if (i > 0) chain[i].nextFocusUpId = chain[i - 1].id
            if (i < chain.size - 1) chain[i].nextFocusDownId = chain[i + 1].id
        }

        root.addView(title)
        root.addView(tvText)
        root.addView(ip)
        root.addView(connectPort)
        root.addView(appField)
        root.addView(qualityButton)
        root.addView(fpsButton)
        root.addView(pairPort)
        root.addView(pairCode)
        root.addView(testButton)
        root.addView(pairButton)
        root.addView(connectButton)
        root.addView(pushButton)
        root.addView(screenButton)
        root.addView(desktopButton)
        root.addView(status)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.BLACK)
        scroll.addView(root)
        setContentView(scroll)
    }
}
