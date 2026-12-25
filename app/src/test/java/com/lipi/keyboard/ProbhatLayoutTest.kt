package com.lipi.keyboard

import com.lipi.keyboard.engine.ProbhatLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class ProbhatLayoutTest {

    @Test
    fun digitsAndLayersExist() {
        assertEquals(10, ProbhatLayout.numberRow.size)
        assertEquals("১", ProbhatLayout.numberRow.first().output)
        assertEquals("০", ProbhatLayout.numberRow.last().output)
        assertEquals(3, ProbhatLayout.normalRows.size)
        assertEquals(3, ProbhatLayout.shiftedRows.size)
    }

    @Test
    fun matchesOpenBanglaProbhatMapping() {
        // Verified against OpenBangla Probhat.json: z=য় (normal), Z=য (shifted)
        assertEquals("য়", ProbhatLayout.normalRows[2][0].output)
        assertEquals("য", ProbhatLayout.shiftedRows[2][0].output)
        assertEquals("দ", ProbhatLayout.normalRows[0][0].output)
        assertEquals("ধ", ProbhatLayout.shiftedRows[0][0].output)
        assertEquals("া", ProbhatLayout.normalRows[1][0].output)
        assertEquals("অ", ProbhatLayout.shiftedRows[1][0].output)
    }

    @Test
    fun noDuplicateDandaInExtraKarRow() {
        assertEquals(9, ProbhatLayout.extraKarRow.size)
        assertEquals(0, ProbhatLayout.extraKarRow.count { it.output == "।" })
    }
}
