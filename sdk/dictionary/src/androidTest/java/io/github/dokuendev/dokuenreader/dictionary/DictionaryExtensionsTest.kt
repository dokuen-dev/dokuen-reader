package io.github.dokuendev.dokuenreader.dictionary

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented unit tests for Kotlin extension functions and factory constructors
 * in DictionaryExtensions.kt.
 */
@RunWith(AndroidJUnit4::class)
class DictionaryExtensionsTest {

    @Test
    fun inlineStyle_factoryConstructor_correctlySetsDefaultValues() {
        val style = InlineStyle()
        assertFalse(style.bold)
        assertFalse(style.italic)
        assertEquals(0.0f, style.fontSize)
        assertEquals(0, style.foregroundColor)
        assertEquals(0, style.textBackgroundColor)
        assertNull(style.hoverText)
        assertNull(style.linkUrl)
    }

    @Test
    fun inlineStyle_factoryConstructor_setsSpecifiedValues() {
        val style = InlineStyle(
            bold = true,
            italic = true,
            fontSize = 1.4f,
            foregroundColor = Color.BLUE,
            textBackgroundColor = Color.RED,
            hoverText = "Hover Text",
            linkUrl = "action:test"
        )
        assertTrue(style.bold)
        assertTrue(style.italic)
        assertEquals(1.4f, style.fontSize, 0.001f)
        assertEquals(Color.BLUE, style.foregroundColor)
        assertEquals(Color.RED, style.textBackgroundColor)
        assertEquals("Hover Text", style.hoverText)
        assertEquals("action:test", style.linkUrl)
    }

    @Test
    fun blockSpan_factoryConstructor_correctlySetsDefaultValues() {
        val block = BlockSpan(0, 10)
        assertEquals(0, block.startIndex)
        assertEquals(10, block.endIndex)
        assertEquals(BLOCK_TYPE_NORMAL, block.blockType)
        assertEquals(0, block.indentLevel)
        assertNull(block.listMarker)
        assertEquals(0, block.backgroundColor)
    }

    @Test
    fun blockSpan_factoryConstructor_setsSpecifiedValues() {
        val block = BlockSpan(
            startIndex = 5,
            endIndex = 15,
            blockType = BLOCK_TYPE_LIST_ITEM,
            indentLevel = 2,
            listMarker = "•",
            backgroundColor = Color.GREEN
        )
        assertEquals(5, block.startIndex)
        assertEquals(15, block.endIndex)
        assertEquals(BLOCK_TYPE_LIST_ITEM, block.blockType)
        assertEquals(2, block.indentLevel)
        assertEquals("•", block.listMarker)
        assertEquals(Color.GREEN, block.backgroundColor)
    }

    @Test
    fun dictionaryEntry_factoryConstructor_setsSpecifiedValues() {
        val bodyText = StyledText(text = "Word definition")
        val rubySpans = arrayOf(RubySpan(0, 2, "furigana"))
        val hwSpans = arrayOf(HeadwordSpan(0, 2, "lookup:test"))
        val entry = DictionaryEntry(
            headword = "test",
            pronunciation = rubySpans,
            headwordSpans = hwSpans,
            body = bodyText
        )

        assertEquals("test", entry.headword)
        assertNotNull(entry.pronunciation)
        assertEquals(1, entry.pronunciation!!.size)
        assertEquals("furigana", entry.pronunciation!![0].rubyText)
        assertNotNull(entry.headwordSpans)
        assertEquals(1, entry.headwordSpans!!.size)
        assertEquals("lookup:test", entry.headwordSpans!![0].linkUrl)
        assertEquals(bodyText, entry.body)
    }

    @Test
    fun pitchAccentSpan_factoryConstructor_setsSpecifiedValues() {
        val span = PitchAccentSpan(
            startIndex = 1,
            endIndex = 6,
            moraLengths = intArrayOf(1, 1, 2, 1),
            pitchPattern = "LHHLL",
            nasalMorae = intArrayOf(2),
            devoicedMorae = intArrayOf(0)
        )

        assertEquals(1, span.startIndex)
        assertEquals(6, span.endIndex)
        assertArrayEquals(intArrayOf(1, 1, 2, 1), span.moraLengths)
        assertEquals("LHHLL", span.pitchPattern)
        assertArrayEquals(intArrayOf(2), span.nasalMorae)
        assertArrayEquals(intArrayOf(0), span.devoicedMorae)
    }

    @Test
    fun pitchAccentSpan_factoryConstructor_defaultsOptionalArraysToNull() {
        val span = PitchAccentSpan(0, 3, intArrayOf(1, 1, 1), "LHLL")

        assertEquals(0, span.startIndex)
        assertEquals(3, span.endIndex)
        assertArrayEquals(intArrayOf(1, 1, 1), span.moraLengths)
        assertEquals("LHLL", span.pitchPattern)
        assertNull(span.nasalMorae)
        assertNull(span.devoicedMorae)
    }

    @Test
    fun tagSpan_factoryConstructor_defaultsToFilledInTheDefaultColor() {
        val span = TagSpan(1, 4)

        assertEquals(1, span.startIndex)
        assertEquals(4, span.endIndex)
        assertEquals(0, span.color)
        assertFalse(span.outlined)
    }

    @Test
    fun tagSpan_factoryConstructor_setsSpecifiedValues() {
        val span = TagSpan(startIndex = 2, endIndex = 5, color = 0xFF5CB85C.toInt(), outlined = true)

        assertEquals(2, span.startIndex)
        assertEquals(5, span.endIndex)
        assertEquals(0xFF5CB85C.toInt(), span.color)
        assertTrue(span.outlined)
    }

    @Test
    fun styledText_factoryConstructor_leavesTagSpansNullByDefault() {
        val styledText = StyledText("Hello")

        assertNull(styledText.tagSpans)
    }

    @Test
    fun styledText_factoryConstructor_setsTagSpans() {
        val styledText = StyledText("x", tagSpans = arrayOf(TagSpan(0, 1, color = 0xFF565656.toInt())))

        assertNotNull(styledText.tagSpans)
        assertEquals(1, styledText.tagSpans.size)
        assertEquals(0xFF565656.toInt(), styledText.tagSpans[0].color)
    }

    @Test
    fun styledText_factoryConstructor_leavesPitchAccentSpansNullByDefault() {
        val styledText = StyledText("Hello")

        assertNull(styledText.pitchAccentSpans)
    }

    @Test
    fun styledText_factoryConstructor_setsPitchAccentSpans() {
        val spans = arrayOf(PitchAccentSpan(0, 2, intArrayOf(1, 1), "LHH"))
        val styledText = StyledText(text = "はし", pitchAccentSpans = spans)

        assertNotNull(styledText.pitchAccentSpans)
        assertEquals(1, styledText.pitchAccentSpans.size)
        assertEquals("LHH", styledText.pitchAccentSpans[0].pitchPattern)
    }

    @Test
    fun styledText_factoryConstructor_setsSpecifiedValues() {
        val style = InlineStyle(bold = true)
        val blockSpans = arrayOf(BlockSpan(0, 5, BLOCK_TYPE_NORMAL))
        val styledSpans = arrayOf(StyledSpan(0, 5, style))
        val rubySpans = arrayOf(RubySpan(0, 5, "ruby"))
        val styledText = StyledText(
            text = "Hello",
            blockSpans = blockSpans,
            styledSpans = styledSpans,
            rubySpans = rubySpans
        )

        assertEquals("Hello", styledText.text)
        assertNotNull(styledText.blockSpans)
        assertEquals(1, styledText.blockSpans.size)
        assertEquals(BLOCK_TYPE_NORMAL, styledText.blockSpans[0].blockType)
        assertNotNull(styledText.styledSpans)
        assertEquals(1, styledText.styledSpans.size)
        assertEquals(style.bold, styledText.styledSpans[0].style.bold)
        assertNotNull(styledText.rubySpans)
        assertEquals(1, styledText.rubySpans.size)
        assertEquals("ruby", styledText.rubySpans[0].rubyText)
    }

    @Test
    fun dictionaryResult_arrayConstructor_setsSpecifiedValues() {
        val entry = DictionaryEntry("test", null, null, StyledText("def"))
        val result = DictionaryResult(arrayOf(entry))

        assertNotNull(result.entries)
        assertEquals(1, result.entries.size)
        assertEquals("test", result.entries[0].headword)
    }

    @Test
    fun dictionaryResult_listConstructor_setsSpecifiedValues() {
        val entry = DictionaryEntry("test", null, null, StyledText("def"))
        val result = DictionaryResult(listOf(entry).toTypedArray())

        assertNotNull(result.entries)
        assertEquals(1, result.entries.size)
        assertEquals("test", result.entries[0].headword)
    }

    @Test
    fun headwordSpan_factoryConstructor_setsSpecifiedValues() {
        val span = HeadwordSpan(0, 3, "lookup:test_word")
        assertEquals(0, span.startIndex)
        assertEquals(3, span.endIndex)
        assertEquals("lookup:test_word", span.linkUrl)
    }

    @Test
    fun rubySpan_factoryConstructor_setsSpecifiedValues() {
        val span = RubySpan(0, 3, "test_ruby")
        assertEquals(0, span.startIndex)
        assertEquals(3, span.endIndex)
        assertEquals("test_ruby", span.rubyText)
    }

    @Test
    fun styledSpan_factoryConstructor_setsSpecifiedValues() {
        val style = InlineStyle(italic = true)
        val span = StyledSpan(0, 4, style)
        assertEquals(0, span.startIndex)
        assertEquals(4, span.endIndex)
        assertEquals(style, span.style)
    }
}
