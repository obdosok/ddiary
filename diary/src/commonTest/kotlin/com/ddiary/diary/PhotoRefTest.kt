package com.ddiary.diary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoRefTest {
    private val uuid = "123e4567-e89b-42d3-a456-426614174000"

    @Test
    fun acceptsALowerCaseUuidJpegName() {
        assertEquals("$uuid.jpg", PhotoRef.parse("$uuid.jpg")?.value)
        assertEquals(PhotoRef.parse("$uuid.jpg"), PhotoRef.fromUuid(uuid))
    }

    @Test
    fun rejectsAnythingThatCouldBeAPath() {
        val bad = listOf(
            "", "photo.jpg", "$uuid.png", "$uuid.jpg ", "a/$uuid.jpg", "$uuid/.jpg", "..\\$uuid.jpg",
            "../$uuid.jpg", "..", "$uuid.jpg/..", "/$uuid.jpg", uuid.uppercase() + ".jpg", "$uuid.jpg\n",
        )
        for (raw in bad) {
            assertNull(PhotoRef.parse(raw), "should reject '$raw'")
        }
        assertNull(PhotoRef.fromUuid("../../etc"))
    }

    @Test
    fun jpegCheckNeedsTheMarkerAndTheSizeLimit() {
        val marker = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        assertTrue(MealPhotoStore.isAcceptableJpeg(marker))
        assertTrue(MealPhotoStore.isAcceptableJpeg(marker + ByteArray(MealPhotoStore.MAX_BYTES - 3)))
        assertFalse(MealPhotoStore.isAcceptableJpeg(marker + ByteArray(MealPhotoStore.MAX_BYTES - 2)))
        assertFalse(MealPhotoStore.isAcceptableJpeg(ByteArray(0)))
        assertFalse(MealPhotoStore.isAcceptableJpeg(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertFalse(MealPhotoStore.isAcceptableJpeg(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertNotNull(PhotoRef.parse("$uuid.jpg"))
    }
}
