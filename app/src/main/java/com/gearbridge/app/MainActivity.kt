package com.gearbridge.app

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val adapter: BluetoothAdapter? by lazy {
        (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val discovered = linkedMapOf<String, BluetoothDevice>()
    private val deviceNames = mutableMapOf<String, String>()
    private val deviceSources = mutableMapOf<String, String>()
    private var leScanner: BluetoothLeScanner? = null
    private var leScanning = false
    private var classicScanning = false
    private var scanStartedAt = 0L

    private lateinit var statusText: TextView
    private lateinit var statusDot: TextView
    private lateinit var devicesBox: LinearLayout
    private lateinit var serviceText: TextView
    private lateinit var scanButton: TextView
    private lateinit var scanHint: TextView
    private lateinit var diagText: TextView
    private val diagnosticLines = ArrayDeque<String>()
    private var leResultCount = 0
    private var classicResultCount = 0

    private val scanTimeout = Runnable { finishScan() }

    private val leCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            leResultCount++
            if (leResultCount <= 5) logDiag("BLE result #" + leResultCount)
            addDevice(result.device, result.scanRecord?.deviceName, "Bluetooth LE")
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { addDevice(it.device, it.scanRecord?.deviceName, "Bluetooth LE") }
        }

        override fun onScanFailed(errorCode: Int) {
            leScanning = false
            scanHint.text = "Bluetooth LE scan unavailable (code $errorCode). Classic scan is still attempted."
            if (!classicScanning) finishScan()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> logDiag("Classic discovery started")
                BluetoothDevice.ACTION_FOUND -> {
                    classicResultCount++
                    val device = if (Build.VERSION.SDK_INT >= 33)
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    if (classicResultCount <= 10) logDiag("Classic ACTION_FOUND #" + classicResultCount)
                    device?.let { addDevice(it, null, "Classic Bluetooth") }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    classicScanning = false
                    logDiag("Classic discovery finished; found=" + classicResultCount)
                    if (!leScanning) finishScan()
                    else statusText.text = "Checking nearby watches…"
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> renderDevices()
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
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
        updateStatus()
        checkSamsungServices()
        requestNeededPermissions()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF070D19.toInt(), 0xFF0B1B2D.toInt(), 0xFF101D32.toInt())
            )
        }
        val scroll = ScrollView(this).apply { clipToPadding = false; isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.gearbridge_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(0xFF122B40.toInt(), 17)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        top.addView(logo, LinearLayout.LayoutParams(dp(52), dp(52)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        brand.addView(label("GEARBRIDGE", 17f, Color.WHITE, true))
        brand.addView(label("GEAR S3 CONNECTION STUDIO", 9f, 0xFF91A9BE.toInt(), true))
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("VERSION 2.0"))
        content.addView(top)
        content.addView(space(30))

        content.addView(label("MADE FOR YOUR GEAR S3", 10f, 0xFF68D9E9.toInt(), true))
        content.addView(label("Let's find\nyour watch.", 34f, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(9))
            letterSpacing = -.035f
        })
        content.addView(label("Dual-mode discovery for Gear S3 Frontier.", 13f, 0xFFA2B5C8.toInt(), false))
        content.addView(space(22))

        val statusCard = card()
        val statusHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusDot = label("●", 12f, 0xFFFFC66D.toInt(), true)
        statusHeader.addView(statusDot)
        statusHeader.addView(label("  PHONE CONNECTION", 10f, 0xFF91A9BE.toInt(), true))
        statusCard.addView(statusHeader)
        statusText = label("Checking Bluetooth…", 17f, Color.WHITE, true).apply { setPadding(0, dp(12), 0, dp(5)) }
        statusCard.addView(statusText)
        statusCard.addView(label("Bluetooth LE + Classic discovery will run together.", 11f, 0xFF91A9BE.toInt(), false))
        content.addView(statusCard)
        content.addView(space(12))

        val services = card()
        services.addView(label("SAMSUNG SOFTWARE CHECK", 10f, 0xFF68D9E9.toInt(), true))
        serviceText = label("Checking installed services…", 12f, 0xFFD2DCE8.toInt(), false).apply {
            setPadding(0, dp(10), 0, 0); setLineSpacing(dp(3).toFloat(), 1f)
        }
        services.addView(serviceText)
        content.addView(services)
        content.addView(space(12))
        val diagnostics = card()
        diagnostics.addView(label("LIVE DIAGNOSTICS", 10f, 0xFF68D9E9.toInt(), true))
        diagText = label("Diagnostics will appear when you scan.", 10f, 0xFFA2B5C8.toInt(), false).apply {
            setPadding(0, dp(9), 0, 0); setLineSpacing(dp(3).toFloat(), 1f)
        }
        diagnostics.addView(diagText)
        diagnostics.addView(space(10))
        diagnostics.addView(actionButton("COPY DIAGNOSTIC LOG", false) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("GearBridge diagnostics", diagnosticLines.joinToString("\n")))
            Toast.makeText(this, "Diagnostic log copied.", Toast.LENGTH_SHORT).show()
        })
        content.addView(diagnostics)
        content.addView(space(24))

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("DISCOVERED DEVICES", 10f, 0xFF9CB2C8.toInt(), true), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("LE  +  CLASSIC", 9f, 0xFF5F819D.toInt(), true))
        content.addView(header)
        content.addView(space(10))
        devicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(devicesBox)
        renderDevices()
        content.addView(space(12))

        scanButton = actionButton("⌕    FIND MY GEAR S3", true) { startScan() }
        content.addView(scanButton)
        content.addView(space(8))
        content.addView(actionButton("VIEW ALREADY PAIRED DEVICES", false) { showBonded() })
        scanHint = label("A scan runs for up to 20 seconds. Keep the watch awake and nearby.", 10f, 0xFF7892AA.toInt(), false).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), dp(11), dp(8), 0)
        }
        content.addView(scanHint)
        content.addView(space(20))

        val note = card()
        note.addView(label("IMPORTANT ABOUT GEAR S3 SETUP", 10f, 0xFFFFC66D.toInt(), true))
        note.addView(label(
            "This update improves Bluetooth discovery and standard Android pairing. Samsung's Gear S3 setup still needs compatible Samsung accessory software and its private connection protocol; discovery by itself cannot provide full sync, calls or notifications.",
            11f, 0xFFA2B5C8.toInt(), false
        ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(dp(3).toFloat(), 1f) })
        content.addView(note)
        content.addView(space(16))
        content.addView(label("GEARBRIDGE  •  CONNECT WITH CONFIDENCE", 9f, 0xFF58718B.toInt(), true).apply { gravity = Gravity.CENTER })

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        content.alpha = 0f
        content.translationY = dp(14).toFloat()
        content.animate().alpha(1f).translationY(0f).setDuration(420).setInterpolator(DecelerateInterpolator()).start()
        pulse(logo)
    }

    private fun permissionGranted(permission: String): Boolean =
        if (Build.VERSION.SDK_INT < 23) true else checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun logDiag(message: String) {
        diagnosticLines.addLast((System.currentTimeMillis() % 100000).toString() + " " + message)
        while (diagnosticLines.size > 45) diagnosticLines.removeFirst()
        if (::diagText.isInitialized) diagText.text = diagnosticLines.joinToString("\n")
    }

    private fun addDevice(device: BluetoothDevice, advertisedName: String?, source: String) {
        val key = try { device.address } catch (_: SecurityException) { device.hashCode().toString() }
        discovered[key] = device
        val name = advertisedName?.takeIf { it.isNotBlank() }
            ?: try { device.name?.takeIf { it.isNotBlank() } } catch (_: SecurityException) { null }
        if (name != null) deviceNames[key] = name
        val previous = deviceSources[key]
        deviceSources[key] = if (previous == null || previous == source) source else "Bluetooth LE + Classic"
        renderDevices()
    }

    private fun startScan() {
        if (!hasPermissions()) {
            requestNeededPermissions()
            Toast.makeText(this, "Allow the Bluetooth permissions, then tap scan again.", Toast.LENGTH_LONG).show()
            return
        }
        val a = adapter
        if (a == null) { statusText.text = "This phone has no Bluetooth adapter."; return }
        if (!a.isEnabled) {
            @Suppress("DEPRECATION")
            startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 42)
            return
        }
        stopScan()
        diagnosticLines.clear()
        leResultCount = 0
        classicResultCount = 0
        logDiag("----- NEW SCAN -----")
        logDiag("Android " + Build.VERSION.RELEASE + " SDK " + Build.VERSION.SDK_INT)
        logDiag("Adapter enabled=" + runCatching { a.isEnabled }.getOrDefault(false))
        logDiag("BLUETOOTH_SCAN granted=" + permissionGranted(Manifest.permission.BLUETOOTH_SCAN))
        logDiag("BLUETOOTH_CONNECT granted=" + permissionGranted(Manifest.permission.BLUETOOTH_CONNECT))
        logDiag("BLE scanner available=" + runCatching { a.bluetoothLeScanner != null }.getOrDefault(false))
        logDiag("Bonded devices=" + runCatching { a.bondedDevices.size }.getOrDefault(-1))
        discovered.clear()
        deviceNames.clear()
        deviceSources.clear()
        renderDevices()
        scanStartedAt = System.currentTimeMillis()
        statusText.text = "Searching with Bluetooth LE + Classic…"
        scanHint.text = "Scanning… keep the Gear S3 awake and within a few metres."
        scanButton.text = "◌    SCANNING FOR YOUR WATCH"
        scanButton.alpha = .8f

        try {
            leScanner = a.bluetoothLeScanner
            if (leScanner != null) {
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0)
                    .build()
                leScanner?.startScan(null, settings, leCallback)
                leScanning = true
                logDiag("BLE startScan invoked")
            } else {
                logDiag("BLE scanner is null")
            }
        } catch (e: SecurityException) {
            logDiag("BLE SecurityException: " + e.message)
            scanHint.text = "Bluetooth LE permission was denied. Check Nearby devices permission."
        } catch (e: Exception) {
            logDiag("BLE exception: " + e.javaClass.simpleName + " " + e.message)
            leScanning = false
        }

        try {
            val started = a.startDiscovery()
            classicScanning = started
            logDiag("Classic startDiscovery returned " + started + "; isDiscovering=" + runCatching { a.isDiscovering }.getOrDefault(false))
        } catch (e: SecurityException) {
            logDiag("Classic SecurityException: " + e.message)
            scanHint.text = "Classic Bluetooth permission was denied."
        } catch (e: Exception) {
            logDiag("Classic exception: " + e.javaClass.simpleName + " " + e.message)
        }
        if (!leScanning && !classicScanning) {
            statusText.text = "The scan could not start."
            scanButton.text = "⌕    TRY SCANNING AGAIN"
            scanButton.alpha = 1f
            return
        }
        mainHandler.removeCallbacks(scanTimeout)
        mainHandler.postDelayed(scanTimeout, 20_000)
    }

    private fun finishScan() {
        stopScan()
        logDiag("Scan ended; unique devices=" + discovered.size)
        statusText.text = if (discovered.isEmpty()) "No nearby Bluetooth devices found"
            else "Scan complete · ${discovered.size} device(s) found"
        scanButton.text = "⌕    SCAN AGAIN"
        scanButton.alpha = 1f
        scanHint.text = if (discovered.isEmpty())
            "No advertisements received. Wake the watch, keep it close, then try again."
        else "Tap a device below to request standard Android pairing."
    }

    private fun stopScan() {
        mainHandler.removeCallbacks(scanTimeout)
        try { if (leScanning) leScanner?.stopScan(leCallback) } catch (_: Exception) {}
        try { if (classicScanning && hasPermissions()) adapter?.cancelDiscovery() } catch (_: Exception) {}
        leScanning = false
        classicScanning = false
    }

    private fun showBonded() {
        if (!hasPermissions()) { requestNeededPermissions(); return }
        stopScan()
        discovered.clear()
        deviceNames.clear()
        deviceSources.clear()
        try {
            adapter?.bondedDevices?.forEach { d ->
                val key = d.address
                discovered[key] = d
                deviceNames[key] = try { d.name ?: "Paired Bluetooth device" } catch (_: SecurityException) { "Paired Bluetooth device" }
                deviceSources[key] = "Paired device"
            }
            renderDevices()
            statusText.text = "Paired devices · ${discovered.size} found"
            scanButton.text = "⌕    FIND MY GEAR S3"
            scanButton.alpha = 1f
        } catch (_: SecurityException) {
            statusText.text = "Bluetooth permission is required."
        }
    }

    private fun renderDevices() {
        if (!::devicesBox.isInitialized) return
        devicesBox.removeAllViews()
        if (discovered.isEmpty()) {
            val empty = card().apply { gravity = Gravity.CENTER; setPadding(dp(18), dp(22), dp(18), dp(22)) }
            empty.addView(label("⌁", 26f, 0xFF68D9E9.toInt(), true).apply { gravity = Gravity.CENTER })
            empty.addView(label("Your watch will appear here", 14f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(4))
            })
            empty.addView(label("Start a dual-mode scan to discover nearby devices.", 10f, 0xFF91A9BE.toInt(), false).apply { gravity = Gravity.CENTER })
            devicesBox.addView(empty)
            return
        }
        discovered.forEach { (key, device) ->
            val name = deviceNames[key] ?: try { device.name ?: "Bluetooth device" } catch (_: SecurityException) { "Bluetooth device" }
            val bonded = try { device.bondState == BluetoothDevice.BOND_BONDED } catch (_: SecurityException) { false }
            val row = card()
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(label("◉", 22f, 0xFF68D9E9.toInt(), true))
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(6), 0) }
            info.addView(label(name, 14f, Color.WHITE, true))
            info.addView(label("${deviceSources[key] ?: "Bluetooth"}  ·  ${if (bonded) "Paired" else "Not paired"}", 10f, 0xFF91A9BE.toInt(), false))
            line.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(label(if (bonded) "✓" else "•", 18f, if (bonded) 0xFF62D6A2.toInt() else 0xFF68D9E9.toInt(), true))
            row.addView(line)
            if (!bonded) {
                row.addView(space(10))
                row.addView(actionButton("REQUEST ANDROID PAIRING", false) {
                    try {
                        if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
                        val accepted = device.createBond()
                        statusText.text = if (accepted) "Pairing request sent. Follow the phone and watch prompts."
                            else "Android did not accept the pairing request."
                    } catch (_: SecurityException) {
                        statusText.text = "Bluetooth permission is required to pair."
                    }
                })
            }
            devicesBox.addView(row)
            devicesBox.addView(space(8))
            row.alpha = 0f
            row.animate().alpha(1f).setDuration(180).start()
        }
    }

    private fun checkSamsungServices() {
        val accessory = isInstalled("com.samsung.accessory")
        val wearable = isInstalled("com.samsung.android.app.watchmanager")
        serviceText.text = "Samsung Accessory Service     ${if (accessory) "Installed" else "Not detected"}\nGalaxy Wearable                         ${if (wearable) "Installed" else "Not detected"}"
    }

    private fun isInstalled(pkg: String): Boolean =
        try { packageManager.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }

    private fun updateStatus() {
        val ready = try { adapter?.isEnabled == true } catch (_: SecurityException) { false }
        statusDot.setTextColor(if (ready) 0xFF62D6A2.toInt() else 0xFFFFC66D.toInt())
        statusText.text = when {
            adapter == null -> "Bluetooth isn't available"
            !ready -> "Bluetooth is turned off"
            else -> "Bluetooth is on · ready to scan"
        }
    }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasPermissions(): Boolean =
        requiredPermissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun requestNeededPermissions() {
        if (!hasPermissions()) requestPermissions(requiredPermissions(), 41)
    }

    private fun pill(value: String) = TextView(this).apply {
        text = value; textSize = 8f; letterSpacing = .06f
        setTextColor(0xFF68D9E9.toInt()); gravity = Gravity.CENTER
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(0xFF153449.toInt(), 30)
    }

    private fun pulse(view: View) {
        ObjectAnimator.ofFloat(view, View.ALPHA, 1f, .82f, 1f).apply {
            duration = 2200; repeatCount = ObjectAnimator.INFINITE; start()
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(0xFF132238.toInt(), 20)
        elevation = dp(2).toFloat()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun actionButton(title: String, primary: Boolean, action: () -> Unit) = TextView(this).apply {
        text = title; textSize = 12f; letterSpacing = .035f; gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
        setPadding(dp(14), dp(17), dp(14), dp(17))
        background = rounded(if (primary) 0xFF14758B.toInt() else 0xFF1B2D43.toInt(), 15)
        isClickable = true; isFocusable = true
        setOnClickListener {
            animate().scaleX(.98f).scaleY(.98f).setDuration(75).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(100).start()
            }.start()
            action()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) {
            updateStatus()
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED })
                Toast.makeText(this, "Bluetooth permissions ready. Tap Find My Gear S3.", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) updateStatus()
    }

    override fun onDestroy() {
        stopScan()
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }
}
