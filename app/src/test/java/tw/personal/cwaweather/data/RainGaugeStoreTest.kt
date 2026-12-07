package tw.personal.cwaweather.data

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RainGaugeStoreTest {
    private val file = Files.createTempDirectory("store").resolve("rain-gauges.txt").toFile()

    @Test
    fun nothingKeptReadsAsNull() {
        assertNull(RainGaugeStore(file).read())
    }

    @Test
    fun keptListSurvivesANewStore() {
        val kept = KeptRainGauges(1234L, listOf(RainGauge("466920", Coordinates(25.037658, 121.514853))))
        RainGaugeStore(file).save(kept)
        assertEquals(kept, RainGaugeStore(file).read())
    }

    @Test
    fun aDamagedFileReadsAsNull() {
        file.writeText("not a time\n")
        assertNull(RainGaugeStore(file).read())
    }
}
