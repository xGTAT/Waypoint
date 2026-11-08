package com.waypoint.app

import com.waypoint.app.data.model.CategoryDto
import com.waypoint.app.ui.screens.settings.rollbackBuffer
import com.waypoint.app.ui.screens.settings.withBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class OptimisticBufferTest {
    private val before = listOf(
        CategoryDto(1, "Class", 10, true),
        CategoryDto(2, "Gym", 15, false),
    )

    @Test fun changesOnlyTheChosenCategory() {
        val after = withBuffer(before, 2, 25)
        assertEquals(10, after[0].bufferMinutes)
        assertEquals(25, after[1].bufferMinutes)
        assertEquals("Gym", after[1].name)
    }

    @Test fun originalListIsUntouchedSoFailureCanRestoreIt() {
        val snapshot = before
        withBuffer(before, 1, 40)
        assertSame(snapshot, before)
        assertEquals(10, before[0].bufferMinutes)
    }

    @Test fun unknownIdChangesNothing() {
        assertEquals(before, withBuffer(before, 99, 5))
    }

    @Test fun failedSaveDoesNotUndoAnotherCategorysSuccessfulChange() {
        // A (id 1) save is in flight; B (id 2) is changed to 30 and saves fine; then A's save fails.
        val current = withBuffer(withBuffer(before, 1, 40), 2, 30)
        val after = rollbackBuffer(current, 1, 10, version = 1, latest = 1)
        assertEquals(10, after[0].bufferMinutes)
        assertEquals(30, after[1].bufferMinutes)
    }

    @Test fun olderFailureDoesNotOverwriteNewerEditOfSameCategory() {
        val current = withBuffer(before, 1, 50)
        val after = rollbackBuffer(current, 1, 10, version = 1, latest = 2)
        assertEquals(50, after[0].bufferMinutes)
    }

    @Test fun missingPreviousValueLeavesListAlone() {
        assertEquals(before, rollbackBuffer(before, 99, null, 1, 1))
    }
}