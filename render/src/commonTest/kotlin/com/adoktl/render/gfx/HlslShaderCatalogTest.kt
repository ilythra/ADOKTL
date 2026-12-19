package com.adoktl.render.gfx

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

class HlslShaderCatalogTest {

    @Test
    fun allCorePipelinesHaveValidHlslSourcesAndLayouts() {
        for (key in GfxPipelineKey.entries) {
            val (vs, ps) = HlslShaders.shaderSources(key)
            assertContains(vs, "VSMain", message = "Missing VSMain for $key")
            assertContains(ps, "PSMain", message = "Missing PSMain for $key")
            val layout = HlslUniformLayouts.layoutFor(key)
            assertTrue(layout.sizeBytes >= 16, "Invalid cbuffer size for $key")
            assertTrue(layout.sizeBytes % 16 == 0, "cbuffer size must be 16-byte aligned for $key")
        }
    }

    @Test
    fun allFilterShadersHaveValidHlslSources() {
        assertContains(HlslShaders.filterVertexSource(), "VSMain")
        for (filterKey in GlFilterShaders.ALL_FILTER_KEYS) {
            val ps = HlslFilterShaders.fragmentSource(filterKey)
            assertContains(ps, "PSMain", message = "Missing PSMain for filter $filterKey")
            assertContains(ps, "SV_Target", message = "Missing SV_Target for filter $filterKey")
            assertContains(ps, "sampleRT", message = "Missing sampleRT helper for filter $filterKey")
        }
    }
}
