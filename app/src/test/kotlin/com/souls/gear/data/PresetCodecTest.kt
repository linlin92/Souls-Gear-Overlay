package com.souls.gear.data

import com.souls.gear.core.BoardKey
import com.souls.gear.core.Calibration
import com.souls.gear.core.NRect
import com.souls.gear.core.Preset
import com.souls.gear.core.Slot
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PresetCodecTest {
    private val b = BoardKey("AGI", 1)

    @Test fun heroLabelRoundTrips() {
        val p = Preset("1", "Blue", mapOf(b to setOf(Slot(0, 0), Slot(1, 2))), mapOf(b to mapOf(Slot(1, 2) to "Benzel")))
        val back = PresetCodec.decode(JSONObject(PresetCodec.encode(p).toString()))
        assertEquals(p, back)
        assertEquals("Benzel", back.heroLabel(b, Slot(1, 2)))
        assertEquals("", back.heroLabel(b, Slot(0, 0)))
    }

    @Test fun olderSavesWithoutHeroesLoadWithEmptyLabels() {
        val boards = """{"id":"1","name":"Old","boards":[{"filter":"INT","page":0,"slots":["0,1"]}]}"""
        val p = PresetCodec.decode(JSONObject(boards))
        assertEquals(setOf(Slot(0, 1)), p.slotsOn(BoardKey.LEGACY))
        assertEquals("", p.heroLabel(BoardKey.LEGACY, Slot(0, 1)))
        val flat = PresetCodec.decode(JSONObject("""{"id":"2","name":"Flat","slots":["1,1"]}"""))
        assertEquals(setOf(Slot(1, 1)), flat.slotsOn(BoardKey.LEGACY))
        assertEquals(emptyMap<BoardKey, Map<Slot, String>>(), flat.heroes)
    }

    @Test fun calibrationPersistsAndOldSavesGetReplaceDefaults() {
        val c = Calibration(Calibration.DEFAULT.grid, Calibration.DEFAULT.ocr, NRect(0.1f, 0.6f, 0.9f, 0.7f), NRect(0.5f, 0.5f, 0.8f, 0.55f))
        val o = JSONObject().also { PresetCodec.encodeCalibration(c, it) }
        assertEquals(c, PresetCodec.decodeCalibration(JSONObject(o.toString())))

        val old = JSONObject(o.toString()).also { it.remove("rgrid"); it.remove("rocr") }
        val d = PresetCodec.decodeCalibration(old)
        assertEquals(c.grid, d.grid)
        assertEquals(Calibration.DEFAULT.replaceGrid, d.replaceGrid)
        assertEquals(Calibration.DEFAULT.replaceOcr, d.replaceOcr)
        assertEquals(Calibration.DEFAULT, PresetCodec.decodeCalibration(JSONObject("{}")))
    }
}
