package com.pomni.app.ui.edit

import androidx.compose.ui.graphics.Color
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.theme.UrgencyColors
import org.junit.Assert.assertEquals
import org.junit.Test

class Stage2HelpersTest {

    @Test
    fun `hours and minutes ranges cover full day with one minute step`() {
        assertEquals((0..23).toList(), hours24())
        assertEquals((0..59).toList(), minutes60())
        assertEquals(0, combineHourMinute(0, 0))
        assertEquals(1439, combineHourMinute(23, 59))
    }

    @Test
    fun `urgency colors map to plan palette`() {
        assertEquals(Color(0xFF1E4A8C), UrgencyColors.spec(Urgency.NORMAL).content)
        assertEquals(Color(0xFF7A5408), UrgencyColors.spec(Urgency.IMPORTANT).content)
        assertEquals(Color(0xFF8C1E1E), UrgencyColors.spec(Urgency.URGENT).content)
    }
}
