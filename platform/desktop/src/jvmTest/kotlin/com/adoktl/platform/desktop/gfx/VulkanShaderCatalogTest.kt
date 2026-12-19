package com.adoktl.platform.desktop.gfx

import com.adoktl.render.gfx.GfxPipelineKey
import com.adoktl.render.gfx.GlFilterShaders
import com.adoktl.render.gfx.VulkanFilterShaders
import com.adoktl.render.gfx.VulkanShaders
import org.lwjgl.util.shaderc.Shaderc
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VulkanShaderCatalogTest {

    @Test
    fun allCorePipelinesAndAllFilterShadersCompileToValidSpirv() {
        val compiler = Shaderc.shaderc_compiler_initialize()
        assertTrue(compiler != 0L, "Expected Shaderc compiler to initialize")
        try {
            for (key in GfxPipelineKey.entries) {
                val (vs, fs) = VulkanShaders.shaderSources(key)
                assertValidSpirv(compiler, vs, Shaderc.shaderc_vertex_shader, "${key.name}.vert")
                assertValidSpirv(compiler, fs, Shaderc.shaderc_fragment_shader, "${key.name}.frag")
            }

            assertValidSpirv(
                compiler,
                VulkanShaders.filterVertexSource(),
                Shaderc.shaderc_vertex_shader,
                "FILTER_SHARED.vert"
            )
            for (filterKey in GlFilterShaders.ALL_FILTER_KEYS) {
                val fs = VulkanFilterShaders.fragmentSource(filterKey)
                assertValidSpirv(
                    compiler,
                    fs,
                    Shaderc.shaderc_fragment_shader,
                    "FILTER_$filterKey.frag"
                )
            }
        } finally {
            Shaderc.shaderc_compiler_release(compiler)
        }
    }

    private fun assertValidSpirv(compiler: Long, src: String, stage: Int, name: String) {
        val res = Shaderc.shaderc_compile_into_spv(compiler, src, stage, name, "main", 0L)
        assertTrue(res != 0L, "Shaderc returned null for $name")
        try {
            val status = Shaderc.shaderc_result_get_compilation_status(res)
            val err = Shaderc.shaderc_result_get_error_message(res)
            assertEquals(
                Shaderc.shaderc_compilation_status_success,
                status,
                "SPIR-V compile failed for $name:\n$err"
            )
            val bytes = Shaderc.shaderc_result_get_bytes(res)!!
            assertTrue(bytes.remaining() >= 20, "SPIR-V too small for $name: ${bytes.remaining()} bytes")
            val magic = bytes.duplicate().order(ByteOrder.LITTLE_ENDIAN).getInt(0)
            assertEquals(0x07230203, magic, "Invalid SPIR-V magic for $name")
        } finally {
            Shaderc.shaderc_result_release(res)
        }
    }
}
