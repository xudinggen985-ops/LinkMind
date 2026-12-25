package com.linkmind.app

import org.junit.Assert.*
import org.junit.Test

class StartupWallpaperTest {
    @Test fun normalImageIsNotDownsampled() {
        assertEquals(1, startupWallpaperSample(1080, 2400, 2400))
    }
    @Test fun hugeImagesUseBoundedPowerOfTwoSampling() {
        for (size in listOf(4096,8192,16000,Int.MAX_VALUE)) {
            val sample=startupWallpaperSample(size,size,2400)
            assertTrue(sample > 0 && sample and (sample - 1) == 0)
            assertTrue(size / sample <= 3000)
        }
    }
    @Test fun defaultFallbackDoesNotContainLateWallpaper() {
        val absent=StartupWallpaper()
        val invalid=StartupWallpaper(failed=true)
        assertNull(absent.bitmap)
        assertNull(invalid.bitmap)
        assertFalse(absent.failed)
        assertTrue(invalid.failed)
    }
}
