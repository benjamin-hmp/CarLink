package com.carlink.app.duke

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElmRepliesTest {
    @Test fun temperatureRequiresActualPidReply() {
        assertEquals(85, ElmReplies.coolant("SEARCHING...\n41 05 7D"))
        assertNull(ElmReplies.coolant("NO DATA"))
    }

    @Test fun onlyAValidResponseCanMeanNoFaults() {
        assertNull(ElmReplies.codes("NO DATA", true))
        assertNull(ElmReplies.codes("43", false))
        assertNull(ElmReplies.codes("43 02 01 33", true))
        assertNull(ElmReplies.codes("43 01 00 00", true))
        assertEquals(emptyList<String>(), ElmReplies.codes("43 00", true))
        assertEquals(listOf("P0133", "U0123"), ElmReplies.codes("43 01 33 C1 23 00 00", false))
    }

    @Test fun decodesLengthPrefixedMultiframeCanReply() {
        assertEquals(listOf("P0133", "U0123", "C0123", "B0123"),
            ElmReplies.codes("00A\n0: 43 04 01 33 C1 23\n1: 41 23 81 23", true))
    }
}
