package com.adoktl.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ViewportLayoutTest {

    @Test
    fun landscapeScreenAspectNormalizesPortraitAndLandscapeScreens() {
        assertEquals(16f / 9f, landscapeScreenAspect(1920, 1080), 1e-4f)
        assertEquals(16f / 9f, landscapeScreenAspect(1080, 1920), 1e-4f)
        assertEquals(20f / 9f, landscapeScreenAspect(1080, 2400), 1e-4f)
        assertEquals(16f / 9f, landscapeScreenAspect(0, 0), 1e-4f)
    }

    @Test
    fun fitStageToAspectPreservesWidescreenInPortraitAndUltrawideContainers() {
        val (wPortrait, hPortrait) = fitStageToAspect(440f, 600f, 16f / 9f)
        assertEquals(440f, wPortrait, 1e-3f)
        assertEquals(247.5f, hPortrait, 1e-2f)

        val (wWide, hWide) = fitStageToAspect(1600f, 700f, 16f / 9f)
        assertEquals(700f * (16f / 9f), wWide, 1e-2f)
        assertEquals(700f, hWide, 1e-3f)

        val (w21by9, h21by9) = fitStageToAspect(420f, 700f, 21f / 9f)
        assertEquals(420f, w21by9, 1e-3f)
        assertEquals(180f, h21by9, 1e-2f)

        val (wZero, hZero) = fitStageToAspect(0f, 600f, 16f / 9f)
        assertEquals(0f, wZero, 1e-4f)
        assertEquals(0f, hZero, 1e-4f)
    }
}
