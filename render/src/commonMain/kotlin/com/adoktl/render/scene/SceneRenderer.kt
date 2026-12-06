package com.adoktl.render.scene

import com.adoktl.engine.MeshData
import com.adoktl.engine.TileMeshGenerator
import com.adoktl.math.Mat4
import com.adoktl.play.FrameSnapshot
import com.adoktl.play.PlanetState
import com.adoktl.play.TileRenderInfo
import com.adoktl.render.gfx.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Backend-independent game scene renderer. It turns a [FrameSnapshot] into
 * pipelines/buffers/draw calls; the platform backend only knows [GfxDevice].
 */
class SceneRenderer(private val device: GfxDevice) {

    private val tilePipeline: GfxPipeline
    private val spritePipeline: GfxPipeline
    private val trailPipeline: GfxPipeline
    private val flashPipeline: GfxPipeline
    private val holdPipeline: GfxPipeline

    private val tileBatches = HashMap<String, TileBatch>()
    private val holdMeshes = HashMap<Int, GfxMesh>()
    private val planetMesh: GfxMesh
    private val flashMesh: GfxMesh
    private val identity = Mat4.identity()

    var assets: SceneAssets = SceneAssets()
        private set

    fun setAssets(value: SceneAssets) {
        assets = value
    }
    private val trailVertices = TrailBuilder.FloatList(16384)
    private val trailIndices = TrailBuilder.IntList(8192)
    private var trailVertexBuffer: GfxBuffer? = null
    private var trailIndexBuffer: GfxBuffer? = null

    private val viewProj = FloatArray(16)
    private val ortho = FloatArray(16)
    private val view = FloatArray(16)
    private val rotation = FloatArray(16)
    private val translation = FloatArray(16)
    private val planetInstances = FloatArray(8 * 20)
    private val tmpMat = FloatArray(16)
    private var planetInstanceBuffer: GfxBuffer? = null

    private var viewportWidth = 1
    private var viewportHeight = 1

    init {
        tilePipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.TILE,
                vertexLayout = TILE_VERTEX_LAYOUT,
                instanceLayout = TILE_INSTANCE_LAYOUT,
                blend = GfxBlendMode.ALPHA,
                depthTest = true,
                depthWrite = true
            )
        )
        spritePipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.SPRITE,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = SPRITE_INSTANCE_LAYOUT,
                blend = GfxBlendMode.ALPHA,
                depthTest = false,
                depthWrite = false
            )
        )
        trailPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.TRAIL,
                vertexLayout = TRAIL_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.PREMULTIPLIED,
                depthTest = false,
                depthWrite = false
            )
        )
        flashPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.FLASH,
                vertexLayout = FLASH_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.ALPHA,
                depthTest = false,
                depthWrite = false
            )
        )
        holdPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.HOLD,
                vertexLayout = HOLD_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.ALPHA,
                depthTest = false,
                depthWrite = false
            )
        )
        planetMesh = createPlanetMesh()
        flashMesh = createFlashMesh()
        planetInstanceBuffer = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.INSTANCE, GfxBufferUsage.DYNAMIC, planetInstances.size * 4)
        )
    }

    fun beginFrame(width: Int, height: Int, clear: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        device.beginFrame(
            GfxViewport(0, 0, viewportWidth, viewportHeight),
            GfxClearColor(
                ((clear shr 16) and 0xFF) / 255f,
                ((clear shr 8) and 0xFF) / 255f,
                (clear and 0xFF) / 255f,
                ((clear ushr 24) and 0xFF) / 255f
            )
        )
    }

    fun render(snapshot: FrameSnapshot) {
        updateCamera(snapshot)
        device.setCamera(viewProj)

        val flash = snapshot.flash
        if (flash != null && flash.background) drawFlash(flash)
        drawTiles(snapshot.tiles)
        drawTrails(snapshot)
        drawHolds(snapshot.holds)
        drawPlanets(snapshot.planets, snapshot.timeInLevel)
        if (flash != null && !flash.background) drawFlash(flash)
    }

    fun endFrame() {
        device.endFrame()
    }

    private fun updateCamera(snapshot: FrameSnapshot) {
        val cam = snapshot.camera
        val worldHeight = max(0.001, cam.baseFrustumSize * (cam.zoom / 100.0) * cam.pulse)
        val halfHeight = worldHeight * 0.5
        val aspect = viewportWidth.toDouble() / viewportHeight.toDouble()
        val halfWidth = halfHeight * aspect

        Mat4.orthographic(
            (-halfWidth).toFloat(), halfWidth.toFloat(),
            (-halfHeight).toFloat(), halfHeight.toFloat(),
            -10f, 10f, ortho
        )
        Mat4.rotationZ((-cam.rotationDeg * PI / 180.0).toFloat(), rotation)
        Mat4.translation((-cam.x).toFloat(), (-cam.y).toFloat(), 0f, translation)
        Mat4.multiply(rotation, translation, view)
        Mat4.multiply(ortho, view, viewProj)
    }

    private fun drawTiles(tiles: List<TileRenderInfo>) {
        if (tiles.isEmpty()) return
        for (batch in tileBatches.values) batch.clear()

        for (tile in tiles) {
            if (tile.opacity <= 0.001) continue
            if (!isVisible(tile)) continue
            val key = shapeKey(tile)
            val batch = tileBatches.getOrPut(key) { createBatch(key, tile) }
            batch.append(tile)
        }

        device.bindPipeline(tilePipeline)
        assets.tileTexture?.let {
            device.setUniformTexture("uTileTexture", it, 0)
            device.setUniform1f("uTexScale", 0.3f)
            device.setUniform1f("uTextureEnabled", 1f)
        } ?: device.setUniform1f("uTextureEnabled", 0f)
        assets.iconAtlas?.let {
            device.setUniformTexture("uIconAtlas", it, 1)
            device.setUniform1f("uIconAtlasCols", assets.iconAtlasCols.toFloat())
            device.setUniform1f("uIconSize", assets.iconSize)
        } ?: device.setUniform1f("uIconSize", 0f)
        val ordered = tileBatches.values.sortedByDescending { it.firstTileIndex }
        for (batch in ordered) {
            if (batch.count == 0) continue
            val edgeDef = TRACK_STYLE_EDGE[batch.trackStyle]
            val edgeTex = edgeDef?.let { assets.trackEdgeTextures[it.strip] }
            if (edgeDef != null && edgeTex != null) {
                device.setUniformTexture("uTrackEdge", edgeTex, 2)
                device.setUniform1f("uEdgeGradient", 1f)
                device.setUniform1f("uEdgeTune", edgeDef.tune)
                device.setUniform1f("uEdgeBaseBorder", if (edgeDef.baseBorder) 1f else 0f)
            } else {
                device.setUniform1f("uEdgeGradient", 0f)
                device.setUniform1f("uEdgeTune", 1f)
                device.setUniform1f("uEdgeBaseBorder", 0f)
            }
            batch.upload(device)
            device.bindVertexBuffer(batch.vertexBuffer)
            device.bindIndexBuffer(batch.indexBuffer)
            device.bindInstanceBuffer(batch.instanceBuffer!!)
            device.drawIndexed(batch.indexCount, batch.count)
        }
    }

    private fun drawHolds(holds: List<com.adoktl.play.HoldRenderState>) {
        if (holds.isEmpty()) return
        val texture = assets.holdTexture ?: return
        for (hold in holds) {
            if (hold.opacity <= 0.001) continue
            val mesh = holdMeshes.getOrPut(hold.floor) { createHoldMesh(hold) }
            if (mesh.indexCount == 0) continue
            device.bindPipeline(holdPipeline)
            device.bindVertexBuffer(mesh.vertexBuffer)
            device.bindIndexBuffer(mesh.indexBuffer)
            device.setUniformTexture("uMap", texture, 0)
            device.setUniform1f("uCompletion", hold.completion.toFloat().coerceIn(0f, 1f))
            device.setUniform3f(
                "uColor",
                ((PLANET_COLORS.getOrElse(hold.moverPlanetId) { 0xFFFFFF }) shr 16 and 0xFF) / 255f,
                ((PLANET_COLORS.getOrElse(hold.moverPlanetId) { 0xFFFFFF }) shr 8 and 0xFF) / 255f,
                (PLANET_COLORS.getOrElse(hold.moverPlanetId) { 0xFFFFFF } and 0xFF) / 255f
            )
            device.setUniform1f("uOpacity", hold.opacity.toFloat().coerceIn(0f, 1f))
            device.setUniform2f("uOffset", hold.offsetX.toFloat(), hold.offsetY.toFloat())
            device.drawIndexed(mesh.indexCount, 1)
        }
    }

    private fun createHoldMesh(hold: com.adoktl.play.HoldRenderState): GfxMesh {
        val segments = max(24, min(512, kotlin.math.ceil(kotlin.math.abs(hold.totalAngle) / 0.08).toInt()))
        val half = hold.width / 2.0
        val count = segments + 1
        val vertices = FloatArray(count * 2 * 5)
        val indices = IntArray(segments * 6)
        var vi = 0
        fun sample(t: Double): Pair<Double, Double> {
            val a = hold.startAngle + hold.totalAngle * t
            val cx = hold.centerX + (hold.endCenterX - hold.centerX) * t
            val cy = hold.centerY + (hold.endCenterY - hold.centerY) * t
            val r = hold.startRadius + (hold.endRadius - hold.startRadius) * t
            return (cx + kotlin.math.cos(a) * r) to (cy + kotlin.math.sin(a) * r)
        }
        for (s in 0..segments) {
            val t = s.toDouble() / segments
            val p0 = sample(t)
            val pa = sample(max(0.0, t - 1.0 / 512.0))
            val pb = sample(min(1.0, t + 1.0 / 512.0))
            var tx = pb.first - pa.first
            var ty = pb.second - pa.second
            val len = kotlin.math.hypot(tx, ty).takeIf { it > 1e-9 } ?: 1.0
            tx /= len
            ty /= len
            val nx = -ty
            val ny = tx
            vertices[vi++] = (p0.first - nx * half).toFloat()
            vertices[vi++] = (p0.second - ny * half).toFloat()
            vertices[vi++] = 0.5f
            vertices[vi++] = 0f
            vertices[vi++] = t.toFloat()
            vertices[vi++] = (p0.first + nx * half).toFloat()
            vertices[vi++] = (p0.second + ny * half).toFloat()
            vertices[vi++] = 0.5f
            vertices[vi++] = 1f
            vertices[vi++] = t.toFloat()
            if (s > 0) {
                val b = (s - 1) * 2
                val o = (s - 1) * 6
                indices[o] = b
                indices[o + 1] = b + 1
                indices[o + 2] = b + 2
                indices[o + 3] = b + 1
                indices[o + 4] = b + 3
                indices[o + 5] = b + 2
            }
        }
        val vb = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.STATIC, vertices.size * 4),
            floatData = vertices
        )
        val ib = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.STATIC, indices.size * 4),
            intData = indices
        )
        return GfxMesh(vb, ib, indices.size)
    }

    private fun drawPlanets(planets: List<PlanetState>, timeInLevel: Double) {
        if (planets.isEmpty()) return
        val frame = ((kotlin.math.floor(timeInLevel * 12.0).toInt() % 11) + 11) % 11
        for (p in planets) {
            val color = PLANET_COLORS.getOrElse(p.id) { PLANET_COLORS[0] }
            val radius = 0.22f
            Mat4.trs(p.x.toFloat(), p.y.toFloat(), 0f, radius * 2f, radius * 2f, 0f, tmpMat)
            tmpMat.copyInto(planetInstances, 0)
            var offset = 16
            val texture = assets.planetTextures[p.id]
            val cr = ((color shr 16) and 0xFF) / 255f
            val cg = ((color shr 8) and 0xFF) / 255f
            val cb = (color and 0xFF) / 255f
            if (texture != null) {
                // All planet textures (including IDs 2..7 tinted at load time) already carry their target color.
                planetInstances[offset++] = 1f
                planetInstances[offset++] = 1f
                planetInstances[offset++] = 1f
                planetInstances[offset++] = 1f
            } else {
                planetInstances[offset++] = cr
                planetInstances[offset++] = cg
                planetInstances[offset++] = cb
                planetInstances[offset++] = 1f
            }
            device.updateBuffer(planetInstanceBuffer!!, planetInstances, 20)
            device.bindPipeline(spritePipeline)
            device.bindVertexBuffer(planetMesh.vertexBuffer)
            device.bindIndexBuffer(planetMesh.indexBuffer)
            device.bindInstanceBuffer(planetInstanceBuffer!!)
            if (texture != null) {
                device.setUniformTexture("uPlanetTexture", texture, 0)
                device.setUniform1f("uUseTexture", 1f)
                device.setUniform1f("uFrame", frame.toFloat())
                device.setUniform4f("uTint", 1f, 1f, 1f, 1f)
            } else {
                device.setUniform1f("uUseTexture", 0f)
            }
            device.drawIndexed(planetMesh.indexCount, 1)
        }
    }

    private fun isVisible(tile: TileRenderInfo): Boolean {
        val x = tile.x.toFloat()
        val y = tile.y.toFloat()
        val m = viewProj
        val cx = m[0] * x + m[4] * y + m[12]
        val cy = m[1] * x + m[5] * y + m[13]
        val cw = m[3] * x + m[7] * y + m[15]
        if (cw <= 0f) return false
        val nx = cx / cw
        val ny = cy / cw
        return nx >= -1.35f && nx <= 1.35f && ny >= -1.35f && ny <= 1.35f
    }

    private fun drawTrails(snapshot: FrameSnapshot) {        trailVertices.clear()
        trailIndices.clear()
        var any = false
        for (planet in snapshot.planets) {
            val points = snapshot.trails[planet.id] ?: continue
            if (points.size < 4) continue
            val color = PLANET_COLORS.getOrElse(planet.id) { PLANET_COLORS[0] }
            TrailBuilder.build(points, color, 0.22, trailVertices, trailIndices)
            any = any || trailIndices.size > 0
        }
        if (!any || trailVertices.size == 0 || trailIndices.size == 0) return

        if (trailVertexBuffer == null) {
            trailVertexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.DYNAMIC, 65536 * 4)
            )
        }
        if (trailIndexBuffer == null) {
            trailIndexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.DYNAMIC, 32768 * 4)
            )
        }
        device.updateBuffer(trailVertexBuffer!!, trailVertices.data, trailVertices.size)
        device.updateIndexBuffer(trailIndexBuffer!!, trailIndices.data, trailIndices.size)
        device.bindPipeline(trailPipeline)
        device.bindVertexBuffer(trailVertexBuffer!!)
        device.bindIndexBuffer(trailIndexBuffer!!)
        device.drawIndexed(trailIndices.size, 1)
    }

    private fun createBatch(key: String, tile: TileRenderInfo): TileBatch {
        val mesh = TileMeshGenerator.generateTileMesh(
            tile.prevAngle, tile.angle, tile.midspin, tile.trackStyle
        )
        return TileBatch(key, tile.trackStyle.ifBlank { "Standard" }, mesh, device)
    }

    private fun shapeKey(tile: TileRenderInfo): String {
        fun q(v: Double): Int = (v * 1000.0).roundToInt()
        return "${q(tile.prevAngle)}_${q(tile.angle)}_${tile.midspin}_${tile.trackStyle}"
    }

    private fun drawFlash(flash: com.adoktl.play.FlashRenderState?) {
        if (flash == null || flash.alpha <= 0.001f) return
        device.setCamera(identity)
        device.bindPipeline(flashPipeline)
        device.bindVertexBuffer(flashMesh.vertexBuffer)
        device.bindIndexBuffer(flashMesh.indexBuffer)
        device.setUniform4f("uColor", flash.r, flash.g, flash.b, flash.alpha)
        device.drawIndexed(flashMesh.indexCount, 1)
        device.setCamera(viewProj)
    }

    private fun createFlashMesh(): GfxMesh {
        val vertices = floatArrayOf(
            -1f, -1f, 0f,
            1f, -1f, 0f,
            1f, 1f, 0f,
            -1f, 1f, 0f
        )
        val indices = intArrayOf(0, 1, 2, 0, 2, 3)
        val vb = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.STATIC, vertices.size * 4),
            floatData = vertices
        )
        val ib = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.STATIC, indices.size * 4),
            intData = indices
        )
        return GfxMesh(vb, ib, indices.size)
    }

    private fun createPlanetMesh(): GfxMesh {
        // Unit quad, uv 0..1. The sprite shader masks it into a circle.
        val vertices = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 0f,
            0.5f, -0.5f, 0f, 1f, 0f,
            0.5f, 0.5f, 0f, 1f, 1f,
            -0.5f, 0.5f, 0f, 0f, 1f
        )
        val indices = intArrayOf(0, 1, 2, 0, 2, 3)
        val vb = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.STATIC, vertices.size * 4),
            floatData = vertices
        )
        val ib = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.STATIC, indices.size * 4),
            intData = indices
        )
        return GfxMesh(vb, ib, indices.size)
    }

    private inner class TileBatch(
        val key: String,
        val trackStyle: String,
        mesh: MeshData,
        device: GfxDevice
    ) {
        val vertexBuffer: GfxBuffer
        val indexBuffer: GfxBuffer
        val indexCount: Int
        var instanceBuffer: GfxBuffer? = null
        var capacity = 0
        private var data = FloatArray(27 * 256)
        var count = 0
        var firstTileIndex = Int.MAX_VALUE

        init {
            val vertexCount = mesh.vertices.size / 3
            val interleaved = FloatArray(vertexCount * 8)
            var dst = 0
            for (v in 0 until vertexCount) {
                interleaved[dst++] = mesh.vertices[v * 3]
                interleaved[dst++] = mesh.vertices[v * 3 + 1]
                interleaved[dst++] = mesh.vertices[v * 3 + 2]
                interleaved[dst++] = mesh.colors.getOrElse(v * 3) { 1f }
                interleaved[dst++] = mesh.colors.getOrElse(v * 3 + 1) { 1f }
                interleaved[dst++] = mesh.colors.getOrElse(v * 3 + 2) { 1f }
                interleaved[dst++] = mesh.uvs.getOrElse(v * 2) { 0.5f }
                interleaved[dst++] = mesh.uvs.getOrElse(v * 2 + 1) { 1f }
            }
            vertexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.STATIC, interleaved.size * 4),
                floatData = interleaved
            )
            indexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.STATIC, mesh.indices.size * 4),
                intData = mesh.indices
            )
            indexCount = mesh.indices.size
        }

        fun clear() {
            count = 0
            firstTileIndex = Int.MAX_VALUE
        }

        fun append(tile: TileRenderInfo) {
            if (tile.index < firstTileIndex) firstTileIndex = tile.index
            ensureCapacity(count + 1)
            var o = count * 27
            Mat4.trs(
                tile.x.toFloat(), tile.y.toFloat(),
                tile.rotationRad.toFloat(),
                tile.scaleX.toFloat(), tile.scaleY.toFloat(),
                tile.layerZ,
                tmpMat
            )
            for (i in 0 until 16) data[o++] = tmpMat[i]
            data[o++] = ((tile.color shr 16) and 0xFF) / 255f
            data[o++] = ((tile.color shr 8) and 0xFF) / 255f
            data[o++] = (tile.color and 0xFF) / 255f
            data[o++] = ((tile.bgColor shr 16) and 0xFF) / 255f
            data[o++] = ((tile.bgColor shr 8) and 0xFF) / 255f
            data[o++] = (tile.bgColor and 0xFF) / 255f
            data[o++] = tile.opacity.toFloat()
            data[o++] = tile.texSeed
            data[o++] = tile.iconType.toFloat()
            data[o++] = tile.iconAngle
            data[o] = tile.iconScale
            count++
        }

        private fun ensureCapacity(needed: Int) {
            if (needed * 27 <= data.size) return
            var newSize = data.size
            while (needed * 27 > newSize) newSize *= 2
            data = data.copyOf(newSize)
        }

        fun upload(device: GfxDevice) {
            val neededBytes = count * 27 * 4
            if (instanceBuffer == null || neededBytes > capacity * 27 * 4) {
                capacity = max(256, count)
                instanceBuffer = device.createBuffer(
                    GfxBufferDesc(GfxBufferKind.INSTANCE, GfxBufferUsage.DYNAMIC, capacity * 27 * 4)
                )
            }
            device.updateBuffer(instanceBuffer!!, data, count * 27)
        }
    }

    private data class GfxMesh(
        val vertexBuffer: GfxBuffer,
        val indexBuffer: GfxBuffer,
        val indexCount: Int
    )

    private data class EdgeDef(val strip: String, val tune: Float, val baseBorder: Boolean)

    companion object {
        private val TRACK_STYLE_EDGE = mapOf(
            "Neon" to EdgeDef("neon", 1f, true),
            "NeonLight" to EdgeDef("neonLight", 1f, true),
            "Basic" to EdgeDef("basic", 1f, false),
            "Minimal" to EdgeDef("minimal", 1f, false)
        )

        val PLANET_COLORS = intArrayOf(
            0xFFFF0000.toInt(), 0xFF0000FF.toInt(), 0xFF4DB300.toInt(), 0xFFFFCC00.toInt(),
            0xFFB31AFF.toInt(), 0xFFFF1AB3.toInt(), 0xFFFF661A.toInt(), 0xFF1ACCE6.toInt()
        )

        val TILE_VERTEX_LAYOUT = GfxVertexLayout(
            32, listOf(
                GfxVertexAttribute(0, 3, 0),
                GfxVertexAttribute(1, 3, 12),
                GfxVertexAttribute(2, 2, 24)
            )
        )

        val TILE_INSTANCE_LAYOUT = GfxVertexLayout(
            108, listOf(
                GfxVertexAttribute(3, 4, 0, 1),
                GfxVertexAttribute(4, 4, 16, 1),
                GfxVertexAttribute(5, 4, 32, 1),
                GfxVertexAttribute(6, 4, 48, 1),
                GfxVertexAttribute(7, 3, 64, 1),
                GfxVertexAttribute(8, 3, 76, 1),
                GfxVertexAttribute(9, 1, 88, 1),
                GfxVertexAttribute(10, 1, 92, 1),
                GfxVertexAttribute(11, 1, 96, 1),
                GfxVertexAttribute(12, 1, 100, 1),
                GfxVertexAttribute(13, 1, 104, 1)
            )
        )

        val SPRITE_VERTEX_LAYOUT = GfxVertexLayout(
            20, listOf(
                GfxVertexAttribute(0, 3, 0),
                GfxVertexAttribute(1, 2, 12)
            )
        )

        val SPRITE_INSTANCE_LAYOUT = GfxVertexLayout(
            80, listOf(
                GfxVertexAttribute(2, 4, 0, 1),
                GfxVertexAttribute(3, 4, 16, 1),
                GfxVertexAttribute(4, 4, 32, 1),
                GfxVertexAttribute(5, 4, 48, 1),
                GfxVertexAttribute(6, 4, 64, 1)
            )
        )

        val TRAIL_VERTEX_LAYOUT = GfxVertexLayout(
            36, listOf(
                GfxVertexAttribute(0, 3, 0),
                GfxVertexAttribute(1, 4, 12),
                GfxVertexAttribute(2, 2, 28)
            )
        )

        val FLASH_VERTEX_LAYOUT = GfxVertexLayout(
            12, listOf(GfxVertexAttribute(0, 3, 0))
        )

        val HOLD_VERTEX_LAYOUT = GfxVertexLayout(
            20, listOf(
                GfxVertexAttribute(0, 3, 0),
                GfxVertexAttribute(1, 2, 12)
            )
        )
    }
}
