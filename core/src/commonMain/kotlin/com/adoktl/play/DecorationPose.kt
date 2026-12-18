package com.adoktl.play

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Camera parameters needed to evaluate world-space & camera-relative decoration poses. */
data class DecorationCamera(
    val x: Double,
    val y: Double,
    val rotationDeg: Double,
    val worldHeight: Double,
    val baseFrustumSize: Double,
    val levelZoom: Double,
    val aspect: Double
)

/** Render-ready evaluated state of one active decoration at `timeInLevel`. */
data class DecorationRenderItem(
    val id: Int,
    val order: Int,
    val kind: DecorationKind,
    val imageIndex: Int,
    val origImageIndex: Int,
    val origWidth: Float,
    val origHeight: Float,
    val textIndex: Int,
    val fontName: String,
    val x: Double,
    val y: Double,
    val angleDeg: Double,
    val scaleX: Double,
    val scaleY: Double,
    val tileRepeatX: Float,
    val tileRepeatY: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val depth: Int,
    val blend: DecorationBlend,
    val masking: DecorationMasking,
    val maskRange: Boolean,
    val maskFront: Int,
    val maskBack: Int,
    val smoothing: Boolean,
    val visible: Boolean,
    val planetLook: DecorationPlanetLook = DecorationPlanetLook.DefaultRed,
    val floorRender: FloorObjectRender? = null,
    val syncFloorDepth: Boolean = false,
    val rawOpacity: Float = 1f,
    val floor: Int = 0
)

/**
 * Evaluates all decorations at a song timestamp `t` using ADOUAC `DecorationPose.cs` math,
 * sorting them into back (`depth >= 0`) and front (`depth < 0`) draw order.
 */
object DecorationPose {

    fun evaluateAll(
        timeline: DecorationTimeline,
        chart: Chart,
        motion: TimelineManager?,
        time: Double,
        cam: DecorationCamera,
        planets: List<PlanetState>,
        outBack: MutableList<DecorationRenderItem>,
        outFront: MutableList<DecorationRenderItem>,
        outMasks: MutableList<DecorationRenderItem>
    ) {
        outBack.clear()
        outFront.clear()
        outMasks.clear()
        if (timeline.count == 0) return

        val halfHeight = cam.worldHeight * 0.5
        val baseHalfHeight = max(0.001, cam.baseFrustumSize * 0.5)
        val pxPerUnit = 1000.0 / max(0.001, cam.baseFrustumSize)
        val camUnityPerTile = pxPerUnit / 100.0
        val lockBaseZoom = max(1e-6, cam.levelZoom / 100.0)
        val lockFactor = (halfHeight / baseHalfHeight) / lockBaseZoom

        for (d in 0 until timeline.count) {
            val info = timeline.infos[d]
            if (info.kind == DecorationKind.PlayerBubble || info.kind == DecorationKind.Particle) continue
            val vis = timeline.evaluate(d, DecorationChannel.Visible, time) > 0.5f
            val masking = DecorationMasking.entries.getOrElse(
                timeline.evaluate(d, DecorationChannel.Masking, time).roundToInt()
            ) { DecorationMasking.None }
            val isMask = masking == DecorationMasking.Mask
            if (!vis && !isMask) continue

            val stick = info.stickToFloor && motion != null && info.floor < chart.count
            var floorX = 0.0
            var floorY = 0.0
            var floorSX = 1.0
            var floorSY = 1.0
            var floorRotDeg = 0.0
            var floorOpacity = 1f
            if (stick) {
                val anim = motion!!.sampleTile(info.floor, time)
                if (anim != null) {
                    floorX = anim.x
                    floorY = anim.y
                    floorSX = anim.scaleX
                    floorSY = anim.scaleY
                    floorRotDeg = anim.rotationRad * 180.0 / PI
                    floorOpacity = anim.opacity.toFloat()
                } else {
                    floorX = chart.tileX.getOrElse(info.floor) { 0.0 }
                    floorY = chart.tileY.getOrElse(info.floor) { 0.0 }
                    val s = chart.positionTrack.scale.getOrElse(info.floor) { 1.0 }
                    floorSX = s
                    floorSY = s
                    floorRotDeg = chart.positionTrack.rotation.getOrElse(info.floor) { 0.0 }
                    floorOpacity = chart.positionTrack.opacity.getOrElse(info.floor) { 1.0 }.toFloat()
                }
            }

            val lf = if (info.lockScale) lockFactor else 1.0
            val placement = DecorationPlacement.entries.getOrElse(
                timeline.evaluate(d, DecorationChannel.Placement, time).roundToInt()
            ) { DecorationPlacement.Tile }
            val pivotX = timeline.evaluate(d, DecorationChannel.PivotX, time).toDouble()
            val pivotY = timeline.evaluate(d, DecorationChannel.PivotY, time).toDouble()
            val posX = timeline.evaluate(d, DecorationChannel.X, time).toDouble()
            val posY = timeline.evaluate(d, DecorationChannel.Y, time).toDouble()

            var px: Double
            var py: Double
            if (placement == DecorationPlacement.Camera || placement == DecorationPlacement.CameraAspect) {
                var sx = posX + pivotX * camUnityPerTile
                val sy = posY + pivotY * camUnityPerTile
                if (placement == DecorationPlacement.CameraAspect) sx /= max(1e-4, cam.aspect)
                val lx = (sx / 20.0) * (2.0 * halfHeight * cam.aspect)
                val ly = (sy / 20.0) * (2.0 * halfHeight)
                val (rx, ry) = rotateDeg(lx, ly, cam.rotationDeg)
                px = cam.x + rx
                py = cam.y + ry
            } else {
                var p0x = posX
                var p0y = posY
                val planetSlot = placement.ordinal - DecorationPlacement.RedPlanet.ordinal
                if (planetSlot in 0..2) {
                    val ps = planets.firstOrNull { it.id == planetSlot } ?: planets.getOrNull(planetSlot)
                    if (ps != null) {
                        p0x += ps.x
                        p0y += ps.y
                    }
                }
                if (stick) {
                    p0x += floorX - timeline.evaluate(d, DecorationChannel.StartX, time).toDouble()
                    p0y += floorY - timeline.evaluate(d, DecorationChannel.StartY, time).toDouble()
                }
                val parX = timeline.evaluate(d, DecorationChannel.ParallaxX, time).toDouble()
                val parY = timeline.evaluate(d, DecorationChannel.ParallaxY, time).toDouble()
                px = (cam.x - p0x) * parX + p0x
                py = (cam.y - p0y) * parY + p0y
            }
            px += timeline.evaluate(d, DecorationChannel.ParallaxOffsetX, time).toDouble() * lf * info.scaleMultiplier
            py += timeline.evaluate(d, DecorationChannel.ParallaxOffsetY, time).toDouble() * lf * info.scaleMultiplier

            var angle = info.startRotation.toDouble() + timeline.evaluate(d, DecorationChannel.Rotation, time).toDouble()
            if (stick) angle += floorRotDeg
            else if (info.lockRotation) angle += cam.rotationDeg

            val scX = timeline.evaluate(d, DecorationChannel.ScaleX, time).toDouble()
            val scY = timeline.evaluate(d, DecorationChannel.ScaleY, time).toDouble()
            val factorX = lf * floorSX
            val factorY = lf * floorSY
            val cropX = timeline.evaluate(d, DecorationChannel.CropPivotX, time).toDouble()
            val cropY = timeline.evaluate(d, DecorationChannel.CropPivotY, time).toDouble()
            val (offRotX, offRotY) = rotateDeg(
                scX * factorX * info.scaleMultiplier * (pivotX + cropX),
                scY * factorY * info.scaleMultiplier * (pivotY + cropY),
                angle
            )

            val r = timeline.evaluate(d, DecorationChannel.ColorR, time)
            val g = timeline.evaluate(d, DecorationChannel.ColorG, time)
            val b = timeline.evaluate(d, DecorationChannel.ColorB, time)
            val ca = timeline.evaluate(d, DecorationChannel.ColorA, time)
            val op = timeline.evaluate(d, DecorationChannel.Opacity, time)
            val floorRender = if (info.kind == DecorationKind.Floor) timeline.evaluateFloorObject(d, time) else null
            val floorColorAlpha = floorRender?.colorAlpha ?: 1f
            val alpha = when (info.kind) {
                DecorationKind.Planet -> (if (vis) ca * op * floorOpacity else 0f).coerceIn(0f, 1f)
                DecorationKind.Floor -> (if (vis) op.coerceIn(0f, 1f) * floorColorAlpha * floorOpacity else 0f).coerceIn(0f, 1f)
                else -> (ca * op * floorOpacity).coerceIn(0f, 1f)
            }
            val rawFloorOp = (if (vis) op * floorOpacity else 0f).coerceAtLeast(0f)
            val glowVisible = info.kind == DecorationKind.Floor && floorRender?.glowEnabled == true &&
                rawFloorOp > 0.0005f && ((floorRender.glowColor ushr 24) and 0xFF) > 0
            val planetLook = if (info.kind == DecorationKind.Planet) {
                DecorationPlanetLook.entries.getOrElse(
                    timeline.evaluate(d, DecorationChannel.PlanetLook, time).roundToInt()
                ) { info.planetLook }
            } else info.planetLook
            val depth = if (info.syncFloorDepth) 0 else timeline.evaluate(d, DecorationChannel.Depth, time).roundToInt()

            val item = DecorationRenderItem(
                id = d,
                order = info.order,
                kind = info.kind,
                imageIndex = timeline.evaluate(d, DecorationChannel.Image, time).roundToInt(),
                origImageIndex = timeline.evaluate(d, DecorationChannel.OriginalImage, time).roundToInt(),
                origWidth = timeline.evaluate(d, DecorationChannel.OriginalWidth, time),
                origHeight = timeline.evaluate(d, DecorationChannel.OriginalHeight, time),
                textIndex = timeline.evaluate(d, DecorationChannel.Text, time).roundToInt(),
                fontName = info.fontName,
                x = px + offRotX,
                y = py + offRotY,
                angleDeg = angle,
                scaleX = scX * factorX * info.scaleMultiplier,
                scaleY = scY * factorY * info.scaleMultiplier,
                tileRepeatX = info.tileX,
                tileRepeatY = info.tileY,
                r = r,
                g = g,
                b = b,
                a = alpha,
                depth = depth,
                blend = info.blend,
                masking = masking,
                maskRange = timeline.evaluate(d, DecorationChannel.MaskRange, time) > 0.5f,
                maskFront = timeline.evaluate(d, DecorationChannel.MaskFront, time).roundToInt(),
                maskBack = timeline.evaluate(d, DecorationChannel.MaskBack, time).roundToInt(),
                smoothing = info.smoothing,
                visible = vis && (alpha > 0.0005f || glowVisible),
                planetLook = planetLook,
                floorRender = floorRender,
                syncFloorDepth = info.syncFloorDepth,
                rawOpacity = rawFloorOp,
                floor = info.floor
            )

            if (isMask && vis) outMasks.add(item)
            if (item.visible && !isMask) {
                if (!info.syncFloorDepth && depth >= 0) outBack.add(item) else outFront.add(item)
            }
        }

        // Higher depth draws behind lower depth; equal depth preserves declaration order (earlier covers later).
        val orderCmp = Comparator<DecorationRenderItem> { a, b ->
            val dc = b.depth.compareTo(a.depth)
            if (dc != 0) dc else b.order.compareTo(a.order)
        }
        outBack.sortWith(orderCmp)
        outFront.sortWith(orderCmp)
    }

    private fun rotateDeg(x: Double, y: Double, deg: Double): Pair<Double, Double> {
        val rad = deg * PI / 180.0
        val c = cos(rad)
        val s = sin(rad)
        return (x * c - y * s) to (x * s + y * c)
    }
}
