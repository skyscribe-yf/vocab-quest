package com.vocablearn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MainActivityOpenDestinationTest {
    @Test
    fun `accepts review destination only`() {
        assertEquals(
            MainActivity.DEST_REVIEW,
            MainActivity.openDestinationFromExtra(MainActivity.DEST_REVIEW),
        )
        assertNull(MainActivity.openDestinationFromExtra(null))
        assertNull(MainActivity.openDestinationFromExtra(""))
        assertNull(MainActivity.openDestinationFromExtra("home"))
    }
}
