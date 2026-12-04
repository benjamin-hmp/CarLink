package com.carlink.app.duke

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors

/** A foreground, one-shot reading from a paired Bluetooth Classic ELM327 adapter. */
class DukeDiagnosticsActivity : Activity() {
    private lateinit var devices: LinearLayout
    private lateinit var status: TextView
    private lateinit var cancel: Button
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var socket: BluetoothSocket? = null
    private val timeout = Runnable { finishReading("Hết thời gian đọc. Kiểm tra bộ đọc và bật khóa xe rồi thử lại.") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val scroll = ScrollView(this).apply { fitsSystemWindows = true; addView(column) }
        setContentView(scroll)
        column.addView(TextView(this).apply { text = "Đọc ECU · Duke 390"; textSize = 24f })
        column.addView(TextView(this).apply {
            text = "Khi xe đã đỗ, bật khóa và chọn đúng bộ đọc ELM327 Bluetooth Classic đã ghép đôi. Cần cáp tương thích với xe."
        })
        column.addView(Button(this).apply {
            text = "Ghép bộ đọc trong Bluetooth"
            setOnClickListener { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        })
        devices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(devices)
        status = TextView(this).apply { textSize = 18f; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        column.addView(status)
        cancel = Button(this).apply { text = "Hủy đọc"; visibility = View.GONE; setOnClickListener { finishReading("Đã hủy.") } }
        column.addView(cancel)
        column.addView(Button(this).apply { text = "Về hồ sơ xe"; setOnClickListener { finish() } })
    }

    override fun onResume() { super.onResume(); listDevices() }

    @SuppressLint("MissingPermission")
    private fun listDevices() {
        devices.removeAllViews()
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            devices.addView(Button(this).apply {
                text = "Cho phép kết nối Bluetooth"
                setOnClickListener { requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1) }
            })
            return
        }
        try {
            val adapter = getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter?.isEnabled != true) { status.text = "Hãy bật Bluetooth trên màn hình."; return }
            val paired = adapter.bondedDevices.filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }.sortedBy { it.name }
            if (paired.isEmpty()) status.text = "Chưa có bộ đọc Bluetooth Classic đã ghép đôi."
            for (device in paired) devices.addView(Button(this).apply {
                text = "${device.name ?: "Bluetooth"} · ${device.address.takeLast(5)}"
                setOnClickListener { read(device) }
            })
        } catch (_: SecurityException) { status.text = "Cần cấp quyền thiết bị ở gần." }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 1) listDevices()
    }

    @SuppressLint("MissingPermission")
    private fun read(device: BluetoothDevice) {
        if (socket != null) return
        val link = try {
            device.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"))
        } catch (_: IOException) { status.text = "Không mở được cổng Bluetooth của bộ đọc."; return }
        catch (_: SecurityException) { status.text = "Cần cấp quyền thiết bị ở gần."; return }
        socket = link
        status.text = "Đang kết nối và đọc ECU…"
        devices.visibility = View.GONE
        cancel.visibility = View.VISIBLE
        main.postDelayed(timeout, 30_000L)
        worker.execute {
            val message = try {
                link.connect()
                ElmDiagnostics(link.inputStream, link.outputStream).read()
            } catch (failure: IOException) {
                "Đọc ECU thất bại: ${failure.localizedMessage.orEmpty()}"
            } catch (_: SecurityException) { "Quyền Bluetooth đã bị thu hồi." }
            main.post { if (socket === link) finishReading(message) }
        }
    }

    private fun finishReading(message: String) {
        main.removeCallbacks(timeout)
        val old = socket
        socket = null
        try { old?.close() } catch (_: IOException) { /* Already disconnected. */ }
        devices.visibility = View.VISIBLE
        cancel.visibility = View.GONE
        status.text = message
    }

    override fun onStop() {
        if (socket != null) finishReading("Đã dừng đọc khi rời màn hình.")
        super.onStop()
    }

    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
