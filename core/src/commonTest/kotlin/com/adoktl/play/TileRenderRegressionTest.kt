package com.adoktl.play

import com.adoktl.engine.TileMeshGenerator
import com.adoktl.level.LevelParser
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TileRenderRegressionTest {

    @Test
    fun meshGeneratorCenteredFanUvsAndStyles() {
        val standard = TileMeshGenerator.generateTileMesh(-180.0, 0.0, false, "Standard")
        assertTrue(standard.vertices.isNotEmpty())
        assertEquals(0f, standard.vertices[0])
        assertEquals(0f, standard.vertices[1])
        assertEquals(1f, standard.uvs[1], "center vertex uv.y must be 1")

        // Outer ring has black color (0f) and uv.y = 0f; inner ring has white color (1f) and uv.y in (0, 0.5]
        var sawOuter = false
        var sawInnerEdge = false
        val vertCount = standard.vertices.size / 3
        for (v in 0 until vertCount) {
            val r = standard.colors[v * 3]
            val uvy = standard.uvs[v * 2 + 1]
            if (r == 0f && uvy == 0f) sawOuter = true
            if (r == 1f && uvy > 0f && uvy <= 0.5f) sawInnerEdge = true
        }
        assertTrue(sawOuter, "Standard mesh must have outer vertices with uv.y=0")
        assertTrue(sawInnerEdge, "Standard mesh must have inner edge vertices with uv.y in (0, 0.5]")

        // Basic/Neon expansion vs Standard
        val neon = TileMeshGenerator.generateTileMesh(-180.0, 0.0, false, "Neon")
        fun maxAbsXY(verts: FloatArray): Pair<Float, Float> {
            var mx = 0f
            var my = 0f
            for (i in verts.indices step 3) {
                mx = maxOf(mx, abs(verts[i]))
                my = maxOf(my, abs(verts[i + 1]))
            }
            return mx to my
        }
        val (sx, sy) = maxAbsXY(standard.vertices)
        val (nx, ny) = maxAbsXY(neon.vertices)
        assertTrue(nx > sx + 0.015f && ny > sy + 0.015f, "Neon mesh must expand by +0.02/+0.025")

        // Minimal matches Standard length and Neon expanded width (src-320 scrFloor.cs)
        val minimal = TileMeshGenerator.generateTileMesh(-180.0, 0.0, false, "Minimal")
        val (mx, my) = maxAbsXY(minimal.vertices)
        assertEquals(sx, mx, 1e-4f, "Minimal length must match Standard")
        assertEquals(ny, my, 1e-4f, "Minimal width must match Neon/Basic expanded width")

        // MidSpin must have both outer (0f, uv.y=0) and inner (1f, uv.y in (0,1]) vertices
        val midspin = TileMeshGenerator.generateTileMesh(-180.0, 0.0, true, "Neon")
        var midOuter = false
        var midInner = false
        var midCenter = false
        for (v in 0 until midspin.vertices.size / 3) {
            val r = midspin.colors[v * 3]
            val uvy = midspin.uvs[v * 2 + 1]
            if (r == 0f && uvy == 0f) midOuter = true
            if (r == 1f && uvy > 0f && uvy < 1f) midInner = true
            if (r == 1f && uvy == 1f) midCenter = true
        }
        assertTrue(midOuter && midInner && midCenter, "MidSpin mesh must have outer, inner, and center UVs")

        // Gems uses a 4-vertex textured sprite quad (6 indices) matching gem_floorMesh.png UVs [0..1]
        val gems = TileMeshGenerator.generateTileMesh(-180.0, 0.0, false, "Gems")
        assertEquals(12, gems.vertices.size, "Gems mesh must be a 4-vertex quad")
        assertEquals(6, gems.indices.size, "Gems mesh must have 6 quad indices")
        assertEquals(8, gems.uvs.size, "Gems mesh must provide 0..1 quad UVs")

        // Neon2 shares Neon expanded mesh dimensions for Multitap (taps=2) tiles
        val neon2 = TileMeshGenerator.generateTileMesh(-180.0, 0.0, false, "Neon2")
        val (n2x, n2y) = maxAbsXY(neon2.vertices)
        assertEquals(nx, n2x, 1e-4f, "Neon2 width must match Neon")
        assertEquals(ny, n2y, 1e-4f, "Neon2 length must match Neon")
    }

    @Test
    fun colorTrackDoesNotOverwriteEarlierTiles() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "trackStyle": "Standard",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 3, "eventType": "ColorTrack", "trackStyle": "Neon", "trackColor": "ff0000" }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val chart = Chart(level)
        val cm = TileColorManager(level, chart)

        for (i in 0..2) {
            val c = cm.getColor(i, 0.0)
            assertEquals("Standard", c.style, "Tile $i before ColorTrack must stay Standard")
            assertEquals(0xdebb7b, c.fill, "Tile $i before ColorTrack must keep settings.trackColor")
        }
        for (i in 3 until chart.count) {
            val c = cm.getColor(i, 0.0)
            assertEquals("Neon", c.style, "Tile $i from floor 3 onward must be Neon")
            assertEquals(0xff0000, c.bg, "Neon tile $i bg must carry trackColor")
        }
    }

    @Test
    fun snapshotLayerZStrictlyDecreasesAndTexSeedIsNonInteger() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "trackColor": "debb7b",
                "secondaryTrackColor": "ffffff",
                "trackStyle": "Standard",
                "backgroundColor": "000000"
              },
              "angleData": [0, 0, 0, 0, 0, 0, 0, 0]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        player.start(manual = false)
        player.update(0.016, 0.016)
        val snap = player.snapshot(0.016)

        assertTrue(snap.tiles.size >= 4)
        for (k in 1 until snap.tiles.size) {
            assertTrue(
                snap.tiles[k - 1].layerZ > snap.tiles[k].layerZ,
                "Lower tile ID must have higher layerZ"
            )
        }
        val nonIntegerSeeds = snap.tiles.count { it.texSeed > 0f && it.texSeed != kotlin.math.floor(it.texSeed) }
        assertTrue(nonIntegerSeeds > 0, "Standard tiles must have non-integer texSeed for texture rotation")
    }

    @Test
    fun iconsSupportDoubleRabbitCheckpointOutlinesHideAndNeon2Multitap() {
        val json = """
            {
              "settings": {
                "bpm": 120,
                "countdownTicks": 0,
                "separateCountdownTime": false,
                "trackStyle": "Neon",
                "floorIconOutlines": true
              },
              "angleData": [0, 0, 0, 0, 0, 0],
              "actions": [
                { "floor": 1, "eventType": "SetSpeed", "speedType": "Multiplier", "bpmMultiplier": 2.5 },
                { "floor": 2, "eventType": "Checkpoint" },
                { "floor": 2, "eventType": "Multitap", "taps": 2 },
                { "floor": 3, "eventType": "ColorTrack", "floorIconOutlines": false, "justThisTile": true },
                { "floor": 3, "eventType": "Twirl" },
                { "floor": 4, "eventType": "Hide", "hideTileIcon": true },
                { "floor": 4, "eventType": "Twirl" }
              ]
            }
        """.trimIndent()
        val level = LevelParser.parse(json)
        val player = LevelPlayer(level)
        val icons = FloorIconResolver.resolve(level, player.chart)

        assertEquals(16, icons[1].type, "2.5x speed must resolve DoubleRabbit (16)")
        assertTrue(icons[1].outline, "settings.floorIconOutlines=true must enable outline")
        assertEquals(17, icons[2].type, "Checkpoint event must resolve Checkpoint (17)")
        assertTrue(icons[2].outline)
        assertTrue(!icons[3].outline, "justThisTile ColorTrack floorIconOutlines=false must disable outline on floor 3")
        assertEquals(0, icons[4].type, "Hide(hideTileIcon=true) must hide tile icon")

        val snapStart = player.snapshot(0.0, includeTrails = false)
        assertEquals("Neon2", snapStart.tiles[2].trackStyle, "Multitap taps=2 on Neon must use Neon2")

        // After advancing past floor 1, the SetSpeed icon turns gray (23 for DoubleRabbit) with outline cleared.
        player.seekToLevelTime(player.chart.tileStartTimes[2] + 0.05)
        val snapPassed = player.snapshot(0.0, includeTrails = false)
        assertEquals(23, snapPassed.tiles[1].iconType, "Passed DoubleRabbit must become gray slice 23")
        assertTrue(!snapPassed.tiles[1].iconOutline, "Gray speed icon must not draw outline")
    }
}
