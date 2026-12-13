package com.adoktl.render.gfx

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlShaderCatalogTest {

    @Test
    fun allCorePipelinesSupportDesktopAndGles300() {
        for (key in GfxPipelineKey.entries) {
            val (vsGl, fsGl) = GlShaders.shaderSources(key, GlShaderProfile.GL_330_CORE)
            assertTrue(vsGl.startsWith("#version 330 core"), "Missing #version 330 core on $key VS")
            assertTrue(fsGl.startsWith("#version 330 core"), "Missing #version 330 core on $key FS")
            assertContains(vsGl, "void main()")
            assertContains(fsGl, "void main()")

            val (vsEs, fsEs) = GlShaders.shaderSources(key, GlShaderProfile.GLES_300)
            assertTrue(vsEs.startsWith("#version 300 es"), "Missing #version 300 es on $key VS")
            assertContains(vsEs, "precision highp float;")
            assertFalse(vsEs.contains("#version 330"), "Desktop version leaked into GLES VS for $key")

            assertTrue(fsEs.startsWith("#version 300 es"), "Missing #version 300 es on $key FS")
            assertContains(fsEs, "precision highp float;")
            assertContains(fsEs, "precision highp sampler2D;")
            assertFalse(fsEs.contains("#version 330"), "Desktop version leaked into GLES FS for $key")
        }
    }

    @Test
    fun allFilterShadersSupportDesktopAndGles300() {
        val vsEs = GlShaders.filterVertexSource(GlShaderProfile.GLES_300)
        assertTrue(vsEs.startsWith("#version 300 es"))
        assertContains(vsEs, "precision highp float;")

        for (filterKey in GlFilterShaders.ALL_FILTER_KEYS) {
            val fsGl = GlFilterShaders.fragmentSource(filterKey, GlShaderProfile.GL_330_CORE)
            val fsEs = GlFilterShaders.fragmentSource(filterKey, GlShaderProfile.GLES_300)
            assertTrue(fsGl.startsWith("#version 330 core"), "Desktop header missing for $filterKey")
            assertTrue(fsEs.startsWith("#version 300 es"), "GLES header missing for $filterKey")
            assertContains(fsEs, "precision highp float;")
            assertContains(fsEs, "precision highp sampler2D;")
            assertContains(fsEs, "fragColor =")
        }
    }
}
