package com.btbattery.alert

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var txtBluetoothStatus: TextView
    private lateinit var btnGrantBluetooth: Button
    private lateinit var txtNotificationStatus: TextView
    private lateinit var btnGrantNotifications: Button
    private lateinit var txtBatteryOptStatus: TextView
    private lateinit var btnBatteryOpt: Button
    private lateinit var switchMonitor: Switch
    private lateinit var txtServiceState: TextView
    private lateinit var editThreshold: EditText
    private lateinit var btnSaveThreshold: Button
    private lateinit var btnTestNotification: Button
    private lateinit var deviceListContainer: LinearLayout

    private var updatingSwitch = false
    private var requestedInitialPermissions = false
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val storeListener: () -> Unit = {
        refreshServiceState()
        renderDeviceList()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NotificationHelper.ensureChannels(this)

        txtBluetoothStatus = findViewById(R.id.txtBluetoothStatus)
        btnGrantBluetooth = findViewById(R.id.btnGrantBluetooth)
        txtNotificationStatus = findViewById(R.id.txtNotificationStatus)
        btnGrantNotifications = findViewById(R.id.btnGrantNotifications)
        txtBatteryOptStatus = findViewById(R.id.txtBatteryOptStatus)
        btnBatteryOpt = findViewById(R.id.btnBatteryOpt)
        switchMonitor = findViewById(R.id.switchMonitor)
        txtServiceState = findViewById(R.id.txtServiceState)
        editThreshold = findViewById(R.id.editThreshold)
        btnSaveThreshold = findViewById(R.id.btnSaveThreshold)
        btnTestNotification = findViewById(R.id.btnTestNotification)
        deviceListContainer = findViewById(R.id.deviceListContainer)

        editThreshold.setText(Prefs.getThreshold(this).toString())

        btnGrantBluetooth.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !BatteryMonitorService.hasBluetoothConnectPermission(this)
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                    REQ_BLUETOOTH
                )
            } else {
                openAppSettings()
            }
        }

        btnGrantNotifications.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(this)
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIFICATIONS
                )
            } else {
                openNotificationSettings()
            }
        }

        btnBatteryOpt.setOnClickListener {
            requestIgnoreBatteryOptimizations()
        }

        switchMonitor.setOnCheckedChangeListener { _, isChecked ->
            if (updatingSwitch) return@setOnCheckedChangeListener
            if (isChecked) {
                if (!BatteryMonitorService.hasBluetoothConnectPermission(this)) {
                    Toast.makeText(
                        this,
                        "Grant Bluetooth permission before starting monitoring.",
                        Toast.LENGTH_SHORT
                    ).show()
                    setSwitchChecked(false)
                    Prefs.setServiceEnabled(this, false)
                    return@setOnCheckedChangeListener
                }
                Prefs.setServiceEnabled(this, true)
                BatteryMonitorService.start(this)
            } else {
                Prefs.setServiceEnabled(this, false)
                BatteryMonitorService.stop(this)
            }
            refreshServiceState()
        }

        btnSaveThreshold.setOnClickListener {
            val raw = editThreshold.text.toString().trim()
            val value = raw.toIntOrNull()
            if (value == null || value !in 1..99) {
                Toast.makeText(this, "Enter a threshold between 1 and 99.", Toast.LENGTH_SHORT)
                    .show()
                return@setOnClickListener
            }
            Prefs.setThreshold(this, value)
            editThreshold.setText(value.toString())
            renderDeviceList()
            Toast.makeText(this, "Threshold saved: $value%", Toast.LENGTH_SHORT).show()
        }

        btnTestNotification.setOnClickListener {
            if (NotificationHelper.postTestNotification(this)) {
                Toast.makeText(this, "Test notification sent.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    "Notification permission required to send test alert.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        if (savedInstanceState == null && !requestedInitialPermissions) {
            requestedInitialPermissions = true
            requestMissingLaunchPermissions()
        }

        if (Prefs.isServiceEnabled(this) &&
            BatteryMonitorService.hasBluetoothConnectPermission(this) &&
            !DeviceBatteryStore.isServiceRunning
        ) {
            BatteryMonitorService.start(this)
        }
    }

    override fun onStart() {
        super.onStart()
        DeviceBatteryStore.addListener(storeListener)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatuses()
        refreshServiceState()
        renderDeviceList()
    }

    override fun onStop() {
        DeviceBatteryStore.removeListener(storeListener)
        super.onStop()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPermissionStatuses()
        if (Prefs.isServiceEnabled(this) &&
            BatteryMonitorService.hasBluetoothConnectPermission(this) &&
            !DeviceBatteryStore.isServiceRunning
        ) {
            BatteryMonitorService.start(this)
        }
        refreshServiceState()
    }

    private fun requestMissingLaunchPermissions() {
        val missing = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !BatteryMonitorService.hasBluetoothConnectPermission(this)
        ) {
            missing.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), REQ_INITIAL)
        }
    }

    private fun refreshPermissionStatuses() {
        val btGranted = BatteryMonitorService.hasBluetoothConnectPermission(this)
        txtBluetoothStatus.text = "Bluetooth: ${if (btGranted) "Granted" else "Not granted"}"
        btnGrantBluetooth.text = if (btGranted) "Settings" else "Grant"

        val notifGranted = NotificationHelper.hasNotificationPermission(this)
        txtNotificationStatus.text = "Notifications: ${if (notifGranted) "Granted" else "Not granted"}"
        btnGrantNotifications.text = if (notifGranted) "Settings" else "Grant"

        val pm = getSystemService(PowerManager::class.java)
        val ignoring = pm?.isIgnoringBatteryOptimizations(packageName) == true
        txtBatteryOptStatus.text = "Battery Optimization: ${if (ignoring) "Ignored" else "Optimized"}"
        btnBatteryOpt.text = if (ignoring) "Settings" else "Ignore"
    }

    private fun refreshServiceState() {
        val enabled = Prefs.isServiceEnabled(this)
        val running = DeviceBatteryStore.isServiceRunning
        setSwitchChecked(enabled)
        txtServiceState.text = when {
            running -> "Service: Running (${DeviceBatteryStore.connectedCount()} connected)"
            enabled -> "Service: Enabled (starting/waiting for permission)"
            else -> "Service: Stopped"
        }
    }

    private fun setSwitchChecked(checked: Boolean) {
        updatingSwitch = true
        switchMonitor.isChecked = checked
        updatingSwitch = false
    }

    private fun renderDeviceList() {
        deviceListContainer.removeAllViews()
        val devices = DeviceBatteryStore.snapshot()
        if (devices.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = "No Bluetooth devices tracked yet. Start monitoring and connect a device."
                textSize = 14f
                setPadding(0, 8, 0, 8)
            }
            deviceListContainer.addView(emptyView)
            return
        }

        val density = resources.displayMetrics.density
        val pad = (8 * density).toInt()
        for (device in devices) {
            val levelText = device.batteryLevel?.let { "$it%" } ?: "N/A"
            val statusText = if (device.connected) "Connected" else "Disconnected"
            val timeText = timeFormat.format(Date(device.lastUpdatedMs))
            val alertText = if (device.notifiedLow) " [Low alert sent]" else ""
            val customThreshold = Prefs.getDeviceThreshold(this, device.mac)
            val effectiveThreshold = customThreshold ?: Prefs.getThreshold(this)
            val thresholdLabel = if (customThreshold != null) "Custom" else "Default"

            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, pad, 0, pad)
            }

            val infoView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                text = "${device.name} ($statusText)$alertText\n" +
                    "MAC: ${device.mac}  |  Battery: $levelText  |  Updated: $timeText\n" +
                    "Alert: < $effectiveThreshold% ($thresholdLabel)"
                textSize = 13f
                setPadding(0, 0, pad, 0)
            }

            val configBtn = Button(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "Set Alert"
                setOnClickListener { showDeviceThresholdDialog(device) }
            }

            rowLayout.addView(infoView)
            rowLayout.addView(configBtn)
            deviceListContainer.addView(rowLayout)
        }
    }

    private fun showDeviceThresholdDialog(device: DeviceBatteryState) {
        val defaultThreshold = Prefs.getThreshold(this)
        val currentThreshold = Prefs.getEffectiveThreshold(this, device.mac)
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (8 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
        }
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(2))
            setText(currentThreshold.toString())
            setSelection(text.length)
        }
        container.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Alert for ${device.name}")
            .setMessage("Notify when battery drops below this % (default: $defaultThreshold%).")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim().toIntOrNull()
                if (value == null || value !in 1..99) {
                    Toast.makeText(
                        this,
                        "Enter a threshold between 1 and 99.",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Prefs.setDeviceThreshold(this, device.mac, value)
                    renderDeviceList()
                    Toast.makeText(
                        this,
                        "Alert for ${device.name} set to < $value%",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNeutralButton("Use Default") { _, _ ->
                Prefs.clearDeviceThreshold(this, device.mac)
                renderDeviceList()
                Toast.makeText(
                    this,
                    "${device.name} reset to default (< $defaultThreshold%)",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun requestIgnoreBatteryOptimizations() {
        val pm = getSystemService(PowerManager::class.java)
        val ignoring = pm?.isIgnoringBatteryOptimizations(packageName) == true
        if (!ignoring) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to general settings list.
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun openNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun openAppSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Unable to open settings.", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val REQ_INITIAL = 100
        private const val REQ_BLUETOOTH = 101
        private const val REQ_NOTIFICATIONS = 102
    }
}
