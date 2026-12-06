package com.adoktl.platform.desktop

import com.adoktl.level.LevelParser
import com.adoktl.play.LevelPlayer
import java.io.File

/**
 * Headless smoke test for the new chart/player pipeline.
 * Run with: gradlew :platform:desktop:runDebugCore
 */
fun main(args: Array<String>) {
    val dump = args.contains("--dump")
    val candidates = listOfNotNull(
        args.firstOrNull { !it.startsWith("--") }?.let { File(it) },
        File("I:/Desktop/.New/ADOKTL/.adofai/level.adofai"),
        File(".adofai/level.adofai"),
        File("I:/Desktop/.New/ADOKTL/.adofai/Re_ADOJAS/level.adofai")
    )
    val file = candidates.firstOrNull { it.exists() } ?: run {
        println("No test level found")
        return
    }
    println("Loading ${file.absolutePath}")
    val level = LevelParser.parse(file.readText())
    println("Tiles=${level.angleData.size} bpm=${level.settings.bpm} song=${level.settings.song} actions=${level.actions.size}")
    val player = LevelPlayer(level)
    if (dump) {
        val c = player.chart
        fun Double.fmt() = "%.6f".format(this)
        println("TIMES=" + c.tileStartTimes.joinToString(",") { it.fmt() })
        println("DURS=" + c.tileDurations.joinToString(",") { it.fmt() })
        println("START=" + c.tileStartAngle.joinToString(",") { (it * 180.0 / Math.PI).fmt() })
        println("TOTAL=" + c.tileTotalAngle.joinToString(",") { (it * 180.0 / Math.PI).fmt() })
        println("BPM=" + c.tileBPM.joinToString(",") { it.fmt() })
        println("CW=" + c.tileIsCW.joinToString(",") { if (it) "1" else "0" })
        println("ANGLES=" + c.tileAngles.joinToString(",") { it.fmt() })
        println("POS=" + (0 until c.count).joinToString(",") { i -> "${c.tileX[i].fmt()},${c.tileY[i].fmt()}" })
        return
    }
    println("timeOrigin=${player.chart.timeOrigin()} duration=${player.chart.totalDuration()}")
    println("first times=${player.chart.tileStartTimes.take(8)}")
    println("first bpm=${player.chart.tileBPM.take(8)}")
    println("first angles=${player.chart.tileTotalAngle.take(8)}")
    println("first start=${player.chart.tileStartAngle.take(8)}")
    player.start(manual = false)
    var lastTile = -1
    for (i in 0..1800) {
        val t = i / 60.0
        player.update(1.0 / 60.0, t)
        if (i % 60 == 0) {
            val s = player.snapshot()
            println(
                "t=${"%.2f".format(s.timeInLevel)} tile=${s.currentTile}/${s.totalTiles} " +
                    "cam=(${"%.2f".format(s.camera.x)},${"%.2f".format(s.camera.y)}) " +
                    "planets=${s.planets.size} tiles=${s.tiles.size} hits=${s.hits.size} " +
                    "trail=${s.trails.values.firstOrNull()?.size ?: 0}"
            )
            if (s.currentTile != lastTile) {
                lastTile = s.currentTile
            }
        }
    }
    println("done, state=${player.state}")
}
