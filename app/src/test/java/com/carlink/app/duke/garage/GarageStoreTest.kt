package com.carlink.app.duke.garage

import android.app.Application
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class GarageStoreTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test fun manualAndSensorReadingsRetainSourceAndDuplicateSaveIsIdempotent() {
        val reading = GarageEntry(GarageKind.PRESSURE, front = coldBar("2,15"), rear = coldBar("0"), frontBle = true)
        GarageStore(app).use {
            it.add(reading)
            it.add(reading)
        }
        GarageStore(app).use { assertEquals(listOf(reading), it.entries()) }
        assertNull(coldBar("-2"))
        assertNull(coldBar("NaN"))
    }

    @Test fun rainAndWashStayDueUntilServiceAndNewWetEventsReopenTheReminder() {
        GarageStore(app).use { db ->
            val rain = GarageEntry(GarageKind.RAIN, time = 1)
            val wash = GarageEntry(GarageKind.WASH, time = 2)
            val done = GarageEntry(GarageKind.CHAIN_DONE, time = 3)
            db.add(rain)
            db.add(wash)
            assertEquals(wash, pendingChain(db.entries()))
            db.add(done)
            assertNull(pendingChain(db.entries()))
            val next = GarageEntry(GarageKind.RAIN, time = 4)
            db.add(next)
            assertEquals(next, pendingChain(db.entries()))
        }
    }

    @Test fun receiptIsCopiedOnceAndRemovedWithOnlyItsOwnRecord() {
        val uri = Uri.parse("content://garage-test/receipt")
        val original = byteArrayOf(4, 8, 15, 16, 23, 42)
        shadowOf(app.contentResolver).registerInputStream(uri, ByteArrayInputStream(original))
        GarageStore(app).use { db ->
            val part = GarageEntry(GarageKind.PART, title = "Lọc", reference = "123", size = "M6", note = "Lần thay đầu")
            db.add(part, uri)
            db.add(part, uri)
            val saved = db.entries().single()
            assertEquals(part.copy(photoMime = "image/*"), saved)
            assertArrayEquals(original, db.photo(saved.id).readBytes())
            db.remove(saved)
            assertFalse(db.photo(saved.id).exists())
            assertTrue(db.entries().isEmpty())
        }
    }
}
