package com.cleanersms

import com.cleanersms.ui.ScrollHideTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollHideTrackerTest {
    private fun tracker(threshold: Float = 12f, showSlop: Float = 1f) =
        ScrollHideTracker(thresholdPx = threshold, showSlopPx = showSlop)

    @Test
    fun smallDownwardTravelDoesNotHideYet() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(5f))
        assertFalse(tracker.onScroll(6f))
        assertFalse(tracker.hidden)
    }

    @Test
    fun accumulatedDownwardTravelPastTheThresholdHides() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(6f))
        assertTrue(tracker.onScroll(6f))
        assertTrue(tracker.hidden)
    }

    @Test
    fun aReverseBeforeTheThresholdStartsTheCountOver() {
        val tracker = tracker()
        tracker.onScroll(10f)
        tracker.onScroll(-2f)
        assertFalse(tracker.onScroll(10f))
        assertTrue(tracker.onScroll(2f))
    }

    @Test
    fun anyRealUpwardScrollShowsTheBarAtOnce() {
        val tracker = tracker()
        tracker.onScroll(20f)
        assertTrue(tracker.hidden)
        assertFalse(tracker.onScroll(-1f))
        assertFalse(tracker.hidden)
    }

    @Test
    fun tinyUpwardJitterDoesNotFlashTheBar() {
        val tracker = tracker()
        tracker.onScroll(20f)
        assertTrue(tracker.hidden)
        assertTrue(tracker.onScroll(-0.5f))
        assertFalse(tracker.onScroll(-1f))
    }

    @Test
    fun continuingToScrollDownWhileHiddenKeepsItHidden() {
        val tracker = tracker()
        tracker.onScroll(20f)
        assertTrue(tracker.onScroll(50f))
        assertTrue(tracker.onScroll(1f))
    }

    @Test
    fun aListThatCannotScrollNeverHides() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(20f, canScroll = false))
        tracker.onScroll(20f)
        assertTrue(tracker.hidden)
        assertFalse(tracker.onScroll(0f, canScroll = false))
    }

    @Test
    fun zeroDeltaLeavesTheStateAlone() {
        val tracker = tracker()
        assertFalse(tracker.onScroll(0f))
        tracker.onScroll(20f)
        assertTrue(tracker.onScroll(0f))
    }

    @Test
    fun showResetsThePartialAccumulationAndHiddenState() {
        val tracker = tracker()
        tracker.onScroll(8f)
        tracker.show()
        assertFalse(tracker.hidden)
        // The earlier 8px is gone, so another 8px is not enough.
        assertFalse(tracker.onScroll(8f))
        assertTrue(tracker.onScroll(4f))
        tracker.show()
        assertFalse(tracker.hidden)
        assertFalse(tracker.onScroll(4f))
    }
}
