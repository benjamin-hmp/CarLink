package com.carlink.app.duke

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Tp630ReadingTest {
    private val payload = "80EACA108A78E36D0000E60A00005B00".chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun decodesDocumentedAdvertisementWithAndroidCompanyIdRemoved() {
        val actual = requireNotNull(Tp630Reading.decode(0x0100, payload))
        assertEquals("80EACA108A78", actual.id)
        assertEquals(0.28131, actual.bar, 0.000001)
    }

    @Test fun ignoresUnknownAndTruncatedPackets() {
        assertNull(Tp630Reading.decode(0x0001, payload))
        assertNull(Tp630Reading.decode(0x0100, payload.copyOf(6)))
        assertNull(Tp630Reading.decode(0x0100, payload.copyOf().also { it[2] = 0 }))
    }
}
