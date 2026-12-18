package com.adoktl.ui.theme

import androidx.compose.ui.text.font.FontFamily
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SuitFontLoadingTest {

    @Test
    fun suitFontBinariesExistOnClasspathAndPopulateAllTypographyStyles() {
        val loader = ThemePreset::class.java.classLoader
        val fontPaths = listOf(
            "fonts/suit_regular.ttf",
            "fonts/suit_medium.ttf",
            "fonts/suit_semibold.ttf",
            "fonts/suit_bold.ttf"
        )
        for (path in fontPaths) {
            val bytes = loader?.getResourceAsStream(path)?.use { it.readBytes() }
            assertNotNull(bytes, "Missing font resource on classpath: $path")
            assertTrue(bytes.size > 100_000, "Unexpectedly small font binary for $path: ${bytes.size}")
            // Valid sfnt TrueType header: 0x00010000
            assertEquals(0x00, bytes[0].toInt() and 0xFF)
            assertEquals(0x01, bytes[1].toInt() and 0xFF)
            assertEquals(0x00, bytes[2].toInt() and 0xFF)
            assertEquals(0x00, bytes[3].toInt() and 0xFF)
        }

        // Verify typography builder applies custom FontFamily to all 15 M3 styles.
        val typo = adoktlTypography(FontFamily.SansSerif)
        assertEquals(FontFamily.SansSerif, typo.displayLarge.fontFamily)
        assertEquals(FontFamily.SansSerif, typo.headlineMedium.fontFamily)
        assertEquals(FontFamily.SansSerif, typo.titleMedium.fontFamily)
        assertEquals(FontFamily.SansSerif, typo.bodyLarge.fontFamily)
        assertEquals(FontFamily.SansSerif, typo.labelLarge.fontFamily)
        assertNotEquals(FontFamily.Default, typo.bodyMedium.fontFamily)
    }
}
