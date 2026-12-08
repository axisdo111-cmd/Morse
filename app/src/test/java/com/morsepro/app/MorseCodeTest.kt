package com.morsepro.app

import com.morsepro.app.morse.MorseCode
import com.morsepro.app.morse.MorseTiming
import com.morsepro.app.morse.NodeShape
import com.morsepro.app.morse.PcbLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MorseCodeTest {

    @Test fun encodeDecodeRoundTrip() {
        for ((c, code) in MorseCode.table) {
            assertEquals(code, MorseCode.encode(c))
            assertEquals(c, MorseCode.decode(code))
        }
        assertNull(MorseCode.decode("........"))
    }

    @Test fun codesAreUnique() {
        assertEquals(MorseCode.table.size, MorseCode.table.values.toSet().size)
    }

    @Test fun normalizeRemovesAccentsAndUnknownChars() {
        assertEquals("ELEVE A L'ECOLE", MorseCode.normalize("  élève à\nl’école  "))
        assertEquals("COEUR", MorseCode.normalize("cœur"))
        assertEquals("SOS", MorseCode.normalize("s#o%s"))
    }

    @Test fun toMorseSeparatesLettersAndWords() {
        assertEquals("... --- ... / -.-", MorseCode.toMorse("sos k"))
    }

    @Test fun timingFollowsParisStandard() {
        val t = MorseTiming(12)
        assertEquals(100L, t.dotMs)
        assertEquals(300L, t.dashMs)
        assertEquals(700L, t.wordGapMs)
    }

    @Test fun pcbHasEveryLetterOnce() {
        assertEquals(('A'..'Z').toList(), PcbLayout.nodes.map { it.letter }.sorted())
    }

    @Test fun pcbShapeMatchesLastSymbol() {
        // Rectangle = la lettre finit par un trait (LED rouge), rond = par un point (LED verte).
        for (n in PcbLayout.nodes) {
            val endsWithDash = n.code.last() == '-'
            assertEquals("Lettre ${n.letter}", endsWithDash, n.shape != NodeShape.CIRCLE)
        }
    }

    @Test fun pcbParentsAreConnectedByATrace() {
        for (n in PcbLayout.nodes) {
            val parent = PcbLayout.byCode[n.code.dropLast(1)] ?: continue
            val linked = PcbLayout.traces.any { t ->
                val xs = minOf(t.x1, t.x2)..maxOf(t.x1, t.x2)
                val ys = minOf(t.y1, t.y2)..maxOf(t.y1, t.y2)
                n.x in xs && n.y in ys && parent.x in xs && parent.y in ys
            }
            assertTrue("${parent.letter} -> ${n.letter} non relié", linked)
        }
    }

    @Test fun pathOfKLightsTNK() {
        assertEquals(listOf('T', 'N', 'K'), PcbLayout.pathNodes("-.-").map { it.letter })
    }

    @Test fun hitTestFindsNearestLetter() {
        assertEquals('E', PcbLayout.hitTest(348f, 158f)?.letter)
        assertNull(PcbLayout.hitTest(5f, 5f))
    }
}
