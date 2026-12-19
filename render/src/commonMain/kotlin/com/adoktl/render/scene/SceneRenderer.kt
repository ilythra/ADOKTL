package com.adoktl.render.scene

import com.adoktl.engine.MeshData
import com.adoktl.engine.TileMeshGenerator
import com.adoktl.math.Mat4
import com.adoktl.play.DecorationBlend
import com.adoktl.play.DecorationKind
import com.adoktl.play.DecorationMasking
import com.adoktl.play.DecorationPlanetLook
import com.adoktl.play.DecorationRenderItem
import com.adoktl.play.FilterRenderSlot
import com.adoktl.play.FilterSlotKind
import com.adoktl.play.FlashRenderState
import com.adoktl.play.FrameSnapshot
import com.adoktl.play.MultiPlanetRenderState
import com.adoktl.play.PlanetState
import com.adoktl.play.ScreenEffectState
import com.adoktl.play.TileRenderInfo
import com.adoktl.render.gfx.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Backend-independent game scene renderer. It turns a [FrameSnapshot] into
 * pipelines/buffers/draw calls; the platform backend only knows [GfxDevice].
 */
data class HudOverlayLine(
    val text: String,
    val colorArgb: Int = 0xD9FFFFFF.toInt(),
    val scale: Float = 1f
)

data class HudOverlayState(
    val visible: Boolean = true,
    val lines: List<HudOverlayLine> = emptyList(),
    val marginLeftPx: Float = 0f,
    val marginTopPx: Float = 0f,
    val baseFontHeightPx: Float = 0f
)

class SceneRenderer(private val device: GfxDevice) {

    private val tilePipeline: GfxPipeline
    private val objectTilePipeline: GfxPipeline
    private val spritePipeline: GfxPipeline
    private val trailPipeline: GfxPipeline
    private val flashPipeline: GfxPipeline
    private val holdPipeline: GfxPipeline
    private val decoPremulPipeline: GfxPipeline
    private val decoScreenPipeline: GfxPipeline
    private val decoMultiplyPipeline: GfxPipeline
    private val decoOpaquePipeline: GfxPipeline
    private val screenEffectPipeline: GfxPipeline
    private val hudPipeline: GfxPipeline
    private val filterPipelines = HashMap<String, GfxPipeline?>()

    private val tileMeshes = HashMap<String, TileMeshAsset>()
    private val tileMeshesByKey = HashMap<Long, TileMeshAsset>(128)
    private val styleIdMap = HashMap<String, Int>(16)
    private var nextStyleId = 1
    private val tileRunScratch = TileInstanceScratch()
    private val tileRunBuffers = ArrayList<RunInstanceBuffer>()
    private val orderedTilesScratch = ArrayList<TileRenderInfo>(256)
    private val syncedDecosScratch = ArrayList<DecorationRenderItem>(32)
    private val singleSyncSliceScratch = ArrayList<DecorationRenderItem>(8)
    private val objectTileBatches = HashMap<String, TileBatch>()
    private val holdMeshes = HashMap<Int, GfxMesh>()
    private val planetMesh: GfxMesh
    private val flashMesh: GfxMesh
    private val fullscreenMesh: GfxMesh
    private val identity = Mat4.identity()

    private var sceneTarget: GfxRenderTarget? = null
    private var pingTarget: GfxRenderTarget? = null
    private var pongTarget: GfxRenderTarget? = null
    private var grabTarget: GfxRenderTarget? = null
    private var bloomTargetA: GfxRenderTarget? = null
    private var bloomTargetB: GfxRenderTarget? = null
    private var homHistoryTarget: GfxRenderTarget? = null
    private var homHistoryValid = false
    private val decoMat = FloatArray(16)
    private val maskInvScratch = Array(4) { FloatArray(16) }
    private val matchedMasksScratch = ArrayList<MaskMatch>(4)
    private val visibleMasksScratch = ArrayList<VisibleMask>(8)
    private val globalMasksScratch = ArrayList<VisibleMask>(8)

    var assets: SceneAssets = SceneAssets()
        private set

    fun setAssets(value: SceneAssets) {
        assets = value
    }
    private val trailVertices = TrailBuilder.FloatList(16384)
    private val trailIndices = TrailBuilder.IntList(8192)
    private var trailVertexBuffer: GfxBuffer? = null
    private var trailIndexBuffer: GfxBuffer? = null

    private val indicatorVertices = TrailBuilder.FloatList(4096)
    private val indicatorIndices = TrailBuilder.IntList(2048)
    private var indicatorVertexBuffer: GfxBuffer? = null
    private var indicatorIndexBuffer: GfxBuffer? = null
    private var indicatorSpriteInstances = FloatArray(64 * 20)
    private var indicatorSpriteBuffer: GfxBuffer? = null

    private val hudVertices = TrailBuilder.FloatList(8192)
    private val hudIndices = TrailBuilder.IntList(4096)
    private var hudVertexBuffer: GfxBuffer? = null
    private var hudIndexBuffer: GfxBuffer? = null
    private var hudVertexBufCapacityBytes = 0
    private var hudIndexBufCapacityBytes = 0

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
                depthTest = false,
                depthWrite = false
            )
        )
        objectTilePipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.TILE,
                vertexLayout = TILE_VERTEX_LAYOUT,
                instanceLayout = TILE_INSTANCE_LAYOUT,
                blend = GfxBlendMode.ALPHA,
                depthTest = false,
                depthWrite = false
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
        decoPremulPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.DECO,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.PREMULTIPLIED,
                depthTest = false,
                depthWrite = false
            )
        )
        decoScreenPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.DECO,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.SCREEN,
                depthTest = false,
                depthWrite = false
            )
        )
        decoMultiplyPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.DECO,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.MULTIPLY,
                depthTest = false,
                depthWrite = false
            )
        )
        decoOpaquePipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.DECO,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.OPAQUE,
                depthTest = false,
                depthWrite = false
            )
        )
        screenEffectPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.SCREEN_EFFECT,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.OPAQUE,
                depthTest = false,
                depthWrite = false
            )
        )
        hudPipeline = device.createPipeline(
            GfxPipelineDesc(
                key = GfxPipelineKey.HUD,
                vertexLayout = HUD_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.ALPHA,
                depthTest = false,
                depthWrite = false
            )
        )
        planetMesh = createPlanetMesh()
        flashMesh = createFlashMesh()
        fullscreenMesh = createFullscreenMesh()
        planetInstanceBuffer = device.createBuffer(
            GfxBufferDesc(GfxBufferKind.INSTANCE, GfxBufferUsage.DYNAMIC, planetInstances.size * 4)
        )
    }

    fun beginFrame(width: Int, height: Int, clear: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        device.beginFrame(
            GfxViewport(0, 0, viewportWidth, viewportHeight),
            argbToClear(clear)
        )
    }

    fun render(snapshot: FrameSnapshot) {
        updateCamera(snapshot)
        prepareVisibleMasks(snapshot)
        val screen = snapshot.screen
        val hasActiveFgPostFx = hasActiveForegroundPostFx(snapshot)
        val hasBgFilters = snapshot.backgroundFilters.isNotEmpty()
        val hasReadbackBlend = hasScreenReadbackBlend(snapshot.backDecorations) ||
            hasScreenReadbackBlend(snapshot.frontDecorations)
        val needsOffscreen = screen.hallOfMirrors || hasActiveFgPostFx || hasBgFilters || hasReadbackBlend

        val offscreenReady = if (needsOffscreen) ensureOffscreenTargets(screen.bloom, screen.hallOfMirrors, hasReadbackBlend) else false
        if (!offscreenReady) {
            if (!screen.hallOfMirrors) homHistoryValid = false
            device.setCamera(viewProj)
            drawBackgroundLayers(snapshot)
            drawDecorations(snapshot, snapshot.backDecorations, snapshot.decorationMasks, currentTarget = null)
            drawTilesWithSyncedDecorations(snapshot, currentTarget = null)
            drawTrails(snapshot)
            drawHolds(snapshot.holds)
            drawMultiPlanetIndicator(snapshot)
            drawPlanets(snapshot.planets, snapshot.timeInLevel)
            drawDecorations(snapshot, snapshot.frontDecorations, snapshot.decorationMasks, currentTarget = null, syncFilter = false)
            drawForegroundFlash(snapshot)
            return
        }

        val fullVp = GfxViewport(0, 0, viewportWidth, viewportHeight)
        var currentTarget = sceneTarget!!
        var scratchTarget = pingTarget!!

        if (screen.hallOfMirrors && homHistoryValid && homHistoryTarget != null) {
            device.bindRenderTarget(currentTarget, fullVp, GfxClearColor(0f, 0f, 0f, 1f))
            blitScreenEffectCopy(homHistoryTarget!!.colorTexture)
        } else {
            device.bindRenderTarget(currentTarget, fullVp, argbToClear(screen.background.color))
        }

        device.setCamera(viewProj)
        drawBackgroundLayers(snapshot)

        if (snapshot.backgroundFilters.isNotEmpty()) {
            for (slot in snapshot.backgroundFilters) {
                val (src, dst) = runFilterSlot(slot, currentTarget, scratchTarget)
                currentTarget = src
                scratchTarget = dst
            }
            device.bindRenderTarget(currentTarget, fullVp, null)
            device.setCamera(viewProj)
        }

        drawDecorations(snapshot, snapshot.backDecorations, snapshot.decorationMasks, currentTarget = currentTarget)
        drawTilesWithSyncedDecorations(snapshot, currentTarget = currentTarget)
        drawTrails(snapshot)
        drawHolds(snapshot.holds)
        drawMultiPlanetIndicator(snapshot)
        drawPlanets(snapshot.planets, snapshot.timeInLevel)
        drawDecorations(snapshot, snapshot.frontDecorations, snapshot.decorationMasks, currentTarget = currentTarget, syncFilter = false)
        drawForegroundFlash(snapshot)

        if (screen.hallOfMirrors && homHistoryTarget != null) {
            device.copyRenderTarget(currentTarget, homHistoryTarget)
            homHistoryValid = true
            device.bindRenderTarget(currentTarget, fullVp, null)
        } else {
            homHistoryValid = false
        }

        if (hasActiveFgPostFx) {
            for (slot in snapshot.foregroundFilters) {
                val (nextCur, nextScratch) = when (slot.kind) {
                    FilterSlotKind.ScreenTile -> applyScreenTile(screen, currentTarget, scratchTarget)
                    FilterSlotKind.Bloom -> applyBloom(screen, currentTarget, scratchTarget)
                    FilterSlotKind.ScreenScroll -> applyScreenScroll(screen, currentTarget, scratchTarget)
                    FilterSlotKind.Filter, FilterSlotKind.MotionBlur, FilterSlotKind.Tunnel ->
                        runFilterSlot(slot, currentTarget, scratchTarget)
                    FilterSlotKind.Petals -> currentTarget to scratchTarget
                }
                currentTarget = nextCur
                scratchTarget = nextScratch
            }
        }

        device.bindRenderTarget(null, fullVp, null)
        blitScreenEffectCopy(currentTarget.colorTexture)
        device.setCamera(viewProj)
    }

    /**
     * Draws lightweight translucent ASCII HUD lines directly in screen space on the
     * active framebuffer after all scene geometry and screen post-processing filters.
     */
    fun renderHudOverlay(hud: HudOverlayState) {
        if (!hud.visible || hud.lines.isEmpty()) return
        val fontTex = assets.hudFontTexture ?: return
        val cols = max(1, assets.hudFontCols)
        val rows = max(1, assets.hudFontRows)

        val fontH = computeHudFontHeightPx(viewportWidth, viewportHeight, hud, assets.hudCharAspect)
        val marginX = if (hud.marginLeftPx > 0f) hud.marginLeftPx else (fontH * 0.55f).coerceIn(6f, 12f)
        var cursorY = if (hud.marginTopPx > 0f) hud.marginTopPx else (fontH * 0.45f).coerceIn(5f, 10f)
        val shadowOffset = (fontH * 0.065f).coerceIn(1.0f, 2.2f)

        hudVertices.clear()
        hudIndices.clear()

        val uInset = 0.4f / max(1, fontTex.width)
        val vInset = 0.4f / max(1, fontTex.height)

        for (line in hud.lines) {
            val charH = fontH * line.scale
            val charW = charH * assets.hudCharAspect
            val stepX = charW * 0.72f
            val spaceStepX = stepX * 0.72f

            val a = ((line.colorArgb ushr 24) and 0xFF) / 255f
            val r = ((line.colorArgb shr 16) and 0xFF) / 255f
            val g = ((line.colorArgb shr 8) and 0xFF) / 255f
            val b = (line.colorArgb and 0xFF) / 255f
            val shadowAlpha = (a * 0.78f).coerceIn(0f, 1f)

            for (subline in line.text.split('\n')) {
                if (subline.isEmpty()) {
                    cursorY += charH * 1.18f
                    continue
                }
                for (pass in 0..1) {
                    val ox = if (pass == 0) shadowOffset else 0f
                    val oy = if (pass == 0) shadowOffset else 0f
                    val pr = if (pass == 0) 0.02f else r
                    val pg = if (pass == 0) 0.03f else g
                    val pb = if (pass == 0) 0.05f else b
                    val pa = if (pass == 0) shadowAlpha else a

                    var x = marginX + ox
                    val y = cursorY + oy
                    for (i in subline.indices) {
                        val code = subline[i].code
                        if (code == 32) {
                            x += spaceStepX
                            continue
                        }
                        val glyph = if (code in 33..126) code - 32 else ('?'.code - 32)
                        val col = glyph % cols
                        val row = glyph / cols
                        if (row >= rows) {
                            x += stepX
                            continue
                        }
                        val u0 = col.toFloat() / cols + uInset
                        val u1 = (col + 1).toFloat() / cols - uInset
                        val v0 = row.toFloat() / rows + vInset
                        val v1 = (row + 1).toFloat() / rows - vInset

                        val base = hudVertices.size / 8
                        appendHudVertex(x, y, u0, v0, pr, pg, pb, pa)
                        appendHudVertex(x + charW, y, u1, v0, pr, pg, pb, pa)
                        appendHudVertex(x + charW, y + charH, u1, v1, pr, pg, pb, pa)
                        appendHudVertex(x, y + charH, u0, v1, pr, pg, pb, pa)
                        hudIndices.add(base); hudIndices.add(base + 1); hudIndices.add(base + 2)
                        hudIndices.add(base); hudIndices.add(base + 2); hudIndices.add(base + 3)
                        x += stepX
                    }
                }
                cursorY += charH * 1.18f
            }
        }

        if (hudIndices.size == 0 || hudVertices.size == 0) return
        val neededVertBytes = hudVertices.size * 4
        val neededIdxBytes = hudIndices.size * 4
        if (hudVertexBuffer == null || neededVertBytes > hudVertexBufCapacityBytes) {
            val alloc = neededVertBytes.coerceAtLeast(32768)
            hudVertexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.DYNAMIC, alloc)
            )
            hudVertexBufCapacityBytes = alloc
        }
        if (hudIndexBuffer == null || neededIdxBytes > hudIndexBufCapacityBytes) {
            val alloc = neededIdxBytes.coerceAtLeast(16384)
            hudIndexBuffer = device.createBuffer(
                GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.DYNAMIC, alloc)
            )
            hudIndexBufCapacityBytes = alloc
        }

        device.updateBuffer(hudVertexBuffer!!, hudVertices.data, hudVertices.size)
        device.updateIndexBuffer(hudIndexBuffer!!, hudIndices.data, hudIndices.size)
        device.bindPipeline(hudPipeline)
        device.setUniform2f("uScreenSize", viewportWidth.toFloat(), viewportHeight.toFloat())
        device.setUniformTexture("uFontTex", fontTex, 0)
        device.bindVertexBuffer(hudVertexBuffer!!)
        device.bindIndexBuffer(hudIndexBuffer!!)
        device.drawIndexed(hudIndices.size, 1)
    }

    private fun appendHudVertex(
        x: Float,
        y: Float,
        u: Float,
        v: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float
    ) {
        hudVertices.add(x); hudVertices.add(y)
        hudVertices.add(u); hudVertices.add(v)
        hudVertices.add(r); hudVertices.add(g); hudVertices.add(b); hudVertices.add(a)
    }

    private fun argbToClear(argb: Int): GfxClearColor = GfxClearColor(
        ((argb shr 16) and 0xFF) / 255f,
        ((argb shr 8) and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
        ((argb ushr 24) and 0xFF) / 255f
    )

    private fun hasActiveForegroundPostFx(snapshot: FrameSnapshot): Boolean {
        val s = snapshot.screen
        if (s.bloom && s.bloomIntensity > 1e-4f) return true
        if (s.scroll && (abs(s.scrollX) > 1e-5f || abs(s.scrollY) > 1e-5f)) return true
        if (abs(s.tileX - 1f) > 1e-4f || abs(s.tileY - 1f) > 1e-4f) return true
        return snapshot.foregroundFilters.any {
            it.kind != FilterSlotKind.ScreenTile &&
                it.kind != FilterSlotKind.Bloom &&
                it.kind != FilterSlotKind.ScreenScroll &&
                it.kind != FilterSlotKind.Petals
        }
    }

    private fun hasScreenReadbackBlend(items: List<DecorationRenderItem>): Boolean {
        for (item in items) {
            when (item.blend) {
                DecorationBlend.Overlay, DecorationBlend.SoftLight, DecorationBlend.Difference -> return true
                else -> {}
            }
        }
        return false
    }

    private fun ensureOffscreenTargets(
        needsBloom: Boolean,
        needsHom: Boolean,
        needsGrab: Boolean
    ): Boolean {
        val st = sceneTarget?.let { device.resizeRenderTarget(it, viewportWidth, viewportHeight) }
            ?: device.createRenderTarget(viewportWidth, viewportHeight, withDepth = true, linearFilter = true)
            ?: return false
        sceneTarget = st
        pingTarget = pingTarget?.let { device.resizeRenderTarget(it, viewportWidth, viewportHeight) }
            ?: device.createRenderTarget(viewportWidth, viewportHeight, withDepth = false, linearFilter = true)
        pongTarget = pongTarget?.let { device.resizeRenderTarget(it, viewportWidth, viewportHeight) }
            ?: device.createRenderTarget(viewportWidth, viewportHeight, withDepth = false, linearFilter = true)
        if (needsGrab) {
            grabTarget = grabTarget?.let { device.resizeRenderTarget(it, viewportWidth, viewportHeight) }
                ?: device.createRenderTarget(viewportWidth, viewportHeight, withDepth = false, linearFilter = true)
        }
        if (needsHom) {
            homHistoryTarget = homHistoryTarget?.let { device.resizeRenderTarget(it, viewportWidth, viewportHeight) }
                ?: device.createRenderTarget(viewportWidth, viewportHeight, withDepth = false, linearFilter = true)
        }
        if (needsBloom) {
            val k = 198f / max(1, viewportHeight)
            val bw = max(1, (k * viewportWidth).toInt())
            val bh = max(1, (k * viewportHeight).toInt())
            bloomTargetA = bloomTargetA?.let { device.resizeRenderTarget(it, bw, bh) }
                ?: device.createRenderTarget(bw, bh, withDepth = false, linearFilter = true)
            bloomTargetB = bloomTargetB?.let { device.resizeRenderTarget(it, bw, bh) }
                ?: device.createRenderTarget(bw, bh, withDepth = false, linearFilter = true)
        }
        return pingTarget != null && pongTarget != null && (!needsGrab || grabTarget != null)
    }

    private fun drawBackgroundLayers(snapshot: FrameSnapshot) {
        val screen = snapshot.screen
        val cam = snapshot.camera
        val worldH = cam.baseFrustumSize * (cam.zoom / 100.0) * cam.pulse
        val aspect = viewportWidth.toDouble() / max(1, viewportHeight).toDouble()
        val worldW = worldH * aspect
        val cover = hypot(worldW, worldH) * 1.15

        val tileTex = assets.defaultBgTileTexture
        if (screen.defaultBackground && screen.defaultTile && tileTex != null) {
            val cell = 0.48
            val cells = max(2, ceil(cover / cell).toInt() + 2)
            val span = cells * cell
            val snappedX = floor(cam.x / cell) * cell
            val snappedY = floor(cam.y / cell) * cell
            val tc = screen.defaultTileColor
            drawTexturedQuad(
                pipeline = decoPremulPipeline,
                texture = tileTex,
                x = snappedX,
                y = snappedY,
                angleDeg = 0.0,
                width = span,
                height = span,
                tileRepeatX = cells.toFloat(),
                tileRepeatY = cells.toFloat(),
                r = ((tc shr 16) and 0xFF) / 255f,
                g = ((tc shr 8) and 0xFF) / 255f,
                b = (tc and 0xFF) / 255f,
                a = ((tc ushr 24) and 0xFF) / 255f,
                blendMode = 0f
            )
        }

        val bg = screen.background
        val bgTex = if (bg.imageIndex >= 0) assets.decorationTextures.getOrNull(bg.imageIndex) else null
        if (bgTex != null) {
            val pxPerUnit = 1000.0 / max(0.001, cam.baseFrustumSize)
            val unscaledW = max(0.01, bgTex.logicalWidth / pxPerUnit)
            val unscaledH = max(0.01, bgTex.logicalHeight / pxPerUnit)
            val bgScale = max(0.01, bg.scale.toDouble())
            val cellW = (if (!bg.tiled && bg.fitScreen) worldW else unscaledW) * bgScale
            val cellH = (if (!bg.tiled && bg.fitScreen) worldH else unscaledH) * bgScale
            val parCenterX = cam.x * bg.parallaxX.toDouble()
            val parCenterY = cam.y * bg.parallaxY.toDouble()
            val rotDeg = if (bg.lockRotation) cam.rotationDeg else 0.0

            val drawW: Double
            val drawH: Double
            val repX: Float
            val repY: Float
            val drawX: Double
            val drawY: Double
            if (bg.loop) {
                val nx = max(2, ceil(cover / cellW).toInt() + 2)
                val ny = max(2, ceil(cover / cellH).toInt() + 2)
                drawW = nx * cellW
                drawH = ny * cellH
                repX = nx.toFloat()
                repY = ny.toFloat()
                val rad = -rotDeg * PI / 180.0
                val dx = cam.x - parCenterX
                val dy = cam.y - parCenterY
                val lx = dx * cos(rad) - dy * sin(rad)
                val ly = dx * sin(rad) + dy * cos(rad)
                val snapLx = floor(lx / cellW) * cellW
                val snapLy = floor(ly / cellH) * cellH
                val revRad = rotDeg * PI / 180.0
                drawX = parCenterX + (snapLx * cos(revRad) - snapLy * sin(revRad))
                drawY = parCenterY + (snapLx * sin(revRad) + snapLy * cos(revRad))
            } else if (bg.tiled) {
                var nx = ceil(worldW / unscaledW).toInt().coerceAtLeast(1)
                var ny = ceil(worldH / unscaledH).toInt().coerceAtLeast(1)
                if (nx % 2 != 0) nx++
                if (ny % 2 != 0) ny++
                drawW = nx * cellW
                drawH = ny * cellH
                repX = nx.toFloat()
                repY = ny.toFloat()
                drawX = parCenterX
                drawY = parCenterY
            } else {
                drawW = cellW
                drawH = cellH
                repX = 1f
                repY = 1f
                drawX = parCenterX
                drawY = parCenterY
            }

            val ic = bg.imageColor
            drawTexturedQuad(
                pipeline = decoPremulPipeline,
                texture = bgTex,
                x = drawX,
                y = drawY,
                angleDeg = rotDeg,
                width = drawW,
                height = drawH,
                tileRepeatX = repX,
                tileRepeatY = repY,
                r = ((ic shr 16) and 0xFF) / 255f,
                g = ((ic shr 8) and 0xFF) / 255f,
                b = (ic and 0xFF) / 255f,
                a = ((ic ushr 24) and 0xFF) / 255f,
                blendMode = 0f
            )
        }

        val fb = screen.flashBack
        val fba = ((fb ushr 24) and 0xFF) / 255f
        if (fba > 0.001f) {
            drawFlashArgb(fb)
        } else {
            val f = snapshot.flash
            if (f != null && f.background && f.alpha > 0.001f) {
                drawFlash(f)
            }
        }
    }

    private fun drawForegroundFlash(snapshot: FrameSnapshot) {
        val ff = snapshot.screen.flashFront
        val ffa = ((ff ushr 24) and 0xFF) / 255f
        if (ffa > 0.001f) {
            drawFlashArgb(ff)
        } else {
            val f = snapshot.flash
            if (f != null && !f.background && f.alpha > 0.001f) {
                drawFlash(f)
            }
        }
    }

    private fun drawFlashArgb(argb: Int) {
        val a = ((argb ushr 24) and 0xFF) / 255f
        if (a <= 0.001f) return
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        device.setCamera(identity)
        device.bindPipeline(flashPipeline)
        device.bindVertexBuffer(flashMesh.vertexBuffer)
        device.bindIndexBuffer(flashMesh.indexBuffer)
        device.setUniform4f("uColor", r, g, b, a)
        device.drawIndexed(flashMesh.indexCount, 1)
        device.setCamera(viewProj)
    }

    private fun decorationTextureOf(item: DecorationRenderItem): GfxTexture? = when (item.kind) {
        DecorationKind.Image -> if (item.imageIndex >= 0) assets.decorationTextures.getOrNull(item.imageIndex) else null
        DecorationKind.Text -> if (item.textIndex >= 0) assets.decorationTextTextures.getOrNull(item.textIndex) else null
        else -> null
    }

    private fun drawTexturedQuad(
        pipeline: GfxPipeline,
        texture: GfxTexture,
        x: Double,
        y: Double,
        angleDeg: Double,
        width: Double,
        height: Double,
        tileRepeatX: Float,
        tileRepeatY: Float,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        blendMode: Float,
        maskMode: Float = 0f,
        maskFirstUnit: Int = 2
    ) {
        Mat4.trs(
            x.toFloat(),
            y.toFloat(),
            (angleDeg * PI / 180.0).toFloat(),
            width.toFloat(),
            height.toFloat(),
            0f,
            decoMat
        )
        device.bindPipeline(pipeline)
        device.bindVertexBuffer(planetMesh.vertexBuffer)
        device.bindIndexBuffer(planetMesh.indexBuffer)
        device.setUniformMat4("uViewProj", viewProj)
        device.setUniformMat4("uModel", decoMat)
        device.setUniformTexture("uMap", texture, 0)
        device.setUniform4f("uColor", r, g, b, a)
        device.setUniform2f("uTileRepeat", tileRepeatX, tileRepeatY)
        device.setUniform1f("uBlendMode", blendMode)
        device.setUniform2f("uViewportSize", viewportWidth.toFloat(), viewportHeight.toFloat())
        bindMatchedMasks(maskMode, maskFirstUnit)
        device.drawIndexed(planetMesh.indexCount, 1)
    }

    private fun bindMatchedMasks(maskMode: Float, firstUnit: Int) {
        if (maskMode <= 0.5f || matchedMasksScratch.isEmpty()) {
            device.setUniform1f("uMaskMode", 0f)
            device.setUniform1f("uMaskCount", 0f)
            return
        }
        device.setUniform1f("uMaskMode", maskMode)
        device.setUniform1f("uMaskCount", matchedMasksScratch.size.toFloat())
        for (k in matchedMasksScratch.indices) {
            val mm = matchedMasksScratch[k]
            device.setUniformTexture("uMaskTex$k", mm.texture, firstUnit + k)
            device.setUniformMat4("uMaskInv$k", maskInvScratch[k])
            device.setUniform2f("uMaskTile$k", mm.tileX, mm.tileY)
        }
    }

    private fun prepareVisibleMasks(snapshot: FrameSnapshot) {
        visibleMasksScratch.clear()
        val masks = snapshot.decorationMasks
        if (masks.isEmpty()) return
        globalMasksScratch.clear()
        val pxPerUnit = 1000.0 / max(0.001, snapshot.camera.baseFrustumSize)
        for (m in masks) {
            val mtex = decorationTextureOf(m) ?: continue
            val (mw, mh) = decorationWorldSize(m, mtex, pxPerUnit)
            if (abs(mw) < 1e-6 || abs(mh) < 1e-6) continue
            // Unity SpriteMask remains active even when opacity is 0, so do not cull by alpha.
            if (!isDecorationVisible(m.x, m.y, mw, mh)) continue
            val lo = min(m.maskFront, m.maskBack)
            val hi = max(m.maskFront, m.maskBack)
            val vm = VisibleMask(
                x = m.x,
                y = m.y,
                angleDeg = m.angleDeg,
                w = mw,
                h = mh,
                halfDiag = hypot(mw, mh) * 0.5,
                texture = mtex,
                tileX = m.tileRepeatX,
                tileY = m.tileRepeatY,
                maskRange = m.maskRange,
                maskLo = lo,
                maskHi = hi
            )
            // Keep custom-range masks ahead of global masks so depth-targeted windows are never evicted.
            if (m.maskRange) visibleMasksScratch.add(vm) else globalMasksScratch.add(vm)
        }
        if (globalMasksScratch.isNotEmpty()) {
            visibleMasksScratch.addAll(globalMasksScratch)
            globalMasksScratch.clear()
        }
    }

    /** Returns -1f if VisibleInsideMask has no matching masks (item must be skipped). */
    private fun resolveDecorationMasks(
        item: DecorationRenderItem,
        itemHalfDiag: Double = 0.0
    ): Float {
        matchedMasksScratch.clear()
        val maskMode = when (item.masking) {
            DecorationMasking.VisibleInsideMask -> 1f
            DecorationMasking.VisibleOutsideMask -> 2f
            else -> 0f
        }
        if (maskMode > 0.5f && visibleMasksScratch.isNotEmpty()) {
            for (vm in visibleMasksScratch) {
                if (vm.maskRange && (item.depth < vm.maskLo || item.depth > vm.maskHi)) continue
                if (itemHalfDiag > 0.0) {
                    val dx = vm.x - item.x
                    val dy = vm.y - item.y
                    val maxDist = itemHalfDiag + vm.halfDiag + 0.01
                    if (dx * dx + dy * dy > maxDist * maxDist) continue
                }
                val idx = matchedMasksScratch.size
                invert2dTrs(vm.x, vm.y, vm.angleDeg, vm.w, vm.h, maskInvScratch[idx])
                matchedMasksScratch.add(MaskMatch(vm.texture, vm.tileX, vm.tileY))
                if (matchedMasksScratch.size == 4) break
            }
        }
        if (item.masking == DecorationMasking.VisibleInsideMask && matchedMasksScratch.isEmpty()) {
            return -1f
        }
        return if (matchedMasksScratch.isEmpty()) 0f else maskMode
    }

    private fun decorationWorldSize(item: DecorationRenderItem, tex: GfxTexture, pxPerUnit: Double): Pair<Double, Double> {
        var tw = tex.logicalWidth.toDouble()
        var th = tex.logicalHeight.toDouble()
        if (item.kind == DecorationKind.Image && item.origImageIndex >= 0 && item.origWidth > 0f && item.origHeight > 0f) {
            val origTex = assets.decorationTextures.getOrNull(item.origImageIndex)
            if (origTex != null && origTex.logicalWidth > 0 && origTex.logicalHeight > 0) {
                tw *= item.origWidth / origTex.logicalWidth.toDouble()
                th *= item.origHeight / origTex.logicalHeight.toDouble()
            }
        }
        return (item.scaleX * (tw / pxPerUnit)) to (item.scaleY * (th / pxPerUnit))
    }

    private fun drawDecorations(
        snapshot: FrameSnapshot,
        items: List<DecorationRenderItem>,
        masks: List<DecorationRenderItem>,
        currentTarget: GfxRenderTarget?,
        syncFilter: Boolean? = null
    ) {
        if (items.isEmpty()) return
        val pxPerUnit = 1000.0 / max(0.001, snapshot.camera.baseFrustumSize)
        val fullVp = GfxViewport(0, 0, viewportWidth, viewportHeight)
        var grabFresh = false
        var pendingFloorBatch: TileBatch? = null
        var pendingFloorMaskMode = 0f
        var lastPipe: GfxPipeline? = null
        var lastTex: GfxTexture? = null
        var lastBlend = -1f
        var lastMaskDirty = true
        var lastQuadBound = false
        var lastBgTexBound = false
        val vpW = viewportWidth.toFloat()
        val vpH = viewportHeight.toFloat()

        fun invalidateDecoState() {
            lastPipe = null
            lastTex = null
            lastBlend = -1f
            lastMaskDirty = true
            lastQuadBound = false
            lastBgTexBound = false
        }

        fun flushPendingFloorBatch() {
            val batch = pendingFloorBatch ?: return
            val mode = pendingFloorMaskMode
            pendingFloorBatch = null
            pendingFloorMaskMode = 0f
            if (batch.count > 0) {
                flushFloorBatch(batch, mode)
                invalidateDecoState()
            }
        }

        for (item in items) {
            if (syncFilter != null && item.syncFloorDepth != syncFilter) continue
            if (item.kind == DecorationKind.Floor) {
                grabFresh = false
                val fl = item.floorRender ?: continue
                val glowTex = assets.floorGlowTexture
                val glowA = if (fl.glowEnabled && glowTex != null) {
                    (((fl.glowColor ushr 24) and 0xFF) / 255f * 0.8f * item.rawOpacity).coerceIn(0f, 1f)
                } else 0f
                val hasTile = item.a > 0.001f
                val hasGlow = glowA > 0.002f
                if (!hasTile && !hasGlow) continue
                val floorMaskMode = resolveDecorationMasks(
                    item,
                    itemHalfDiag = hypot(abs(item.scaleX), abs(item.scaleY)) * 0.85
                )
                if (floorMaskMode < 0f) continue
                if (hasTile) {
                    val qAngle = (fl.angle * 2.0).roundToInt()
                    val key = when {
                        fl.style == "Gems" -> "Gems"
                        fl.midspin -> "midspin_${fl.style}"
                        else -> "${qAngle}_false_${fl.style}"
                    }
                    if (pendingFloorBatch != null && (pendingFloorBatch!!.key != key || pendingFloorMaskMode != floorMaskMode || floorMaskMode > 0.5f)) {
                        flushPendingFloorBatch()
                    }
                    val batch = pendingFloorBatch ?: objectTileBatches.getOrPut(key) {
                        val mesh = TileMeshGenerator.generateTileMesh(-180.0, qAngle * 0.5, fl.midspin, fl.style)
                        TileBatch(key, fl.style.ifBlank { "Standard" }, mesh, device)
                    }.also {
                        it.clear()
                        pendingFloorBatch = it
                        pendingFloorMaskMode = floorMaskMode
                    }
                    appendFloorDecoration(batch, item, fl)
                    if (floorMaskMode > 0.5f) {
                        flushPendingFloorBatch()
                    }
                }
                if (hasGlow && glowTex != null) {
                    flushPendingFloorBatch()
                    invalidateDecoState()
                    val gc = fl.glowColor
                    drawTexturedQuad(
                        pipeline = decoPremulPipeline,
                        texture = glowTex,
                        x = item.x,
                        y = item.y,
                        angleDeg = item.angleDeg,
                        width = 1.092 * item.scaleX,
                        height = 1.092 * item.scaleY,
                        tileRepeatX = 1f,
                        tileRepeatY = 1f,
                        r = ((gc ushr 16) and 0xFF) / 255f,
                        g = ((gc ushr 8) and 0xFF) / 255f,
                        b = (gc and 0xFF) / 255f,
                        a = glowA,
                        blendMode = 0f,
                        maskMode = floorMaskMode,
                        maskFirstUnit = 2
                    )
                }
                continue
            }
            flushPendingFloorBatch()
            if (item.kind == DecorationKind.Planet) {
                grabFresh = false
                invalidateDecoState()
                drawPlanetDecoration(item, masks, pxPerUnit, snapshot.timeInLevel)
                continue
            }
            val tex = decorationTextureOf(item) ?: continue
            val (w, h) = decorationWorldSize(item, tex, pxPerUnit)
            if (abs(w) < 1e-6 || abs(h) < 1e-6) continue
            if (!isDecorationVisible(item.x, item.y, w, h)) continue
            val maskMode = resolveDecorationMasks(
                item,
                itemHalfDiag = hypot(w, h) * 0.5
            )
            if (maskMode < 0f) continue

            val bmCode: Float
            val pipeline: GfxPipeline
            val needsReadback: Boolean
            when (item.blend) {
                DecorationBlend.Screen -> {
                    bmCode = 1f; pipeline = decoScreenPipeline; needsReadback = false; grabFresh = false
                }
                DecorationBlend.LinearDodge -> {
                    bmCode = 2f; pipeline = decoPremulPipeline; needsReadback = false; grabFresh = false
                }
                DecorationBlend.Overlay -> {
                    bmCode = 3f; pipeline = decoOpaquePipeline; needsReadback = true
                }
                DecorationBlend.SoftLight -> {
                    bmCode = 4f; pipeline = decoOpaquePipeline; needsReadback = true
                }
                DecorationBlend.Difference -> {
                    bmCode = 5f; pipeline = decoOpaquePipeline; needsReadback = true
                }
                DecorationBlend.Multiply -> {
                    bmCode = 6f; pipeline = decoMultiplyPipeline; needsReadback = false; grabFresh = false
                }
                DecorationBlend.None -> {
                    bmCode = 0f; pipeline = decoPremulPipeline; needsReadback = false; grabFresh = false
                }
            }

            if (needsReadback && currentTarget != null && grabTarget != null) {
                if (!grabFresh) {
                    device.copyRenderTarget(currentTarget, grabTarget)
                    device.bindRenderTarget(currentTarget, fullVp, null)
                    device.setCamera(viewProj)
                    invalidateDecoState()
                }
                grabFresh = false
            }

            Mat4.trs(
                item.x.toFloat(),
                item.y.toFloat(),
                (item.angleDeg * PI / 180.0).toFloat(),
                w.toFloat(),
                h.toFloat(),
                0f,
                decoMat
            )

            if (pipeline !== lastPipe) {
                device.bindPipeline(pipeline)
                device.setUniformMat4("uViewProj", viewProj)
                device.setUniform2f("uViewportSize", vpW, vpH)
                lastPipe = pipeline
                lastTex = null
                lastBlend = -1f
                lastMaskDirty = true
                lastBgTexBound = false
            }
            if (!lastQuadBound) {
                device.bindVertexBuffer(planetMesh.vertexBuffer)
                device.bindIndexBuffer(planetMesh.indexBuffer)
                lastQuadBound = true
            }
            device.setUniformMat4("uModel", decoMat)
            if (tex !== lastTex) {
                device.setUniformTexture("uMap", tex, 0)
                lastTex = tex
            }
            if (needsReadback && grabTarget != null && !lastBgTexBound) {
                device.setUniformTexture("uBgTex", grabTarget!!.colorTexture, 1)
                lastBgTexBound = true
            }
            device.setUniform4f("uColor", item.r, item.g, item.b, item.a)
            device.setUniform2f("uTileRepeat", item.tileRepeatX, item.tileRepeatY)
            if (bmCode != lastBlend) {
                device.setUniform1f("uBlendMode", bmCode)
                lastBlend = bmCode
            }
            if (maskMode > 0.5f) {
                bindMatchedMasks(maskMode, firstUnit = 2)
                lastMaskDirty = true
            } else if (lastMaskDirty) {
                device.setUniform1f("uMaskMode", 0f)
                device.setUniform1f("uMaskCount", 0f)
                lastMaskDirty = false
            }
            device.drawIndexed(planetMesh.indexCount, 1)
        }
        flushPendingFloorBatch()
    }

    private fun appendFloorDecoration(batch: TileBatch, item: DecorationRenderItem, fl: com.adoktl.play.FloorObjectRender) {
        val texSeed = if (fl.style == "Standard") {
            val h = kotlin.math.sin((item.id + 1) * 12.9898) * 43758.5453
            1f + (h - floor(h)).toFloat() * 10f
        } else 0f
        batch.append(
            TileRenderInfo(
                index = item.id,
                x = item.x,
                y = item.y,
                rotationRad = item.angleDeg * PI / 180.0,
                scaleX = item.scaleX,
                scaleY = item.scaleY,
                opacity = item.a.toDouble(),
                color = fl.color,
                bgColor = fl.bgColor,
                prevAngle = -180.0,
                angle = fl.angle,
                midspin = fl.midspin,
                trackStyle = fl.style,
                layerZ = 0f,
                texSeed = texSeed,
                iconType = fl.iconType,
                iconAngle = fl.iconAngle,
                iconScale = fl.iconScale,
                iconOutline = fl.iconOutline
            )
        )
    }

    private fun bindSharedTileUniforms() {
        assets.tileTexture?.let {
            device.setUniformTexture("uTileTexture", it, 0)
            device.setUniform1f("uTexScale", 1f / 6.5f)
            device.setUniform1f("uTextureEnabled", 1f)
        } ?: device.setUniform1f("uTextureEnabled", 0f)
        assets.iconAtlas?.let {
            device.setUniformTexture("uIconAtlas", it, 1)
            device.setUniform1f("uIconAtlasCols", assets.iconAtlasCols.toFloat())
            device.setUniform1f("uIconAtlasRows", assets.iconAtlasRows.toFloat().coerceAtLeast(1f))
            device.setUniform1f("uIconSize", assets.iconSize)
        } ?: device.setUniform1f("uIconSize", 0f)
        assets.perlinTexture?.let {
            device.setUniformTexture("uPerlinTexture", it, 3)
            device.setUniform1f("uPerlinScale", 1f / 0.24f)
            device.setUniform1f("uPerlinStrength", 1.12f)
        }
        assets.iconOutlineAtlas?.let {
            device.setUniformTexture("uIconOutlineAtlas", it, 4)
            device.setUniform1f("uIconOutlineEnabled", 1f)
        } ?: device.setUniform1f("uIconOutlineEnabled", 0f)
        assets.gemTexture?.let {
            device.setUniformTexture("uGemTexture", it, 5)
        }
        device.setUniform1f("uMaskMode", 0f)
        device.setUniform1f("uMaskCount", 0f)
    }

    private fun bindBatchStyleUniforms(trackStyle: String) {
        val isGem = trackStyle == "Gems" && assets.gemTexture != null
        device.setUniform1f("uGemEnabled", if (isGem) 1f else 0f)
        val usePerlin = trackStyle == "Standard" && assets.perlinTexture != null
        device.setUniform1f("uPerlinEnabled", if (usePerlin) 1f else 0f)
        if (isGem) {
            device.setUniform1f("uEdgeGradient", 0f)
            device.setUniform1f("uEdgeTune", 1f)
            device.setUniform1f("uEdgeBaseBorder", 0f)
            return
        }
        val edgeDef = TRACK_STYLE_EDGE[trackStyle]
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
    }

    private fun flushFloorBatch(batch: TileBatch, maskMode: Float = 0f) {
        if (batch.count <= 0) return
        device.setCamera(viewProj)
        device.bindPipeline(objectTilePipeline)
        bindSharedTileUniforms()
        bindBatchStyleUniforms(batch.trackStyle)
        bindMatchedMasks(maskMode, firstUnit = 6)
        batch.upload(device)
        device.bindVertexBuffer(batch.vertexBuffer)
        device.bindIndexBuffer(batch.indexBuffer)
        device.bindInstanceBuffer(batch.instanceBuffer!!)
        device.drawIndexed(batch.indexCount, batch.count)
    }

    private fun drawPlanetDecoration(
        item: DecorationRenderItem,
        masks: List<DecorationRenderItem>,
        pxPerUnit: Double,
        timeInLevel: Double
    ) {
        val sx = (0.44 * item.scaleX).toFloat()
        val sy = (0.44 * item.scaleY).toFloat()
        if (abs(sx) < 1e-6f || abs(sy) < 1e-6f) return
        val maskMode = resolveDecorationMasks(
            item,
            itemHalfDiag = hypot(abs(sx), abs(sy)) * 1.5
        )
        if (maskMode < 0f) return

        // Draw additive PlanetGlow underneath the planet body, matching ADOFAI / ADOUAC Decoration.shader.
        val glowTex = assets.floorGlowTexture
        if (glowTex != null) {
            var gr = item.r
            var gg = item.g
            var gb = item.b
            var ga = 0.4f * item.a
            when (item.planetLook) {
                DecorationPlanetLook.DefaultRed -> { gr = 1f; gg = 0f; gb = 0f; ga = 0.4f * item.a }
                DecorationPlanetLook.DefaultBlue -> { gr = 0f; gg = 0f; gb = 1f; ga = 0.4f * item.a }
                DecorationPlanetLook.Gold -> { gr = 1f; gg = 0.90227073f; gb = 0.0039215684f; ga = 0.5019608f * item.a }
                DecorationPlanetLook.Overseer -> { gr = 0f; gg = 1f; gb = 0.99020815f; ga = 0.4f * item.a }
                DecorationPlanetLook.Custom -> Unit
            }
            if (ga > 0.002f) {
                val glowScale = 1.98 / 0.7
                drawTexturedQuad(
                    pipeline = decoPremulPipeline,
                    texture = glowTex,
                    x = item.x,
                    y = item.y,
                    angleDeg = item.angleDeg,
                    width = 0.44 * glowScale * item.scaleX,
                    height = 0.44 * glowScale * item.scaleY,
                    tileRepeatX = 1f,
                    tileRepeatY = 1f,
                    r = gr,
                    g = gg,
                    b = gb,
                    a = ga,
                    blendMode = 2f,
                    maskMode = maskMode,
                    maskFirstUnit = 2
                )
            }
        }

        val usePresetTint = item.planetLook == DecorationPlanetLook.Overseer || item.planetLook == DecorationPlanetLook.Custom
        val texture = when (item.planetLook) {
            DecorationPlanetLook.DefaultRed -> assets.planetTextures[0]
            DecorationPlanetLook.DefaultBlue -> assets.planetTextures[1]
            DecorationPlanetLook.Gold -> assets.planetTextures[3]
            DecorationPlanetLook.Overseer, DecorationPlanetLook.Custom -> assets.planetTextures[-1]
        }
        val frame = ((kotlin.math.floor(timeInLevel * 12.0).toInt() % 11) + 11) % 11
        Mat4.trs(item.x.toFloat(), item.y.toFloat(), (item.angleDeg * PI / 180.0).toFloat(), sx, sy, 0f, tmpMat)
        tmpMat.copyInto(planetInstances, 0)
        if (texture != null && !usePresetTint) {
            planetInstances[16] = 1f
            planetInstances[17] = 1f
            planetInstances[18] = 1f
            planetInstances[19] = item.a
        } else {
            planetInstances[16] = item.r
            planetInstances[17] = item.g
            planetInstances[18] = item.b
            planetInstances[19] = item.a
        }
        device.setCamera(viewProj)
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
        bindMatchedMasks(maskMode, firstUnit = 2)
        device.drawIndexed(planetMesh.indexCount, 1)
    }

    private fun invert2dTrs(
        x: Double,
        y: Double,
        angleDeg: Double,
        sx: Double,
        sy: Double,
        out: FloatArray
    ) {
        val rad = angleDeg * PI / 180.0
        val c = cos(rad)
        val s = sin(rad)
        val isx = if (abs(sx) > 1e-8) 1.0 / sx else 0.0
        val isy = if (abs(sy) > 1e-8) 1.0 / sy else 0.0
        // Inv(T * R * S) = S^-1 * R^T * T^-1
        val m00 = isx * c
        val m01 = isx * s
        val m10 = -isy * s
        val m11 = isy * c
        val tx = -(m00 * x + m01 * y)
        val ty = -(m10 * x + m11 * y)
        out[0] = m00.toFloat(); out[4] = m01.toFloat(); out[8] = 0f; out[12] = tx.toFloat()
        out[1] = m10.toFloat(); out[5] = m11.toFloat(); out[9] = 0f; out[13] = ty.toFloat()
        out[2] = 0f; out[6] = 0f; out[10] = 1f; out[14] = 0f
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
    }

    private fun blitScreenEffectCopy(sourceTex: GfxTexture) {
        device.bindPipeline(screenEffectPipeline)
        device.bindVertexBuffer(fullscreenMesh.vertexBuffer)
        device.bindIndexBuffer(fullscreenMesh.indexBuffer)
        device.setUniformTexture("uSourceTex", sourceTex, 0)
        device.setUniform1f("uPass", 6f)
        device.drawIndexed(fullscreenMesh.indexCount, 1)
    }

    private fun applyScreenTile(
        screen: ScreenEffectState,
        current: GfxRenderTarget,
        scratch: GfxRenderTarget
    ): Pair<GfxRenderTarget, GfxRenderTarget> {
        if (abs(screen.tileX - 1f) <= 1e-4f && abs(screen.tileY - 1f) <= 1e-4f) {
            return current to scratch
        }
        val vp = GfxViewport(0, 0, scratch.width, scratch.height)
        device.bindRenderTarget(scratch, vp, null)
        device.bindPipeline(screenEffectPipeline)
        device.bindVertexBuffer(fullscreenMesh.vertexBuffer)
        device.bindIndexBuffer(fullscreenMesh.indexBuffer)
        device.setUniformTexture("uSourceTex", current.colorTexture, 0)
        device.setUniform2f("uTile", screen.tileX, screen.tileY)
        device.setUniform1f("uPass", 0f)
        device.drawIndexed(fullscreenMesh.indexCount, 1)
        return scratch to current
    }

    private fun applyScreenScroll(
        screen: ScreenEffectState,
        current: GfxRenderTarget,
        scratch: GfxRenderTarget
    ): Pair<GfxRenderTarget, GfxRenderTarget> {
        if (!screen.scroll || (abs(screen.scrollX) <= 1e-5f && abs(screen.scrollY) <= 1e-5f)) {
            return current to scratch
        }
        val vp = GfxViewport(0, 0, scratch.width, scratch.height)
        device.bindRenderTarget(scratch, vp, null)
        device.bindPipeline(screenEffectPipeline)
        device.bindVertexBuffer(fullscreenMesh.vertexBuffer)
        device.bindIndexBuffer(fullscreenMesh.indexBuffer)
        device.setUniformTexture("uSourceTex", current.colorTexture, 0)
        device.setUniform2f("uScroll", screen.scrollX, screen.scrollY)
        device.setUniform1f("uPass", 1f)
        device.drawIndexed(fullscreenMesh.indexCount, 1)
        return scratch to current
    }

    private fun applyBloom(
        screen: ScreenEffectState,
        current: GfxRenderTarget,
        scratch: GfxRenderTarget
    ): Pair<GfxRenderTarget, GfxRenderTarget> {
        val ba = bloomTargetA
        val bb = bloomTargetB
        if (!screen.bloom || screen.bloomIntensity <= 1e-4f || ba == null || bb == null) {
            return current to scratch
        }
        val bVp = GfxViewport(0, 0, ba.width, ba.height)
        val fVp = GfxViewport(0, 0, scratch.width, scratch.height)
        val texelW = 1f / max(1, ba.width)
        val texelH = 1f / max(1, ba.height)

        device.bindPipeline(screenEffectPipeline)
        device.bindVertexBuffer(fullscreenMesh.vertexBuffer)
        device.bindIndexBuffer(fullscreenMesh.indexBuffer)

        // Pass 2: Luminance threshold -> bloomTargetA (198p-scaled, matching ADOUAC VideoBloom)
        device.bindRenderTarget(ba, bVp, null)
        device.setUniformTexture("uSourceTex", current.colorTexture, 0)
        device.setUniform1f("uParam2", screen.bloomThreshold.coerceIn(0f, 1f))
        device.setUniform1f("uPass", 2f)
        device.drawIndexed(fullscreenMesh.indexCount, 1)

        // Pass 3/4: ADOUAC VideoBloom iterative sqrt(2)-scaled blur across 198p targets
        val k = 198.0 / max(1, viewportHeight)
        val radius = 50.0 * k
        var srcTarget: GfxRenderTarget = ba
        var dstTarget: GfxRenderTarget = bb
        if (radius > 0.0) {
            val scale = when {
                radius < 10.0 -> 0.1 * radius * 1.468417
                radius < 36.3287 -> 0.127368 * radius + 0.194737
                else -> 0.8 * kotlin.math.sqrt(radius)
            }.coerceAtLeast(0.0)
            val iterations = scale.toInt().coerceIn(0, 12)
            val fraction = (scale - scale.toInt()).toFloat().coerceIn(0f, 1f)
            var step = 1f
            var sign = if (iterations != 0) 1f else -1f
            device.setUniform2f("uSourceTexel", texelW, texelH)
            for (i in 0 until iterations) {
                sign = if (i % 2 != 0) -1f else 1f
                device.bindRenderTarget(dstTarget, bVp, null)
                device.setUniformTexture("uSourceTex", srcTarget.colorTexture, 0)
                device.setUniform4f("uParam0", sign * step * (4f / 3f), step / 3f, sign * step / 3f, -step * (4f / 3f))
                device.setUniform1f("uPass", 3f)
                device.drawIndexed(fullscreenMesh.indexCount, 1)
                val tmp = srcTarget; srcTarget = dstTarget; dstTarget = tmp
                step *= 1.4142135f
            }
            device.bindRenderTarget(dstTarget, bVp, null)
            device.setUniformTexture("uSourceTex", srcTarget.colorTexture, 0)
            device.setUniform4f("uParam0", -sign * step * (4f / 3f), step / 3f, -sign * step / 3f, -step * (4f / 3f))
            device.setUniform1f("uParam2", fraction)
            device.setUniform1f("uPass", 4f)
            device.drawIndexed(fullscreenMesh.indexCount, 1)
            srcTarget = dstTarget
        }

        // Pass 5: Additive bloom composite onto scratch (ADOUAC scales intensity by 0.5f)
        val bc = screen.bloomColor
        val br = ((bc shr 16) and 0xFF) / 255f
        val bg = ((bc shr 8) and 0xFF) / 255f
        val bbl = (bc and 0xFF) / 255f
        device.bindRenderTarget(scratch, fVp, null)
        device.setUniformTexture("uSourceTex", current.colorTexture, 0)
        device.setUniformTexture("uBloomTex", srcTarget.colorTexture, 1)
        device.setUniform4f("uParam0", 0.5f * screen.bloomIntensity, 0f, 0f, 0f)
        device.setUniform4f("uParam1", br, bg, bbl, 1f)
        device.setUniform1f("uPass", 5f)
        device.drawIndexed(fullscreenMesh.indexCount, 1)
        return scratch to current
    }

    private fun runFilterSlot(
        slot: FilterRenderSlot,
        current: GfxRenderTarget,
        scratch: GfxRenderTarget
    ): Pair<GfxRenderTarget, GfxRenderTarget> {
        val pipeline = getFilterPipeline(slot.name) ?: return current to scratch
        if (slot.name.equals("GaussianBlur", ignoreCase = true) ||
            slot.name.equals("Blur_GaussianBlur", ignoreCase = true)
        ) {
            val mid = pongTarget ?: scratch
            val vp = GfxViewport(0, 0, mid.width, mid.height)
            device.bindRenderTarget(mid, vp, null)
            bindAndDrawFilter(pipeline, slot, current.colorTexture, mid.width, mid.height, 1f, 0f)
            device.bindRenderTarget(scratch, vp, null)
            bindAndDrawFilter(pipeline, slot, mid.colorTexture, scratch.width, scratch.height, 0f, 1f)
            return scratch to current
        }
        val vp = GfxViewport(0, 0, scratch.width, scratch.height)
        device.bindRenderTarget(scratch, vp, null)
        bindAndDrawFilter(pipeline, slot, current.colorTexture, scratch.width, scratch.height, 1f, 1f)
        return scratch to current
    }

    private fun bindAndDrawFilter(
        pipeline: GfxPipeline,
        slot: FilterRenderSlot,
        sourceTex: GfxTexture,
        width: Int,
        height: Int,
        dirX: Float,
        dirY: Float
    ) {
        fun f(vararg keys: String, default: Float): Float {
            for (k in keys) {
                slot.fields[k]?.getOrNull(0)?.let { return it }
            }
            return default
        }

        fun colorField(vararg keys: String, dr: Float = 1f, dg: Float = 1f, db: Float = 1f, da: Float = 1f): FloatArray {
            for (k in keys) {
                val arr = slot.fields[k]
                if (arr != null && arr.size >= 4) return arr
            }
            for ((k, arr) in slot.fields) {
                if (k.contains("Color", ignoreCase = true) && !k.equals("ColorR", true) &&
                    !k.equals("ColorG", true) && !k.equals("ColorB", true) && arr.size >= 4
                ) {
                    return arr
                }
            }
            return floatArrayOf(dr, dg, db, da)
        }

        var p0x = slot.intensity
        var p0y = 0f
        var p0z = 0f
        var p0w = 0f
        var p1x = dirX
        var p1y = dirY
        var p1z = 0f
        var p1w = 0f
        var color0 = colorField("ColorRGB", "GlowColor", "_Color", "Color", "FogColor", "VignettingColor")

        when (GlFilterShaders.resolveKey(slot.name)) {
            "Grayscale", "Sepia" -> p0x = f("Intensity", "_Fade", default = slot.intensity)
            "Invert" -> p0x = f("_Fade", "Intensity", default = slot.intensity)
            "Contrast" -> p0x = f("Contrast", default = 1f + slot.intensity)
            "BrightContrastSat" -> {
                p0x = f("Brightness", "_Brightness", default = 1f)
                p0y = f("Saturation", default = 1f)
                p0z = f("Contrast", default = 1f)
            }
            "ColorRGB" -> {
                p0x = f("ColorR", default = 0f)
                p0y = f("ColorG", default = 0f)
                p0z = f("ColorB", default = 0f)
                color0 = colorField("ColorRGB", "_Color", "Color")
            }
            "AdjustColorRGB" -> {
                p0x = f("ColorR", default = 0f)
                p0y = f("ColorG", default = 0f)
                p0z = f("ColorB", default = 0f)
            }
            "ColorsHSV" -> {
                p0x = f("_HueShift", "HueShift", default = 0f)
                p0y = f("_Saturation", "Saturation", default = 1f)
                p0z = f("_ValueBrightness", "ValueBrightness", default = 1f)
                p0w = f("Speed", default = 0f)
            }
            "ColorThreshold" -> {
                p0x = f("Threshold", "_Value", "Posterize", "Value", default = 0.5f)
                p0y = f("Value2", "Smooth", default = 0.1f)
            }
            "Vignetting" -> {
                p0x = f("Vignetting", default = 1f)
                p0y = f("VignettingFull", default = 0f)
                p0z = f("VignettingDirt", default = 0f)
                color0 = colorField("VignettingColor", dr = 0f, dg = 0f, db = 0f, da = 1f)
            }
            "Posterize" -> p0x = f("Posterize", default = 64f)
            "Aberration" -> p0x = f("Offset", "Value", default = 0.02f)
            "Pixelate" -> {
                p0x = f("_Pixelisation", "Pixelisation", default = 4f)
                p0y = f("_SizeX", default = 1f)
                p0z = f("_SizeY", default = 1f)
            }
            "Handheld" -> p0x = f("Brightness", default = 0.2f)
            "LED" -> p0x = f("Size", default = 5f)
            "VHS" -> p0x = f("TRACKING", "Value", default = 0.212f)
            "VcrDistortion" -> p0x = f("Distortion", "Value", default = 1f)
            "TVOldMovie" -> p0x = f("Value", "Intensity", default = 1f)
            "Static" -> p0x = f("Fade", default = 1f)
            "Grain" -> p0x = f("Value", default = 32f)
            "Compression" -> p0x = f("Parasite", default = 3f)
            "Blur" -> p0x = f("Amount", "FastFilter", default = 2f)
            "BlurFocus" -> {
                p0x = f("_Size", "Size", default = 5f)
                p0y = f("CenterX", default = 0f)
                p0z = f("CenterY", default = 0f)
            }
            "BlurArea" -> {
                p0x = f("BlurAmount", "Amount", "_Amount", default = 1f)
                p0y = f("CenterX", default = 0f)
                p0z = f("CenterY", default = 0f)
                p0w = f("Size", default = 0.5f)
            }
            "GaussianBlur" -> p0x = f("Size", default = 1f)
            "RadialBlur" -> p0x = f("Intensity", default = 0.025f)
            "Glow" -> {
                p0x = f("Amount", "FastFilter", default = 4f)
                p0y = f("Threshold", default = 0.5f)
                p0z = f("Intensity", default = 2.25f)
                color0 = colorField("GlowColor", "_Color", "Color")
            }
            "Sharpen" -> {
                p0x = f("Value2", default = 1f)
                p0y = f("Value", default = 4f)
            }
            "Fisheye" -> p0x = f("Distortion", default = 0.35f)
            "Waves" -> p0x = f("WaveIntensity", default = 32f)
            "DistortionDream" -> {
                p0x = f("Distortion", "Value", default = 1.5f)
                p0y = f("Speed", default = 1.2f)
            }
            "DistortionShockWave" -> {
                p0x = f("Speed", "Distortion", "Value", default = 1f)
                p0y = f("Size", default = 1f)
                p0z = f("PosX", "CenterX", default = 0f)
                p0w = f("PosY", "CenterY", default = 0f)
            }
            "Rain" -> p0x = f("Intensity", default = 0.5f)
            "AtmosphereFog" -> {
                p0x = f("Intensity", "Density", default = 0.6f)
                color0 = colorField("FogColor", "_Color", "Color", dr = 0.2f, dg = 0.2f, db = 0.2f, da = 1f)
            }
            "Blizzard" -> p0x = f("_Speed", "Speed", default = 1f)
            "PixelSnow" -> p0x = f("Threshold", default = 1f)
            "HexagonBlack" -> p0x = f("Value", default = 1f)
            "Neon" -> p0x = f("EdgeWeight", default = 7.5f)
            "EdgeSigmoid" -> p0x = f("Gain", "Value", default = 3f)
            "ThermaVision" -> p0x = f("_Value", "Value", default = 1f)
            "VisionTunnel" -> {
                p0x = f("Value", default = 0.6f)
                p0y = f("Value2", default = 0.1f)
                color0 = colorField("Color", "_Color", dr = 0f, dg = 0f, db = 0f, da = 1f)
            }
            "Drawing" -> p0x = f("Fade_With_Original", "Intensity", default = 1f)
            "OilPaint" -> p0x = f("Value", default = 1f)
            "WaterDrop" -> p0x = f("Distortion", default = 8f)
            "LightWater" -> p0x = f("Intensity", default = 2.4f)
            "MotionBlur" -> p0x = f("Intensity", default = slot.intensity)
            else -> {
                val first = slot.fields.values.firstOrNull()
                if (first != null) {
                    p0x = first[0]; p0y = first[1]; p0z = first[2]; p0w = first[3]
                }
            }
        }

        device.bindPipeline(pipeline)
        device.bindVertexBuffer(fullscreenMesh.vertexBuffer)
        device.bindIndexBuffer(fullscreenMesh.indexBuffer)
        device.setUniformTexture("uSourceTex", sourceTex, 0)
        device.setUniform2f("uScreenResolution", width.toFloat(), height.toFloat())
        device.setUniform1f("uTimeX", slot.timeX)
        device.setUniform1f("uIntensity", slot.intensity)
        device.setUniform4f("uParam0", p0x, p0y, p0z, p0w)
        device.setUniform4f("uParam1", p1x, p1y, p1z, p1w)
        device.setUniform4f("uColor0", color0[0], color0[1], color0[2], color0[3])
        device.drawIndexed(fullscreenMesh.indexCount, 1)
    }

    fun warmUpFilters(filterNames: List<String>) {
        for (name in filterNames) {
            getFilterPipeline(name)
        }
    }

    private fun getFilterPipeline(filterName: String): GfxPipeline? {
        if (filterPipelines.containsKey(filterName)) return filterPipelines[filterName]
        val created = device.createFilterPipeline(
            filterName,
            GfxPipelineDesc(
                key = GfxPipelineKey.FILTER,
                vertexLayout = SPRITE_VERTEX_LAYOUT,
                instanceLayout = null,
                blend = GfxBlendMode.OPAQUE,
                depthTest = false,
                depthWrite = false
            )
        )
        filterPipelines[filterName] = created
        return created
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

    private fun drawTilesWithSyncedDecorations(snapshot: FrameSnapshot, currentTarget: GfxRenderTarget?) {
        val tiles = snapshot.tiles
        orderedTilesScratch.clear()
        var prevIndex = Int.MAX_VALUE
        var descendingSorted = true
        // LevelPlayer emits ascending tile indices; walk backwards for zero-sort painter's order (highest index first).
        for (i in tiles.size - 1 downTo 0) {
            val tile = tiles[i]
            if (tile.opacity <= 0.001) continue
            if (!isVisible(tile)) continue
            if (tile.index > prevIndex) descendingSorted = false
            prevIndex = tile.index
            orderedTilesScratch.add(tile)
        }
        if (!descendingSorted && orderedTilesScratch.isNotEmpty()) {
            orderedTilesScratch.sortByDescending { it.index }
        }

        syncedDecosScratch.clear()
        for (item in snapshot.frontDecorations) {
            if (item.syncFloorDepth) syncedDecosScratch.add(item)
        }
        if (syncedDecosScratch.size > 1) {
            syncedDecosScratch.sortWith(SYNCED_DECO_COMPARATOR)
        }

        if (orderedTilesScratch.isEmpty() && syncedDecosScratch.isEmpty()) return

        tileRunScratch.clear()
        var runIndex = 0
        var currentKeyLong = Long.MIN_VALUE
        var currentKeyStr: String? = null
        var currentMesh: TileMeshAsset? = null
        var lastTrackStyle: String? = null
        var tilePipelineDirty = true
        var syncedIdx = 0
        val syncedCount = syncedDecosScratch.size

        fun ensureTilePipeline() {
            if (!tilePipelineDirty) return
            device.setCamera(viewProj)
            device.bindPipeline(tilePipeline)
            bindSharedTileUniforms()
            lastTrackStyle = null
            tilePipelineDirty = false
        }

        fun flushRun() {
            val mesh = currentMesh ?: return
            val count = tileRunScratch.count
            if (count <= 0) return
            ensureTilePipeline()
            if (mesh.trackStyle != lastTrackStyle) {
                bindBatchStyleUniforms(mesh.trackStyle)
                lastTrackStyle = mesh.trackStyle
            }
            val runBuf = if (runIndex < tileRunBuffers.size) {
                tileRunBuffers[runIndex]
            } else {
                RunInstanceBuffer().also { tileRunBuffers.add(it) }
            }
            runIndex++
            runBuf.upload(device, tileRunScratch.data, count)
            device.bindVertexBuffer(mesh.vertexBuffer)
            device.bindIndexBuffer(mesh.indexBuffer)
            device.bindInstanceBuffer(runBuf.buffer!!)
            device.drawIndexed(mesh.indexCount, count)
            tileRunScratch.clear()
        }

        fun flushSyncedFloor(floor: Int) {
            flushRun()
            singleSyncSliceScratch.clear()
            while (syncedIdx < syncedCount && syncedDecosScratch[syncedIdx].floor == floor) {
                singleSyncSliceScratch.add(syncedDecosScratch[syncedIdx++])
            }
            if (singleSyncSliceScratch.isNotEmpty()) {
                drawDecorations(snapshot, singleSyncSliceScratch, snapshot.decorationMasks, currentTarget, syncFilter = true)
                tilePipelineDirty = true
            }
        }

        val tileCount = orderedTilesScratch.size
        for (i in 0 until tileCount) {
            val tile = orderedTilesScratch[i]
            while (syncedIdx < syncedCount && syncedDecosScratch[syncedIdx].floor > tile.index) {
                flushSyncedFloor(syncedDecosScratch[syncedIdx].floor)
            }
            val fastKey = packTileShapeKey(tile)
            if (fastKey != Long.MIN_VALUE) {
                if (fastKey != currentKeyLong) {
                    flushRun()
                    currentKeyLong = fastKey
                    currentKeyStr = null
                    currentMesh = tileMeshesByKey.getOrPut(fastKey) { createTileMeshAsset(tile) }
                }
            } else {
                val key = shapeKey(tile)
                if (key != currentKeyStr) {
                    flushRun()
                    currentKeyLong = Long.MIN_VALUE
                    currentKeyStr = key
                    currentMesh = tileMeshes.getOrPut(key) { createTileMeshAsset(tile) }
                }
            }
            tileRunScratch.append(tile, tmpMat)

            val nextTileIndex = if (i + 1 < tileCount) orderedTilesScratch[i + 1].index else Int.MIN_VALUE
            while (syncedIdx < syncedCount && syncedDecosScratch[syncedIdx].floor > nextTileIndex) {
                flushSyncedFloor(syncedDecosScratch[syncedIdx].floor)
            }
        }
        flushRun()
        while (syncedIdx < syncedCount) {
            flushSyncedFloor(syncedDecosScratch[syncedIdx].floor)
        }
        orderedTilesScratch.clear()
        syncedDecosScratch.clear()
        singleSyncSliceScratch.clear()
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
        val instBuf = planetInstanceBuffer ?: return
        device.bindPipeline(spritePipeline)
        device.bindVertexBuffer(planetMesh.vertexBuffer)
        device.bindIndexBuffer(planetMesh.indexBuffer)
        device.bindInstanceBuffer(instBuf)
        device.setUniform1f("uMaskMode", 0f)
        device.setUniform1f("uMaskCount", 0f)
        var lastUseTex = -1
        var lastTex: GfxTexture? = null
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
            device.updateBuffer(instBuf, planetInstances, 20)
            if (texture != null) {
                if (texture !== lastTex) {
                    device.setUniformTexture("uPlanetTexture", texture, 0)
                    lastTex = texture
                }
                if (lastUseTex != 1) {
                    device.setUniform1f("uUseTexture", 1f)
                    device.setUniform1f("uFrame", frame.toFloat())
                    device.setUniform4f("uTint", 1f, 1f, 1f, 1f)
                    lastUseTex = 1
                }
            } else if (lastUseTex != 0) {
                device.setUniform1f("uUseTexture", 0f)
                lastUseTex = 0
            }
            device.drawIndexed(planetMesh.indexCount, 1)
        }
    }

    private fun isDecorationVisible(x: Double, y: Double, w: Double, h: Double): Boolean {
        val m = viewProj
        val fx = x.toFloat()
        val fy = y.toFloat()
        val cw = m[3] * fx + m[7] * fy + m[15]
        if (cw <= 0f) return false
        val invW = 1f / cw
        val nx = (m[0] * fx + m[4] * fy + m[12]) * invW
        val ny = (m[1] * fx + m[5] * fy + m[13]) * invW
        val halfDiag = (hypot(w, h) * 0.5).toFloat()
        val rx = (abs(m[0]) + abs(m[4])) * halfDiag * invW
        val ry = (abs(m[1]) + abs(m[5])) * halfDiag * invW
        return nx + rx >= -1.25f && nx - rx <= 1.25f && ny + ry >= -1.25f && ny - ry <= 1.25f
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

    /**
     * Backend-neutral MultiPlanet indicator using standard [trailPipeline] triangle
     * ribbons and [spritePipeline] instanced quads so it works across all [GfxDevice] APIs.
     */
    private fun drawMultiPlanetIndicator(snapshot: FrameSnapshot) {
        val mp = snapshot.multiPlanet ?: return
        indicatorVertices.clear()
        indicatorIndices.clear()
        var spriteCount = 0

        if (mp.planetCount > 2 && snapshot.planets.size > 2) {
            if (mp.orbitRadius > 0.05) {
                appendRingStrip(
                    cx = mp.orbitCenterX,
                    cy = mp.orbitCenterY,
                    radius = mp.orbitRadius,
                    halfWidth = 0.048,
                    r = 0.72f, g = 0.88f, b = 1.0f, alpha = 0.34f,
                    segments = 48
                )
            }
            val ordered = snapshot.planets.sortedBy {
                atan2(it.y - mp.orbitCenterY, it.x - mp.orbitCenterX)
            }
            for (k in ordered.indices) {
                val a = ordered[k]
                val b = ordered[(k + 1) % ordered.size]
                appendSegmentStrip(
                    a.x, a.y, b.x, b.y,
                    halfWidth = 0.032,
                    r = 0.78f, g = 0.90f, b = 1.0f, alpha = 0.22f
                )
            }
            val pulse = 0.025 * sin(snapshot.timeInLevel * 7.5)
            for (idx in snapshot.planets.indices) {
                val p = snapshot.planets[idx]
                if (!p.moving && idx == 0) continue
                val hex = PLANET_COLORS.getOrElse(p.id) { PLANET_COLORS[0] }
                val pr = (((hex shr 16) and 0xFF) / 255f) * 0.65f + 0.35f
                val pg = (((hex shr 8) and 0xFF) / 255f) * 0.65f + 0.35f
                val pb = ((hex and 0xFF) / 255f) * 0.65f + 0.35f
                appendRingStrip(
                    cx = p.x,
                    cy = p.y,
                    radius = if (p.moving) 0.33 + pulse else 0.29,
                    halfWidth = if (p.moving) 0.050 else 0.034,
                    r = pr, g = pg, b = pb,
                    alpha = if (p.moving) 0.72f else 0.30f,
                    segments = 28
                )
            }
        }

        for (cue in mp.cues) {
            val isAdd = cue.targetPlanets > cue.prevPlanets
            val isTwo = cue.targetPlanets <= 2
            val cr = when {
                isAdd -> 0.36f
                isTwo -> 1.0f
                else -> 1.0f
            }
            val cg = when {
                isAdd -> 0.78f
                isTwo -> 0.40f
                else -> 0.78f
            }
            val cb = when {
                isAdd -> 1.0f
                isTwo -> 0.36f
                else -> 0.32f
            }
            appendRingStrip(
                cx = cue.x,
                cy = cue.y,
                radius = 0.42,
                halfWidth = 0.048,
                r = cr, g = cg, b = cb,
                alpha = (0.28f + 0.42f * cue.proximity).coerceIn(0f, 0.85f),
                segments = 36
            )
            if (cue.triggerBurst > 0.01f) {
                val burstR = 0.38 + (1.0 - cue.triggerBurst) * 0.85
                appendRingStrip(
                    cx = cue.x,
                    cy = cue.y,
                    radius = burstR,
                    halfWidth = 0.075,
                    r = cr, g = cg, b = cb,
                    alpha = (0.72f * cue.triggerBurst).coerceIn(0f, 1f),
                    segments = 40
                )
            }

            // Rotating mini constellation dots showing exact target planet count (2..8)
            val badgeX = cue.x
            val badgeY = cue.y + 0.52
            val orbitR = 0.14
            val dotScale = 0.095f
            val rotOffset = snapshot.timeInLevel * 1.4
            val needed = spriteCount + cue.targetPlanets
            if (needed * 20 > indicatorSpriteInstances.size) {
                indicatorSpriteInstances = indicatorSpriteInstances.copyOf(max(needed * 20, indicatorSpriteInstances.size * 2))
            }
            for (k in 0 until cue.targetPlanets) {
                val theta = rotOffset + 2.0 * PI * k / cue.targetPlanets.coerceAtLeast(1)
                val dx = badgeX + cos(theta) * orbitR
                val dy = badgeY + sin(theta) * orbitR
                val color = PLANET_COLORS.getOrElse(k) { PLANET_COLORS[0] }
                val base = spriteCount * 20
                Mat4.trs(dx.toFloat(), dy.toFloat(), 0f, dotScale, dotScale, 0.25f, tmpMat)
                tmpMat.copyInto(indicatorSpriteInstances, base)
                indicatorSpriteInstances[base + 16] = ((color shr 16) and 0xFF) / 255f
                indicatorSpriteInstances[base + 17] = ((color shr 8) and 0xFF) / 255f
                indicatorSpriteInstances[base + 18] = (color and 0xFF) / 255f
                indicatorSpriteInstances[base + 19] = (0.55f + 0.45f * cue.proximity).coerceIn(0f, 1f)
                spriteCount++
            }
        }

        if (indicatorIndices.size > 0 && indicatorVertices.size > 0) {
            if (indicatorVertexBuffer == null) {
                indicatorVertexBuffer = device.createBuffer(
                    GfxBufferDesc(GfxBufferKind.VERTEX, GfxBufferUsage.DYNAMIC, 32768 * 4)
                )
            }
            if (indicatorIndexBuffer == null) {
                indicatorIndexBuffer = device.createBuffer(
                    GfxBufferDesc(GfxBufferKind.INDEX, GfxBufferUsage.DYNAMIC, 16384 * 4)
                )
            }
            device.updateBuffer(indicatorVertexBuffer!!, indicatorVertices.data, indicatorVertices.size)
            device.updateIndexBuffer(indicatorIndexBuffer!!, indicatorIndices.data, indicatorIndices.size)
            device.bindPipeline(trailPipeline)
            device.bindVertexBuffer(indicatorVertexBuffer!!)
            device.bindIndexBuffer(indicatorIndexBuffer!!)
            device.drawIndexed(indicatorIndices.size, 1)
        }

        if (spriteCount > 0) {
            if (indicatorSpriteBuffer == null) {
                indicatorSpriteBuffer = device.createBuffer(
                    GfxBufferDesc(GfxBufferKind.INSTANCE, GfxBufferUsage.DYNAMIC, 64 * 20 * 4)
                )
            }
            device.updateBuffer(indicatorSpriteBuffer!!, indicatorSpriteInstances, spriteCount * 20)
            device.bindPipeline(spritePipeline)
            device.bindVertexBuffer(planetMesh.vertexBuffer)
            device.bindIndexBuffer(planetMesh.indexBuffer)
            device.bindInstanceBuffer(indicatorSpriteBuffer!!)
            device.setUniform1f("uUseTexture", 0f)
            device.setUniform4f("uTint", 1f, 1f, 1f, 1f)
            device.drawIndexed(planetMesh.indexCount, spriteCount)
        }
    }

    private fun appendRingStrip(
        cx: Double,
        cy: Double,
        radius: Double,
        halfWidth: Double,
        r: Float,
        g: Float,
        b: Float,
        alpha: Float,
        segments: Int
    ) {
        if (radius <= 0.0 || alpha <= 0.001f || segments < 3) return
        val innerR = max(0.005, radius - halfWidth)
        val outerR = radius + halfWidth
        val base = indicatorVertices.size / TrailBuilder.FLOATS_PER_VERTEX
        for (i in 0..segments) {
            val theta = (2.0 * PI * i) / segments
            val c = cos(theta)
            val s = sin(theta)
            appendIndicatorVertex(cx + c * innerR, cy + s * innerR, r, g, b, alpha, 0.5f, 0f)
            appendIndicatorVertex(cx + c * outerR, cy + s * outerR, r, g, b, alpha, 0.5f, 1f)
        }
        for (i in 0 until segments) {
            val v0 = base + i * 2
            indicatorIndices.add(v0); indicatorIndices.add(v0 + 1); indicatorIndices.add(v0 + 3)
            indicatorIndices.add(v0); indicatorIndices.add(v0 + 3); indicatorIndices.add(v0 + 2)
        }
    }

    private fun appendSegmentStrip(
        x0: Double,
        y0: Double,
        x1: Double,
        y1: Double,
        halfWidth: Double,
        r: Float,
        g: Float,
        b: Float,
        alpha: Float
    ) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len = hypot(dx, dy)
        if (len < 1e-4 || alpha <= 0.001f) return
        val nx = (-dy / len) * halfWidth
        val ny = (dx / len) * halfWidth
        val base = indicatorVertices.size / TrailBuilder.FLOATS_PER_VERTEX
        appendIndicatorVertex(x0 - nx, y0 - ny, r, g, b, alpha, 0.5f, 0f)
        appendIndicatorVertex(x0 + nx, y0 + ny, r, g, b, alpha, 0.5f, 1f)
        appendIndicatorVertex(x1 + nx, y1 + ny, r, g, b, alpha, 0.5f, 1f)
        appendIndicatorVertex(x1 - nx, y1 - ny, r, g, b, alpha, 0.5f, 0f)
        indicatorIndices.add(base); indicatorIndices.add(base + 1); indicatorIndices.add(base + 2)
        indicatorIndices.add(base); indicatorIndices.add(base + 2); indicatorIndices.add(base + 3)
    }

    private fun appendIndicatorVertex(
        x: Double,
        y: Double,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        u: Float,
        v: Float
    ) {
        indicatorVertices.add(x.toFloat()); indicatorVertices.add(y.toFloat()); indicatorVertices.add(0f)
        indicatorVertices.add(r); indicatorVertices.add(g); indicatorVertices.add(b); indicatorVertices.add(a)
        indicatorVertices.add(u); indicatorVertices.add(v)
    }

    private fun createTileMeshAsset(tile: TileRenderInfo): TileMeshAsset {
        val mesh = TileMeshGenerator.generateTileMesh(
            tile.prevAngle, tile.angle, tile.midspin, tile.trackStyle
        )
        return TileMeshAsset(tile.trackStyle.ifBlank { "Standard" }, mesh, device)
    }

    private fun packTileShapeKey(tile: TileRenderInfo): Long {
        if (tile.trackStyle == "Gems") return 0L
        val styleId = styleIdMap.getOrPut(tile.trackStyle) { nextStyleId++ }
        if (styleId > 0x3FF) return Long.MIN_VALUE
        val qp = (tile.prevAngle * 1000.0).roundToInt()
        val qa = (tile.angle * 1000.0).roundToInt()
        val bias = 1_048_576
        val bp = qp + bias
        val ba = qa + bias
        if (bp !in 0..0x1FFFFF || ba !in 0..0x1FFFFF) return Long.MIN_VALUE
        val midBit = if (tile.midspin) 1L else 0L
        return (styleId.toLong() shl 43) or (midBit shl 42) or (bp.toLong() shl 21) or ba.toLong()
    }

    private fun shapeKey(tile: TileRenderInfo): String {
        if (tile.trackStyle == "Gems") return "Gems"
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

    private fun createFullscreenMesh(): GfxMesh {
        val vertices = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f,
            1f, -1f, 0f, 1f, 0f,
            1f, 1f, 0f, 1f, 1f,
            -1f, 1f, 0f, 0f, 1f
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

    private class TileMeshAsset(
        val trackStyle: String,
        mesh: MeshData,
        device: GfxDevice
    ) {
        val vertexBuffer: GfxBuffer
        val indexBuffer: GfxBuffer
        val indexCount: Int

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
    }

    private class RunInstanceBuffer {
        var buffer: GfxBuffer? = null
        var capacityInstances = 0

        fun upload(device: GfxDevice, data: FloatArray, count: Int) {
            val neededBytes = count * 27 * 4
            if (buffer == null || neededBytes > capacityInstances * 27 * 4) {
                capacityInstances = max(64, count)
                buffer = device.createBuffer(
                    GfxBufferDesc(GfxBufferKind.INSTANCE, GfxBufferUsage.DYNAMIC, capacityInstances * 27 * 4)
                )
            }
            device.updateBuffer(buffer!!, data, count * 27)
        }
    }

    private class TileInstanceScratch {
        var data = FloatArray(27 * 256)
            private set
        var count = 0
            private set

        fun clear() {
            count = 0
        }

        fun append(tile: TileRenderInfo, tmpMat: FloatArray) {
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
            data[o++] = if (tile.iconType > 0 && tile.iconOutline) (tile.iconType + 100).toFloat() else tile.iconType.toFloat()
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
    }

    private inner class TileBatch(
        val key: String,
        trackStyle: String,
        mesh: MeshData,
        device: GfxDevice
    ) {
        private val meshAsset = TileMeshAsset(trackStyle, mesh, device)
        private val instances = TileInstanceScratch()
        private val gpuBuffer = RunInstanceBuffer()
        val trackStyle: String get() = meshAsset.trackStyle
        val vertexBuffer: GfxBuffer get() = meshAsset.vertexBuffer
        val indexBuffer: GfxBuffer get() = meshAsset.indexBuffer
        val indexCount: Int get() = meshAsset.indexCount
        val instanceBuffer: GfxBuffer? get() = gpuBuffer.buffer
        val count: Int get() = instances.count

        fun clear() {
            instances.clear()
        }

        fun append(tile: TileRenderInfo) {
            instances.append(tile, tmpMat)
        }

        fun upload(device: GfxDevice) {
            gpuBuffer.upload(device, instances.data, instances.count)
        }
    }

    private data class GfxMesh(
        val vertexBuffer: GfxBuffer,
        val indexBuffer: GfxBuffer,
        val indexCount: Int
    )

    private data class EdgeDef(val strip: String, val tune: Float, val baseBorder: Boolean)
    private data class MaskMatch(val texture: GfxTexture, val tileX: Float, val tileY: Float)
    private data class VisibleMask(
        val x: Double,
        val y: Double,
        val angleDeg: Double,
        val w: Double,
        val h: Double,
        val halfDiag: Double,
        val texture: GfxTexture,
        val tileX: Float,
        val tileY: Float,
        val maskRange: Boolean,
        val maskLo: Int,
        val maskHi: Int
    )

    companion object {
        private val SYNCED_DECO_COMPARATOR = Comparator<DecorationRenderItem> { a, b ->
            val fc = b.floor.compareTo(a.floor)
            if (fc != 0) fc else b.order.compareTo(a.order)
        }

        private val TRACK_STYLE_EDGE = mapOf(
            "Standard" to EdgeDef("standard", 1.23f, false),
            "Neon" to EdgeDef("neon", 1f, true),
            "Neon2" to EdgeDef("neon2", 1f, true),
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

        val HUD_VERTEX_LAYOUT = GfxVertexLayout(
            32, listOf(
                GfxVertexAttribute(0, 2, 0),
                GfxVertexAttribute(1, 2, 8),
                GfxVertexAttribute(2, 4, 16)
            )
        )
    }
}

internal fun computeHudFontHeightPx(
    viewportWidth: Int,
    viewportHeight: Int,
    hud: HudOverlayState,
    charAspect: Float
): Float {
    if (hud.baseFontHeightPx > 1f) return hud.baseFontHeightPx
    var fontH = (viewportHeight * 0.018f).coerceIn(11f, 18f)
    val marginX = if (hud.marginLeftPx > 0f) hud.marginLeftPx else (fontH * 0.55f).coerceIn(6f, 12f)
    var maxSpanPerPx = 0f
    for (line in hud.lines) {
        for (subline in line.text.split('\n')) {
            if (subline.isEmpty()) continue
            val span = (subline.length * 0.72f + 0.25f) * line.scale * charAspect
            if (span > maxSpanPerPx) maxSpanPerPx = span
        }
    }
    if (maxSpanPerPx > 0f && marginX * 2f + maxSpanPerPx * fontH > viewportWidth.toFloat()) {
        val availW = (viewportWidth.toFloat() - marginX * 2f).coerceAtLeast(32f)
        fontH = (availW / maxSpanPerPx).coerceAtLeast(8f)
    }
    return fontH
}
