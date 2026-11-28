package com.vocablearn.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {
    @Test
    fun lamportNextAdvancesPastBoth() {
        assertEquals(6L, LamportClock.next(3, 5))
        assertEquals(4L, LamportClock.next(3, 2))
    }

    @Test
    fun higherCounterWins() {
        assertTrue(LamportClock.wins(1, "a", 2, "b"))
        assertFalse(LamportClock.wins(2, "a", 1, "b"))
    }

    @Test
    fun deviceIdBreaksTies() {
        assertTrue(LamportClock.wins(5, "z", 5, "a"))
        assertFalse(LamportClock.wins(5, "a", 5, "z"))
    }

    @Test
    fun unionKeepsDistinctAndDropsDuplicateIds() {
        data class Ev(val id: String, val v: Int)
        val merged = SyncMerge.unionById(
            listOf(Ev("1", 1), Ev("2", 2)),
            listOf(Ev("2", 99), Ev("3", 3)),
        ) { it.id }
        assertEquals(listOf("1", "2", "3"), merged.map { it.id })
        assertEquals(2, merged.first { it.id == "2" }.v)
    }

    @Test
    fun remoteAppliesWhenAbsentLocally() {
        assertTrue(
            SyncMerge.shouldApplyRemote(
                localLamport = null,
                localDeviceId = null,
                localDeleted = false,
                remoteLamport = 1,
                remoteDeviceId = "d",
                remoteDeleted = false,
            ),
        )
    }

    @Test
    fun remoteTombstoneWinsOverOlderLive() {
        assertTrue(
            SyncMerge.shouldApplyRemote(
                localLamport = 1,
                localDeviceId = "a",
                localDeleted = false,
                remoteLamport = 2,
                remoteDeviceId = "b",
                remoteDeleted = true,
            ),
        )
    }

    @Test
    fun olderRemoteIsRejected() {
        assertFalse(
            SyncMerge.shouldApplyRemote(
                localLamport = 5,
                localDeviceId = "a",
                localDeleted = false,
                remoteLamport = 4,
                remoteDeviceId = "b",
                remoteDeleted = false,
            ),
        )
    }
}
