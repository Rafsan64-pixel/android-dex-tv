package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : Activity() {

    private fun field(hint: String, numbers: Boolean): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.GRAY)
        e.inputType = if (numbers) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
        return e
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(120, 40, 120, 40)

        val title = TextView(this)
        title.text = "Android Dex TV"
        title.textSize = 36f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER

        val ip = field("Phone IP (example 192.168.1.20)", false)
        val connectPort = field("Connect port (main Wireless debugging screen)", true)
        val pairPort = field("Pairing port (from pairing code screen)", true)
        val pairCode = field("Pairing code (6 digits)", true)

        val testButton = Button(this)
        testButton.text = "1. Test connection"
        val pairButton = Button(this)
        pairButton.text = "2. Pair (only needed once)"
        val connectButton = Button(this)
        connectButton.text = "3. Connect and read phone model"
        val pushButton = Button(this)
        pushButton.text = "4. Send scrcpy server to phone"

        val status = TextView(this)
        status.text = "Not tested yet"
        status.textSize = 22f
        status.setTextColor(Color.LTGRAY)
        status.gravity = Gravity.CENTER

        fun show(text: String) {
            runOnUiThread { status.text = text }
        }

        testButton.setOnClickListener {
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
                    show("Connect result: $result\nPhone model: " + model.trim())
                } catch (e: Throwable) {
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

        root.addView(title)
        root.addView(ip)
        root.addView(connectPort)
        root.addView(pairPort)
        root.addView(pairCode)
        root.addView(testButton)
        root.addView(pairButton)
        root.addView(connectButton)
        root.addView(pushButton)
        root.addView(status)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.BLACK)
        scroll.addView(root)
        setContentView(scroll)
    }
}
