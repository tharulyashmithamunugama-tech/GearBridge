package com.gearbridge.app

import android.Manifest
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
import android.os.Build
import android.os.Bundle
import android.view.View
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
    private lateinit var devicesBox: LinearLayout
    private lateinit var serviceText: TextView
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
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED ->
                    statusText.text = "Scan finished · ${discovered.size} device(s) found"
                BluetoothAdapter.ACTION_STATE_CHANGED -> updateStatus()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            setPadding(dp(22), dp(26), dp(22), dp(20))
            setBackgroundColor(Color.rgb(8, 13, 24))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val brand = text("GEARBRIDGE", 13f, Color.rgb(102, 217, 239), true)
        brand.letterSpacing = .18f
        content.addView(brand)
        content.addView(text("Your watch,\nconnected again.", 30f, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(8))
        })
        content.addView(text("Gear S3 Frontier · Companion diagnostics", 14f, 0xFF9AA8BD.toInt(), false))
        content.addView(gap(22))
        val statusCard = card()
        statusText = text("Checking Bluetooth…", 16f, Color.WHITE, true)
        statusCard.addView(text("PHONE CONNECTION", 11f, 0xFF66D9EF.toInt(), true))
        statusCard.addView(gap(8))
        statusCard.addView(statusText)
        content.addView(statusCard)
        content.addView(gap(14))
        serviceText = text("Checking Samsung services…", 13f, 0xFFB7C3D6.toInt(), false)
        val serviceCard = card()
        serviceCard.addView(text("SAMSUNG FRAMEWORK", 11f, 0xFF66D9EF.toInt(), true))
        serviceCard.addView(gap(8))
        serviceCard.addView(serviceText)
        content.addView(serviceCard)
        content.addView(gap(20))
        content.addView(text("NEARBY DEVICES", 12f, 0xFF9AA8BD.toInt(), true))
        content.addView(gap(8))
        devicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(devicesBox)
        content.addView(gap(16))
        content.addView(button("SCAN FOR WATCHES") { startScan() })
        content.addView(gap(9))
        content.addView(button("SHOW PAIRED DEVICES") { showBonded() })
        content.addView(gap(18))
        content.addView(text(
            "Important: GearBridge currently checks Bluetooth discovery and pairing state. The Gear S3 uses Samsung's proprietary accessory protocol; Bluetooth pairing alone does not replace Galaxy Wearable or guarantee notifications, calls, or sync.",
            12f, 0xFF8795AA.toInt(), false
        ))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(15))
        setBackgroundColor(0xFF111C2D.toInt())
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun gap(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(Color.WHITE)
        backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF17647A.toInt())
        setOnClickListener { action() }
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
        statusText.text = when {
            a == null -> "Bluetooth is not available on this phone"
            !a.isEnabled -> "Bluetooth is turned off"
            else -> "Bluetooth is ON · ready to scan"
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
            startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42)
            return
        }
        try {
            if (a.isDiscovering) a.cancelDiscovery()
            discovered.clear()
            renderDevices()
            statusText.text = "Scanning nearby Bluetooth devices…"
            if (!a.startDiscovery()) statusText.text = "Scan could not start. Try again."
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
            statusText.text = "Paired devices · ${discovered.size} device(s)"
        } catch (_: SecurityException) {
            statusText.text = "Bluetooth permission is required"
        }
    }

    private fun renderDevices() {
        devicesBox.removeAllViews()
        if (discovered.isEmpty()) {
            devicesBox.addView(text("No devices listed yet. Start a scan or view paired devices.", 13f, 0xFF8795AA.toInt(), false))
            return
        }
        discovered.values.forEach { device ->
            val name = try { device.name ?: "Unknown Bluetooth device" } catch (_: SecurityException) { "Bluetooth device" }
            val bonded = try { device.bondState == BluetoothDevice.BOND_BONDED } catch (_: SecurityException) { false }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                setBackgroundColor(0xFF111C2D.toInt())
            }
            row.addView(text(name, 15f, Color.WHITE, true))
            row.addView(text(if (bonded) "Already paired" else "Discovered · not paired", 12f, 0xFF9AA8BD.toInt(), false))
            if (!bonded) {
                row.addView(gap(6))
                row.addView(button("REQUEST SYSTEM PAIRING") {
                    try {
                        if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
                        val accepted = device.createBond()
                        statusText.text = if (accepted)
                            "Pairing request sent. Follow prompts on both devices."
                        else "Android did not accept the pairing request."
                    } catch (_: SecurityException) {
                        statusText.text = "Bluetooth permission is required to request pairing"
                    }
                })
            }
            devicesBox.addView(row)
            devicesBox.addView(gap(6))
        }
    }

    private fun checkSamsungServices() {
        val accessory = isInstalled("com.samsung.accessory")
        val wearable = isInstalled("com.samsung.android.app.watchmanager")
        serviceText.text = "Samsung Accessory Service: ${if (accessory) "installed" else "not detected"}\nGalaxy Wearable: ${if (wearable) "installed" else "not detected"}"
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
