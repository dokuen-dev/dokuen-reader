package io.github.dokuendev.dokuenreader.dictionary

import android.os.Parcel
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Integration tests for TagSpan parcelable implementation.
 * Tests parcelable write/read round-trip for all fields, for a filled and an outlined tag.
 */
@RunWith(AndroidJUnit4::class)
class TagSpanParcelableTest {

    @Test
    fun tagSpan_filled_canBeParceled() {
        val original = TagSpan().apply {
            startIndex = 2
            endIndex = 6
            color = 0xFF5CB85C.toInt()
            outlined = false
        }

        val parcel = Parcel.obtain()
        try {
            original.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)

            val unparceled = TagSpan.CREATOR.createFromParcel(parcel)

            assertEquals(2, unparceled.startIndex)
            assertEquals(6, unparceled.endIndex)
            assertEquals(0xFF5CB85C.toInt(), unparceled.color)
            assertFalse(unparceled.outlined)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun tagSpan_outlined_canBeParceled() {
        val original = TagSpan().apply {
            startIndex = 6
            endIndex = 10
            color = 0xFF565656.toInt()
            outlined = true
        }

        val parcel = Parcel.obtain()
        try {
            original.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)

            val unparceled = TagSpan.CREATOR.createFromParcel(parcel)

            assertEquals(6, unparceled.startIndex)
            assertEquals(10, unparceled.endIndex)
            assertEquals(0xFF565656.toInt(), unparceled.color)
            assertTrue(unparceled.outlined)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun tagSpan_describeContents_returnsZero() {
        val span = TagSpan()
        assertEquals(0, span.describeContents())
    }
}
