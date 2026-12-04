package com.androiddextv

import android.content.Context
import java.security.MessageDigest

object ServerPush {
    const val REMOTE_PATH = "/data/local/tmp/scrcpy-server.jar"

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun runShell(manager: AdbManager, command: String): String {
        val stream = manager.openStream("shell:$command")
        val text = stream.openInputStream().bufferedReader().use { it.readText() }
        try { stream.close() } catch (e: Exception) { }
        return text
    }

    fun push(context: Context, manager: AdbManager, log: (String) -> Unit): Boolean {
        val assetName = context.assets.list("")?.firstOrNull { it.startsWith("scrcpy-server") }
        if (assetName == null) {
            log("No scrcpy-server file found in app assets")
            return false
        }
        val bytes = context.assets.open(assetName).use { it.readBytes() }
        val localHash = sha256(bytes)
        log("Sending $assetName (${bytes.size} bytes)...")

        val stream = manager.openStream("exec:cat > $REMOTE_PATH")
        val out = stream.openOutputStream()
        var offset = 0
        while (offset < bytes.size) {
            val n = minOf(4096, bytes.size - offset)
            out.write(bytes, offset, n)
            offset += n
        }
        out.flush()

        var matched = false
        for (attempt in 1..10) {
            Thread.sleep(500)
            val remote = runShell(manager, "sha256sum $REMOTE_PATH").trim().split(" ")[0]
            if (remote == localHash) {
                matched = true
                break
            }
        }
        try { stream.close() } catch (e: Exception) { }
        return matched
    }
}
