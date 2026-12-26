package com.startune.music.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Pitch Black is Startune's AMOLED variant (upstream's AMOLED preset, kept
 * as a dark mode toggle here): the source scheme keeps its accents and
 * content colors on a pure black canvas. Adapted from upstream
 * AmoledThemeTest to Startune's toPitchBlack transform.
 */
class PitchBlackThemeTest {
    private val wallpaper = darkColorScheme(
        primary = Color(0xFF75CCAA),
        secondary = Color(0xFFAAEEBB),
        tertiary = Color(0xFFDDCC99),
        primaryContainer = Color(0xFF17382A),
        onPrimaryContainer = Color(0xFFCCEEDD),
    )

    private fun assertBlackCanvas(scheme: ColorScheme) {
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Black, scheme.surfaceDim)
        assertEquals(Color.Black, scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF080808), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF101010), scheme.surfaceContainer)
        assertEquals(Color(0xFF181818), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF242424), scheme.surfaceContainerHighest)
    }

    @Test
    fun `pitch black keeps accents on a black canvas`() {
        val result = wallpaper.toPitchBlack()
        assertBlackCanvas(result)
        assertEquals(wallpaper.primary, result.primary)
        assertEquals(wallpaper.secondary, result.secondary)
        assertEquals(wallpaper.tertiary, result.tertiary)
        assertEquals(wallpaper.primaryContainer, result.primaryContainer)
        assertEquals(wallpaper.onPrimaryContainer, result.onPrimaryContainer)
        assertEquals(wallpaper.onSurface, result.onSurface)
    }

    @Test
    fun `changing accents keeps the black canvas`() {
        val updated = wallpaper.copy(primary = Color(0xFF88BBFF))
        assertEquals(wallpaper.primary, wallpaper.toPitchBlack().primary)
        val after = updated.toPitchBlack()
        assertEquals(updated.primary, after.primary)
        assertBlackCanvas(after)
    }

    @Test
    fun `pitch black is idempotent`() {
        // ColorScheme has no structural equals, so compare every color through toString.
        assertEquals(
            wallpaper.toPitchBlack().toString(),
            wallpaper.toPitchBlack().toPitchBlack().toString()
        )
    }
}
