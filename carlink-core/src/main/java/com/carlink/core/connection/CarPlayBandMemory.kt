package com.carlink.core.connection

import android.content.Context
import com.carlink.core.detect.KnownPhones
import com.shilapi.xcertplay.AirPlayPersistence

/** The Wi-Fi Direct band that actually carried a picture for each known iPhone. */
internal class CarPlayBandMemory(private val context: Context) {
    private val prefs = context.getSharedPreferences("carlink_carplay_bands", Context.MODE_PRIVATE)
    private var unconfirmedHintFor: String? = null

    // Older installations have only DiPlay's preference. Keep that choice when first taking
    // ownership of it, so a session hint (including one left by a process death) never becomes a user pin.
    fun driverChannel(): Int = if (prefs.contains(DRIVER_CHANNEL)) prefs.getInt(DRIVER_CHANNEL, 0)
        else AirPlayPersistence.loadWifiP2pPreferredChannel(context)

    fun setDriverChannel(channel: Int) {
        prefs.edit().putInt(DRIVER_CHANNEL, channel).apply()
        AirPlayPersistence.saveWifiP2pPreferredChannel(context, channel)
    }

    /** Applies to the next host launch. A retry that never confirmed the hint uses normal Auto. */
    fun begin(address: String?): Boolean {
        val driver = driverChannel()
        val phone = address?.takeIf { it.isNotBlank() }?.let { KnownPhones.normalize(it) }
        val hint = if (driver == 0 && phone != null && phone != unconfirmedHintFor) prefs.getInt(phone, 0) else 0
        if (hint != 0) {
            prefs.edit().putInt(DRIVER_CHANNEL, driver).apply()
            unconfirmedHintFor = phone
        }
        AirPlayPersistence.saveWifiP2pPreferredChannel(context, if (hint != 0) hint else driver)
        return hint != 0
    }

    fun confirm(address: String, frequencyMHz: Int?) {
        if (address.isBlank()) return
        val phone = KnownPhones.normalize(address)
        if (unconfirmedHintFor == phone) unconfirmedHintFor = null
        val band = when (frequencyMHz ?: return) {
            in 2400..2500 -> -2
            in 4900..5895 -> -5
            else -> return
        }
        if (prefs.getInt(phone, 0) != band) prefs.edit().putInt(phone, band).apply()
    }

    fun restoreDriverChannel() {
        if (prefs.contains(DRIVER_CHANNEL)) AirPlayPersistence.saveWifiP2pPreferredChannel(context, driverChannel())
    }

    fun forget(address: String) {
        prefs.edit().remove(KnownPhones.normalize(address)).apply()
    }

    private companion object {
        const val DRIVER_CHANNEL = "driver_channel"
    }
}
