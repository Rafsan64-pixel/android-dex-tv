package com.androiddextv

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setBackgroundColor(Color.BLACK)
        root.setPadding(120, 60, 120, 60)

        val title = TextView(this)
        title.text = "Android Dex TV"
        title.textSize = 40f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER

        val ip = EditText(this)
        ip.hint = "Phone IP (example 192.168.1.20)"
        ip.setTextColor(Color.WHITE)
        ip.setHintTextColor(Color.GRAY)
        ip.inputType = InputType.TYPE_CLASS_TEXT

        val port = EditText(this)
        port.hint = "Connect port (from Wireless debugging)"
        port.setTextColor(Color.WHITE)
        port.setHintTextColor(Color.GRAY)
        port.inputType = InputType.TYPE_CLASS_NUMBER

        val button = Button(this)
        button.text = "Test connection"

        val status = TextView(this)
        status.text = "Not tested yet"
        status.textSize = 24f
        status.setTextColor(Color.LTGRAY)
        status.gravity = Gravity.CENTER

        button.setOnClickListener {
            val host = ip.text.toString().trim()
            val p = port.text.toString().trim().toIntOrNull()
            if (host.isEmpty() || p == null) {
                status.text = "Enter the IP and port first"
                return@setOnClickListener
            }
            status.text = "Testing..."
            Thread {
                val result = try {
                    Socket().use { it.connect(InetSocketAddress(host, p), 3000) }
                    "Phone reachable"
                } catch (e: Exception) {
                    "Not reachable: " + e.message
                }
                runOnUiThread { status.text = result }
            }.start()
        }

        root.addView(title)
        root.addView(ip)
        root.addView(port)
        root.addView(button)
        root.addView(status)
        setContentView(root)
    }
}
