package com.carlink.app.duke

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Live, explicitly assigned TP630 advertisements. Importing never declares a tyre cold. */
class DukeTpmsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("duke_tp630", MODE_PRIVATE) }
    private val samples = mutableMapOf<String, Pair<Tp630Reading, Long>>()
    private val main = Handler(Looper.getMainLooper())
    private var scanner: BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    private lateinit var rows: LinearLayout
    private lateinit var message: TextView
    private lateinit var importReadings: Button
    private val expire = Runnable { stopScan(); message.text = "Đã hết lượt quét. Quét lại để lấy số đo mới."; redraw() }
    private val permissions get() = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(page) })
        page.addView(TextView(this).apply { textSize = 22f; text = "Cảm biến lốp TP630" })
        page.addView(TextView(this).apply { text = "Quét khi xe đã đỗ. Chạm đúng mã cảm biến để gán bánh trước hoặc bánh sau." })
        page.addView(Button(this).apply { text = "Quét cảm biến"; setOnClickListener {
            if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) startScan()
            else requestPermissions(permissions, 1)
        } })
        message = TextView(this)
        page.addView(message)
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(rows)
        importReadings = Button(this).apply { text = "Dùng hai số đo"; setOnClickListener { returnReadings() } }
        page.addView(importReadings)
        redraw()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 1 && results.isNotEmpty() && results.all { it == PackageManager.PERMISSION_GRANTED }) startScan()
        else message.text = "Để quét cảm biến, cấp quyền vị trí chính xác và thiết bị ở gần."
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        stopScan()
        samples.clear()
        redraw()
        val receiver = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) {
                if (callback !== this) return
                val payload = result.scanRecord?.getManufacturerSpecificData(0x0100) ?: return
                val sample = Tp630Reading.decode(0x0100, payload) ?: return
                samples[sample.id] = sample to (result.timestampNanos / 1_000_000)
                redraw()
            }
            override fun onScanFailed(error: Int) {
                if (callback !== this) return
                stopScan()
                message.text = "Android báo lỗi quét Bluetooth ($error)."
            }
        }
        try {
            scanner = getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            val active = scanner ?: run { message.text = "Hãy bật Bluetooth trên màn hình."; return }
            callback = receiver
            active.startScan(receiver)
            main.postDelayed(expire, 60_000)
            message.text = "Đang tìm gói TP630 trong 60 giây…"
        } catch (_: SecurityException) { stopScan(); message.text = "Cần quyền Bluetooth." }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() {
        main.removeCallbacks(expire)
        val old = callback
        callback = null
        if (old != null) try { scanner?.stopScan(old) } catch (_: SecurityException) {} catch (_: IllegalStateException) {}
        scanner = null
    }

    private fun current(wheel: String): Double? = samples[prefs.getString(wheel, "")]?.let { (reading, time) ->
        reading.bar.takeIf { SystemClock.elapsedRealtime() - time in 0..60_000L }
    }

    private fun redraw() {
        rows.removeAllViews()
        for ((reading, _) in samples.values.sortedBy { it.first.id }) {
            val wheel = when (reading.id) { prefs.getString("front", "") -> "Trước"; prefs.getString("rear", "") -> "Sau"; else -> "Chọn bánh" }
            rows.addView(Button(this).apply {
                text = "%s · %.2f bar · %s".format(reading.id, reading.bar, wheel)
                setOnClickListener { AlertDialog.Builder(this@DukeTpmsActivity).setTitle(reading.id)
                    .setItems(arrayOf("Bánh trước", "Bánh sau")) { _, index ->
                        val target = if (index == 0) "front" else "rear"
                        val other = if (index == 0) "rear" else "front"
                        val edit = prefs.edit()
                        if (prefs.getString(other, "") == reading.id) edit.remove(other)
                        edit.putString(target, reading.id).apply()
                        redraw()
                    }.show() }
            })
        }
        importReadings.isEnabled = current("front") != null && current("rear") != null
    }

    private fun returnReadings() {
        val front = current("front")
        val rear = current("rear")
        if (front == null || rear == null) { message.text = "Hãy quét lại cả hai bánh."; redraw(); return }
        setResult(RESULT_OK, Intent().putExtra("frontBar", front).putExtra("rearBar", rear))
        finish()
    }

    override fun onStop() { stopScan(); super.onStop() }
}
