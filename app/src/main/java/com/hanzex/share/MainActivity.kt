package com.hanzex.share

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import java.io.*
import java.net.*

class MainActivity : Activity() {
    private val PORT = 8888
    private val PICK = 101
    private lateinit var content: FrameLayout
    private val picked = ArrayList<Uri>()
    private var server: ServerSocket? = null
    private var sendStatus: TextView? = null
    private var pickedInfo: TextView? = null
    private var recvStatus: TextView? = null
    private val blue = Color.parseColor("#1E88FF")
    private val navy = Color.parseColor("#06122B")
    private val card = Color.parseColor("#0E2347")
    private val soft = Color.parseColor("#B8C7E6")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun ui(f: () -> Unit) = runOnUiThread { f() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT in 23..28) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0A2A6B"), navy)
        )
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = LinearLayout(this)
        nav.setBackgroundColor(card)
        for (n in listOf("Home", "Send", "Receive", "Me")) {
            val t = TextView(this)
            t.text = n
            t.gravity = Gravity.CENTER
            t.setTextColor(Color.WHITE)
            t.textSize = 15f
            t.setPadding(0, dp(16), 0, dp(16))
            t.setOnClickListener {
                when (n) {
                    "Home" -> showHome()
                    "Send" -> showSend()
                    "Receive" -> showReceive()
                    else -> showMe()
                }
            }
            nav.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        showHome()
    }

    private fun btn(text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(Color.WHITE)
        b.isAllCaps = false
        b.textSize = 16f
        val g = GradientDrawable()
        g.setColor(blue)
        g.cornerRadius = dp(14).toFloat()
        b.background = g
        val lp = LinearLayout.LayoutParams(-1, dp(54))
        lp.setMargins(0, dp(8), 0, dp(8))
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        return b
    }

    private fun txt(text: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        t.setPadding(0, dp(6), 0, dp(6))
        return t
    }

    private fun page(): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(22), dp(40), dp(22), dp(16))
        return l
    }

    private fun setPage(p: LinearLayout) {
        val sv = ScrollView(this)
        sv.addView(p)
        content.removeAllViews()
        content.addView(sv)
    }

    private fun showHome() {
        val p = page()
        p.addView(txt("Hanzex", 34f, Color.WHITE, true))
        p.addView(txt("Share files offline. No internet needed.", 16f, soft))
        p.addView(txt(" ", 20f))
        p.addView(btn("Send files") { showSend() })
        p.addView(btn("Receive files") { showReceive() })
        p.addView(txt("Works over Hotspot. Fast and easy.", 14f, soft))
        setPage(p)
    }

    private fun showMe() {
        val p = page()
        p.addView(txt("H Khan", 28f, Color.WHITE, true))
        p.addView(txt("Phone: 03042504022", 18f, soft))
        p.addView(txt("Hanzex version 1.3ab", 14f, soft))
        setPage(p)
    }

    private fun showSend() {
        val p = page()
        p.addView(txt("Send files", 26f, Color.WHITE, true))
        p.addView(
            txt(
                "1. On the other phone: turn on Hotspot and open Receive.\n2. Connect this phone to that hotspot.\n3. Choose files and tap Send.",
                14f, soft
            )
        )
        val ip = EditText(this)
        ip.hint = "Receiver IP"
        ip.setText(gatewayIp())
        ip.setTextColor(Color.WHITE)
        ip.setHintTextColor(Color.GRAY)
        p.addView(ip, LinearLayout.LayoutParams(-1, -2))
        p.addView(btn("Choose files") { pick() })
        val info = txt("${picked.size} file(s) selected", 14f, soft)
        pickedInfo = info
        p.addView(info)
        p.addView(btn("Send") { sendFiles(ip.text.toString().trim()) })
        val st = txt("", 15f)
        sendStatus = st
        p.addView(st)
        setPage(p)
    }

    private fun showReceive() {
        val p = page()
        p.addView(txt("Receive files", 26f, Color.WHITE, true))
        p.addView(txt("Turn on Hotspot on this phone, then tap Start.", 14f, soft))
        p.addView(txt("Your IP address:", 14f, soft))
        val ipView = txt(myIps(), 20f, Color.WHITE, true)
        p.addView(ipView)
        p.addView(btn("Start receiving") {
            ipView.text = myIps()
            startServer()
        })
        val st = txt(if (server != null) "Waiting for files..." else "", 15f)
        recvStatus = st
        p.addView(st)
        setPage(p)
    }

    private fun gatewayIp(): String {
        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val g = wm.dhcpInfo.gateway
            if (g == 0) "" else "${g and 255}.${(g shr 8) and 255}.${(g shr 16) and 255}.${(g shr 24) and 255}"
        } catch (e: Exception) {
            ""
        }
    }

    private fun myIps(): String {
        val list = ArrayList<String>()
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (a in ni.inetAddresses) {
                    if (a is Inet4Address && !a.isLoopbackAddress) list.add(a.hostAddress ?: "")
                }
            }
        } catch (e: Exception) {
        }
        return if (list.isEmpty()) "Not found. Turn on Hotspot first." else list.joinToString("\n")
    }

    private fun pick() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, PICK)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK && resultCode == RESULT_OK && data != null) {
            picked.clear()
            val cd = data.clipData
            if (cd != null) {
                for (i in 0 until cd.itemCount) {
                    picked.add(cd.getItemAt(i).uri)
                }
            } else {
                data.data?.let { picked.add(it) }
            }
            pickedInfo?.text = "${picked.size} file(s) selected"
        }
    }

    private fun sendFiles(ip: String) {
        if (picked.isEmpty()) {
            sendStatus?.text = "Choose files first"
            return
        }
        if (ip.isBlank()) {
            sendStatus?.text = "Type the receiver IP"
            return
        }
        val files = ArrayList(picked)
        Thread {
            try {
                val s = Socket()
                s.connect(InetSocketAddress(ip, PORT), 8000)
                val out = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 65536))
                out.writeInt(files.size)
                var n = 0
                for (u in files) {
                    var name = "file"
                    var size = -1L
                    contentResolver.query(u, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val si = c.getColumnIndex(OpenableColumns.SIZE)
                            if (ni >= 0) name = c.getString(ni)
                            if (si >= 0) size = c.getLong(si)
                        }
                    }
                    if (size < 0) {
                        size = 0
                        contentResolver.openInputStream(u)!!.use { ins ->
                            val b = ByteArray(65536)
                            while (true) {
                                val r = ins.read(b)
                                if (r < 0) break
                                size += r
                            }
                        }
                    }
                    out.writeUTF(name)
                    out.writeLong(size)
                    val total = size
                    val fname = name
                    val idx = n + 1
                    contentResolver.openInputStream(u)!!.use { ins ->
                        val buf = ByteArray(65536)
                        var sent = 0L
                        var last = -1L
                        while (true) {
                            val r = ins.read(buf)
                            if (r < 0) break
                            out.write(buf, 0, r)
                            sent += r
                            val pct = if (total > 0) sent * 100 / total else 100
                            if (pct != last) {
                                last = pct
                                ui { sendStatus?.text = "Sending $idx/${files.size}: $fname  $pct%" }
                            }
                        }
                    }
                    n++
                }
                out.flush()
                s.close()
                val done = n
                ui { sendStatus?.text = "Done! Sent $done file(s)" }
            } catch (e: Exception) {
                ui { sendStatus?.text = "Failed: ${e.message}" }
            }
        }.start()
    }

    private fun startServer() {
        if (server != null) {
            recvStatus?.text = "Waiting for files..."
            return
        }
        Thread {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(PORT))
                server = ss
                ui { recvStatus?.text = "Waiting for files..." }
                while (!ss.isClosed) {
                    val c = ss.accept()
                    handle(c)
                }
            } catch (e: Exception) {
                server = null
                ui { recvStatus?.text = "Failed: ${e.message}" }
            }
        }.start()
    }

    private fun handle(c: Socket) {
        try {
            val inp = DataInputStream(BufferedInputStream(c.getInputStream(), 65536))
            val count = inp.readInt()
            for (i in 1..count) {
                val name = inp.readUTF()
                val size = inp.readLong()
                val os = openOut(name)
                var left = size
                val buf = ByteArray(65536)
                var last = -1L
                while (left > 0) {
                    val want = minOf(buf.size.toLong(), left).toInt()
                    val r = inp.read(buf, 0, want)
                    if (r < 0) throw EOFException()
                    os.write(buf, 0, r)
                    left -= r
                    val pct = (size - left) * 100 / size
                    if (pct != last) {
                        last = pct
                        ui { recvStatus?.text = "Receiving $i/$count: $name  $pct%" }
                    }
                }
                os.close()
            }
            ui { recvStatus?.text = "Done! Received $count file(s) in Downloads/Hanzex" }
        } catch (e: Exception) {
            ui { recvStatus?.text = "Failed: ${e.message}" }
        } finally {
            try {
                c.close()
            } catch (e: Exception) {
            }
        }
    }

    private fun openOut(name0: String): OutputStream {
        val name = name0.replace("/", "_").replace("\\", "_")
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues()
            v.put(MediaStore.Downloads.DISPLAY_NAME, name)
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Hanzex")
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            return contentResolver.openOutputStream(uri)!!
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Hanzex")
        dir.mkdirs()
        return FileOutputStream(File(dir, name))
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            server?.close()
        } catch (e: Exception) {
        }
        server = null
    }
}
