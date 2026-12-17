package com.sebxcode.vibely

import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.sebxcode.vibely.live.postTime
import com.sebxcode.vibely.live.formatMessageTime
import com.sebxcode.vibely.live.sharedPostId
import com.sebxcode.vibely.live.sharedPostReference
import com.sebxcode.vibely.ui.*
import kotlin.test.*

class VibelyDesignTest {
    private fun contrast(a: Color, b: Color, minimum: Double = 4.5) {
        val x = a.luminance()
        val y = b.luminance()
        val ratio = (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        assertTrue(ratio >= minimum, "Contrast $ratio < $minimum for $a on $b")
    }

    @Test fun semanticPairsRemainLegible() {
        for (v in listOf(LightRoles, DarkRoles)) {
            contrast(v.onSuccess, v.successContainer)
            contrast(v.onWarning, v.warningContainer)
            contrast(v.onInfo, v.infoContainer)
            contrast(v.onSent, v.sent)
            contrast(v.onSelection, v.selection)
        }
    }

    @Test fun linksAndFieldsOnLightAndDarkSurfaces() {
        for (surface in listOf(Color.White, Color(0xFFF7F7FA), Color(0xFFEFEDF7), Color(0xFFEAE5FF))) {
            contrast(LightRoles.raisedField, surface, 3.0)
            contrast(LightRoles.link, surface)
        }
        for (surface in listOf(Color(0xFF14141C), Color(0xFF1D1D28), Color(0xFF292938), Color(0xFF343446))) {
            contrast(DarkRoles.raisedField, surface, 3.0)
            contrast(DarkRoles.link, surface)
        }
    }

    @Test fun postTimesUse24HoursInDouala() {
        assertEquals("01:00", postTime(0))
        assertEquals("23:02", formatMessageTime("2026-12-13T22:02:24Z"))
        assertEquals("00:05", formatMessageTime("2026-12-13T23:05:04.010Z"))
        assertEquals("00:05", formatMessageTime("2026-12-14T00:05:04+01:00"))
        assertEquals("00:05", postTime((23L * 60 + 5) * 60_000))
    }

    @Test fun reactionReturnsToRestAfterOneShortBounce() {
        val animation = TargetBasedAnimation(reactionBounce, Float.VectorConverter, 1f, 1f)
        fun at(ms: Long) = animation.getValueFromNanos(ms * 1_000_000L)
        assertEquals(250_000_000L, animation.durationNanos)
        assertEquals(1f, at(0))
        assertEquals(1.25f, at(85))
        assertTrue(at(165) < 1f)
        assertEquals(1f, at(250))
        assertTrue((0L..250L).all { at(it) in .969f..1.251f })
    }

    @Test fun chatRecognizesOnlyExactInternalPostReferences() {
        val id = "b80ea85b-042a-4be9-8bfd-c7f494ed61e6"
        val ref = sharedPostReference(id)
        assertEquals(id, sharedPostId(ref))
        for (invalid in listOf(null, id, "texte $ref", "$ref/image", "$ref?token=1", "vibely:post:https://example.org")) {
            assertNull(sharedPostId(invalid))
        }
        assertFailsWith<IllegalArgumentException> { sharedPostReference("../feed") }
    }

    @Test fun avatarsUseFirstAndLastNames() {
        assertEquals("ÉM", initials("  Éric Jean  Mboa "))
        assertEquals("A", initials("Aline"))
        assertEquals("?", initials(" "))
    }
}
