package com.stickerworld.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackOriginTest {
    @Test
    fun `bundled and catalog packs are read-only`() {
        assertTrue(PackOrigin.BUNDLED.isReadOnly)
        assertTrue(PackOrigin.CATALOG.isReadOnly)
    }

    @Test
    fun `created and imported packs stay editable`() {
        assertFalse(PackOrigin.CREATED.isReadOnly)
        assertFalse(PackOrigin.IMPORTED.isReadOnly)
    }
}
