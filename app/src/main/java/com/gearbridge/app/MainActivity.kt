package com.gearbridge.app

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val adapter: BluetoothAdapter? by lazy {
        (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }
    private lateinit var statusText: TextView
    private lateinit var statusDot: TextView
    private lateinit var devicesBox: LinearLayout
    private lateinit var serviceText: TextView
    private lateinit var scanButton: TextView
    private val discovered = linkedMapOf<String, BluetoothDevice>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = if (Build.VERSION.SDK_INT >= 33)
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    device?.let {
                        val key = try { it.address } catch (_: SecurityException) { it.hashCode().toString() }
                        discovered[key] = it
                        renderDevices()
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    statusText.text = "Scan complete · ${discovered.size} device(s) found"
                    scanButton.text = "⌕   SCAN AGAIN"
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> updateStatus()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 13, 25)
        window.navigationBarColor = Color.rgb(7, 13, 25)
        buildUi()
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        updateStatus()
        checkSamsungServices()
        requestNeededPermissions()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
            background = gradient(0xFF070D19.toInt(), 0xFF0C1A2B.toInt(), 0)
        }
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "◉"
            textSize = 25f
            setTextColor(0xFF65D8E8.toInt())
            gravity = Gravity.CENTER
            background = rounded(0xFF123044.toInt(), 16)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        top.addView(mark)
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brand.addView(label("GEARBRIDGE", 16f, Color.WHITE, true))
        brand.addView(label("SMART WATCH COMPANION", 9f, 0xFF8DA5BB.toInt(), true))
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("BETA  1.1", 10f, 0xFF65D8E8.toInt(), true))
        content.addView(top)
        content.addView(space(28))

        content.addView(label("YOUR GEAR S3", 11f, 0xFF65D8E8.toInt(), true))
        content.addView(label("A better way to\nstay connected.", 32f, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(10))
            letterSpacing = -.025f
        })
        content.addView(label("Gear S3 Frontier · Connection centre", 13f, 0xFF9AADC1.toInt(), false))
        content.addView(space(22))

        val statusCard = card()
        val statusHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusDot = label("●", 13f, 0xFFFFC66D.toInt(), true)
        statusHeader.addView(statusDot)
        statusHeader.addView(label("  PHONE BLUETOOTH", 10f, 0xFF91A9BE.toInt(), true))
        statusCard.addView(statusHeader)
        statusText = label("Checking connection status…", 17f, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(5))
        }
        statusCard.addView(statusText)
        statusCard.addView(label("Your phone's Bluetooth radio and pairing readiness.", 12f, 0xFF91A9BE.toInt(), false))
        content.addView(statusCard)
        content.addView(space(12))

        val services = card()
        services.addView(label("◈   SAMSUNG SERVICES", 11f, 0xFF65D8E8.toInt(), true))
        serviceText = label("Checking installed services…", 13f, 0xFFD2DCE8.toInt(), false).apply {
            setPadding(0, dp(12), 0, 0)
        }
        services.addView(serviceText)
        content.addView(services)
        content.addView(space(24))

        val deviceHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        deviceHeader.addView(label("NEARBY DEVICES", 11f, 0xFF91A9BE.toInt(), true), LinearLayout.LayoutParams(0, -2, 1f))
        deviceHeader.addView(label("BLUETOOTH LE / CLASSIC", 9f, 0xFF5D7892.toInt(), true))
        content.addView(deviceHeader)
        content.addView(space(10))
        devicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(devicesBox)
        renderDevices()
        content.addView(space(12))

        scanButton = actionButton("⌕   SCAN FOR WATCHES", true) { startScan() }
        content.addView(scanButton)
        content.addView(space(9))
        content.addView(actionButton("◉   VIEW PAIRED DEVICES", false) { showBonded() })
        content.addView(space(24))

        val note = card()
        note.addView(label("ⓘ   COMPATIBILITY NOTE", 10f, 0xFFFFC66D.toInt(), true))
        note.addView(label(
            "GearBridge can discover nearby Bluetooth devices and request standard Android pairing. Gear S3 setup also relies on Samsung's proprietary accessory services, so pairing alone cannot enable full watch setup, notifications, calls or synchronisation.",
            12f, 0xFF9AADC1.toInt(), false
        ).apply { setPadding(0, dp(9), 0, 0); setLineSpacing(dp(3).toFloat(), 1f) })
        content.addView(note)
        content.addView(space(14))
        content.addView(label("GEARBRIDGE  ·  BUILT FOR YOUR GEAR S3", 9f, 0xFF526A83.toInt(), true).apply {
            gravity = Gravity.CENTER
        })

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        content.alpha = 0f
        content.translationY = dp(12).toFloat()
        content.animate().alpha(1f).translationY(0f).setDuration(420).setInterpolator(DecelerateInterpolator()).start()
        pulse(mark)
    }

    private fun pulse(view: View) {
        val anim = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, .72f, 1f)
        anim.duration = 1800
        anim.repeatCount = ObjectAnimator.INFINITE
        anim.start()
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(0xFF132238.toInt(), 20)
        elevation = dp(2).toFloat()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(h))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun gradient(start: Int, end: Int, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)
    ).apply { cornerRadius = dp(radius).toFloat() }

    private fun actionButton(title: String, primary: Boolean, action: () -> Unit) = TextView(this).apply {
        text = title
        textSize = 13f
        letterSpacing = .04f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(17), dp(14), dp(17))
        background = rounded(if (primary) 0xFF16738A.toInt() else 0xFF1A2B40.toInt(), 15)
        isClickable = true
        isFocusable = true
        setOnClickListener {
            animate().scaleX(.98f).scaleY(.98f).setDuration(80).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
            }.start()
            action()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasPermissions() =
        requiredPermissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun requestNeededPermissions() {
        if (!hasPermissions()) requestPermissions(requiredPermissions(), 41)
    }

    private fun updateStatus() {
        val a = adapter
        val ready = a != null && a.isEnabled
        statusDot.setTextColor(if (ready) 0xFF62D6A2.toInt() else 0xFFFFC66D.toInt())
        statusText.text = when {
            a == null -> "Bluetooth isn't available"
            !a.isEnabled -> "Bluetooth is turned off"
            else -> "Bluetooth is on · ready to scan"
        }
    }

    private fun startScan() {
        if (!hasPermissions()) {
            requestNeededPermissions()
            Toast.makeText(this, "Allow Bluetooth permissions, then scan again", Toast.LENGTH_LONG).show()
            return
        }
        val a = adapter
        if (a == null) { statusText.text = "Bluetooth unavailable"; return }
        if (!a.isEnabled) {
            @Suppress("DEPRECATION")
            startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42)
            return
        }
        try {
            if (a.isDiscovering) a.cancelDiscovery()
            discovered.clear()
            renderDevices()
            statusText.text = "Searching for nearby devices…"
            scanButton.text = "◌   SCANNING…"
            scanButton.animate().alpha(.65f).setDuration(250).withEndAction {
                scanButton.animate().alpha(1f).setDuration(250).start()
            }.start()
            if (!a.startDiscovery()) {
                statusText.text = "Scan couldn't start. Try again."
                scanButton.text = "⌕   SCAN FOR WATCHES"
            }
        } catch (_: SecurityException) {
            statusText.text = "Bluetooth permission is required"
        }
    }

    private fun showBonded() {
        if (!hasPermissions()) { requestNeededPermissions(); return }
        try {
            discovered.clear()
            adapter?.bondedDevices?.forEach { d -> discovered[d.address] = d }
            renderDevices()
            statusText.text = "Paired devices · ${discovered.size} found"
        } catch (_: SecurityException) {
            statusText.text = "Bluetooth permission is required"
        }
    }

    private fun renderDevices() {
        if (!::devicesBox.isInitialized) return
        devicesBox.removeAllViews()
        if (discovered.isEmpty()) {
            val empty = card()
            empty.gravity = Gravity.CENTER
            empty.addView(label("⌁", 25f, 0xFF65D8E8.toInt(), true).apply { gravity = Gravity.CENTER })
            empty.addView(label("No devices found yet", 14f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(5), 0, dp(4))
            })
            empty.addView(label("Tap scan to search nearby Bluetooth devices.", 11f, 0xFF91A9BE.toInt(), false).apply {
                gravity = Gravity.CENTER
            })
            devicesBox.addView(empty)
            return
        }
        discovered.values.forEach { device ->
            val name = try { device.name ?: "Unknown Bluetooth device" } catch (_: SecurityException) { "Bluetooth device" }
            val bonded = try { device.bondState == BluetoothDevice.BOND_BONDED } catch (_: SecurityException) { false }
            val row = card()
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(label("◉", 22f, 0xFF65D8E8.toInt(), true))
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            info.addView(label(name, 14f, Color.WHITE, true))
            info.addView(label(if (bonded) "Paired with this phone" else "Discovered · not paired", 11f, 0xFF91A9BE.toInt(), false))
            line.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(label(if (bonded) "✓" else "›", 20f,
                if (bonded) 0xFF62D6A2.toInt() else 0xFF65D8E8.toInt(), true))
            row.addView(line)
            if (!bonded) {
                row.addView(space(10))
                row.addView(actionButton("REQUEST ANDROID PAIRING", false) {
                    try {
                        if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
                        val accepted = device.createBond()
                        statusText.text = if (accepted)
                            "Pairing request sent. Follow prompts on both devices."
                        else "Android did not accept the pairing request."
                    } catch (_: SecurityException) {
                        statusText.text = "Bluetooth permission is required to pair"
                    }
                })
            }
            devicesBox.addView(row)
            devicesBox.addView(space(8))
            row.alpha = 0f
            row.animate().alpha(1f).setDuration(220).start()
        }
    }

    private fun checkSamsungServices() {
        val accessory = isInstalled("com.samsung.accessory")
        val wearable = isInstalled("com.samsung.android.app.watchmanager")
        serviceText.text =
            "Accessory Service     ${if (accessory) "✓ Installed" else "Not detected"}\nGalaxy Wearable          ${if (wearable) "✓ Installed" else "Not detected"}"
    }

    private fun isInstalled(pkg: String): Boolean =
        try { packageManager.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) updateStatus()
    }

    override fun onDestroy() {
        try { if (adapter?.isDiscovering == true && hasPermissions()) adapter?.cancelDiscovery() } catch (_: Exception) {}
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
