package com.adoktl.level

import com.adoktl.core.json.ParserX
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class LevelParserPerfTest {

    @Test
    fun parsesEscapesNumbersBomTrailingCommasAndEndSection() {
        val json = """
            \uFEFF{
              "song": "Test \"Quote\" \\ Line\nTab\t\u4E2D",
              "neg": -42,
              "big": 1234567890,
              "sciSmall": 1e-5,
              "sciBig": 2.64e6,
              "arr": [1, -2, 3.5, true, false, null,],
              "stopHere": "ignored",
              "after": 999,
            }
        """.trimIndent().replace("\\uFEFF", "\uFEFF")

        @Suppress("UNCHECKED_CAST")
        val full = ParserX(json).parseValue() as? Map<String, Any?>
        assertNotNull(full)
        assertEquals("Test \"Quote\" \\ Line\nTab\t中", full["song"])
        assertEquals(-42, full["neg"])
        assertEquals(1234567890, full["big"])
        assertEquals(1e-5, full["sciSmall"])
        assertEquals(2.64e6, full["sciBig"])
        assertEquals(listOf(1, -2, 3.5, true, false, null), full["arr"])
        assertEquals(999, full["after"])

        @Suppress("UNCHECKED_CAST")
        val partial = ParserX(json, endSection = "stopHere").parseValue() as? Map<String, Any?>
        assertNotNull(partial)
        assertEquals(null, partial["after"])
        assertEquals("Test \"Quote\" \\ Line\nTab\t中", partial["song"])
    }

    @Test
    fun parsesLargeSyntheticChartQuickly() {
        val sb = StringBuilder(2_000_000)
        sb.append("""{"angleData":[""")
        for (i in 0 until 2000) {
            if (i > 0) sb.append(',')
            sb.append((i * 15) % 360)
        }
        sb.append("""],"settings":{"bpm":180,"song":"PerfTest"},"actions":[""")
        for (i in 0 until 10_000) {
            if (i > 0) sb.append(',')
            sb.append("""{"floor":""")
            sb.append(i % 2000)
            sb.append(""","eventType":"MoveDecorations","duration":1,"tag":"t""")
            sb.append(i % 20)
            sb.append("""","position":[1.5,-2.25],"ease":"OutCubic"}""")
        }
        sb.append("""],"decorations":[]}""")
        val json = sb.toString()

        var parsed: LevelData? = null
        val elapsed = measureTime {
            parsed = LevelParser.parse(json)
        }
        assertNotNull(parsed)
        assertEquals(2000, parsed!!.angleData.size)
        assertEquals(10_000, parsed!!.actions.size)
        assertTrue(elapsed.inWholeMilliseconds < 1500, "Expected fast parse (<1500ms), got ${elapsed.inWholeMilliseconds}ms")
    }
}
