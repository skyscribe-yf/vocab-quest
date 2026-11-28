package com.vocablearn.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalAvatarTest {

    @Test
    fun `key and fileNameOf round-trip`() {
        val key = LocalAvatar.key("abc-123.img")
        assertEquals("local:abc-123.img", key)
        assertEquals("abc-123.img", LocalAvatar.fileNameOf(key))
    }

    @Test
    fun `non local seeds have no file name`() {
        assertNull(LocalAvatar.fileNameOf("fox"))
        assertNull(LocalAvatar.fileNameOf("panda"))
        assertNull(LocalAvatar.fileNameOf(""))
    }

    @Test
    fun `empty file name is rejected`() {
        assertNull(LocalAvatar.fileNameOf("local:"))
    }
}
