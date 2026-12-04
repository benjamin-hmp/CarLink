package com.carlink.app.ui.settings

import android.app.Application
import android.content.Context
import com.carlink.core.settings.AdvancedSetting
import com.carlink.core.settings.EngineAccess
import com.carlink.core.settings.Overrides
import com.shilapi.xcertplay.AirPlayPersistence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TouchResponseMeasurementsTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val profile = ResponseProfile(60, 75, VideoTiming.DIRECT)

    @Test fun latencyPresetUsesTheCarPlayWritersAndPreservesFrameRateAndScale() {
        val access = EngineAccess(app)
        val actions = object : SettingsActions {
            override fun setAdvanced(setting: AdvancedSetting, value: String) {
                if (setting.id == "cp_direct_output") assertEquals(Overrides.PICTURE, setting.overrides)
                writeEngineValue(access, setting, value)
            }
        }
        app.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE).edit().putBoolean("smooth_video", true).apply()
        AirPlayPersistence.saveFps(app, 60)
        AirPlayPersistence.saveDisplayScalePercent(app, 75)
        actions.setLowTouchLatency(true)
        assertTrue(AirPlayPersistence.loadDirectVideoOutput(app))
        assertFalse(AirPlayPersistence.loadSmoothVideo(app))
        actions.setLowTouchLatency(false)
        assertFalse(AirPlayPersistence.loadDirectVideoOutput(app))
        assertFalse(AirPlayPersistence.loadSmoothVideo(app))
        assertEquals(60, AirPlayPersistence.loadFps(app))
        assertEquals(75, AirPlayPersistence.loadDisplayScalePercent(app))
    }

    @Test fun actualCameraRateAndFrameDifferenceDetermineElapsedTime() {
        assertNull(CameraTrial.from(profile, 0.0, 1, 2))
        assertNull(CameraTrial.from(profile, Double.NaN, 1, 2))
        assertNull(CameraTrial.from(profile, 120.0, 8, 7))
        assertNull(CameraTrial.from(profile, 120.0, -1, 2))
        val trial = CameraTrial.from(profile, 240.0, 100, 106)!!
        assertEquals(25.0, trial.elapsedMs, 0.001)
        assertEquals(1000.0 / 240, trial.frameMs, 0.001)
        assertEquals(0.0, CameraTrial.from(profile, 120.0, 100, 100)!!.elapsedMs, 0.001)
    }

    @Test fun measurementsSurviveReopeningAndCompareOnlyMatchingSettings() {
        val prefs = app.getSharedPreferences("test_camera", Context.MODE_PRIVATE)
        val store = TouchResponseMeasurements(prefs)
        assertTrue(store.load().isEmpty())
        val standard = profile.copy(timing = VideoTiming.STANDARD)
        store.append(CameraTrial.from(profile, 120.0, 1, 4)!!)
        store.append(CameraTrial.from(standard, 240.0, 10, 34)!!)
        store.append(CameraTrial.from(profile, 240.0, 10, 22)!!)
        val groups = TouchResponseMeasurements(prefs).load().groupBy { it.profile }
        assertEquals(37.5, groups.getValue(profile).medianMs(), 0.001)
        assertEquals(100.0, groups.getValue(standard).medianMs(), 0.001)
    }

    @Test fun missingEngineValuesCannotLabelARecording() {
        val values = mapOf("cp_fps" to "60", "cp_scale" to "75", "cp_direct_output" to "true", "cp_smooth" to "false")
        assertEquals(profile, ResponseProfile.from(values))
        assertNull(ResponseProfile.from(values - "cp_smooth"))
        assertEquals(VideoTiming.PACED, ResponseProfile.from(values + ("cp_smooth" to "true"))?.timing)
    }
}
