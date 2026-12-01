package tw.personal.cwaweather.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.personal.cwaweather.data.Counties

class PlacePickerTest {
    @Test
    fun regionsHoldEveryCountyOnce() {
        val grouped = countyRegions.flatMap { it.second }
        assertEquals(grouped.size, grouped.toSet().size)
        assertEquals(Counties.names.toSet(), grouped.toSet())
    }

    @Test
    fun searchTreatsBothFormsOfTaiAlike() {
        assertTrue("臺北市".matchesQuery("台北"))
        assertTrue("臺北市".matchesQuery(" 臺北 "))
        assertTrue("臺北市".matchesQuery(""))
        assertFalse("新北市".matchesQuery("台北"))
    }
}
