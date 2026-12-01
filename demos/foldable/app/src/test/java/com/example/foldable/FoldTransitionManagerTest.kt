package com.example.foldable

import com.example.foldable.fold.PlayerLayoutMode.BOOK
import com.example.foldable.fold.PlayerLayoutMode.COMPACT
import com.example.foldable.fold.PlayerLayoutMode.EXPANDED
import com.example.foldable.fold.PlayerLayoutMode.MEDIUM
import com.example.foldable.fold.PlayerLayoutMode.TABLETOP
import com.example.foldable.transition.FoldTransitionManager
import com.example.foldable.transition.TransitionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldTransitionManagerTest {

    @Test
    fun sameTargetIsIgnored() {
        val m = FoldTransitionManager(COMPACT)
        assertFalse(m.onTarget(COMPACT))
        assertTrue(m.onTarget(MEDIUM))
        assertFalse(m.onTarget(MEDIUM))
        assertEquals(1, m.state.value.generation)
    }

    @Test
    fun keepsPreviousAndCurrent() {
        val m = FoldTransitionManager(COMPACT)
        m.onTarget(EXPANDED)
        val s = m.state.value
        assertEquals(COMPACT, s.previous)
        assertEquals(EXPANDED, s.current)
        assertTrue(s.isAnimating)
        assertEquals(TransitionDirection.EXPAND, s.direction)
    }

    @Test
    fun rapidChangesEndOnTheLastTarget() {
        val m = FoldTransitionManager(COMPACT)
        m.onTarget(MEDIUM)
        val first = m.state.value.generation
        m.onTarget(BOOK)
        m.onTarget(COMPACT)
        // The first animation was cancelled; its late finish report must not end the newest one.
        m.onAnimationFinished(first)
        assertTrue(m.state.value.isAnimating)
        assertEquals(COMPACT, m.state.value.current)
        assertEquals(BOOK, m.state.value.previous)
        assertEquals(TransitionDirection.COLLAPSE, m.state.value.direction)
        m.onAnimationFinished(m.state.value.generation)
        assertFalse(m.state.value.isAnimating)
    }

    @Test
    fun directions() {
        assertEquals(TransitionDirection.EXPAND, FoldTransitionManager.directionOf(COMPACT, MEDIUM))
        assertEquals(TransitionDirection.COLLAPSE, FoldTransitionManager.directionOf(EXPANDED, COMPACT))
        assertEquals(TransitionDirection.BOOK, FoldTransitionManager.directionOf(MEDIUM, BOOK))
        assertEquals(TransitionDirection.TABLETOP, FoldTransitionManager.directionOf(EXPANDED, TABLETOP))
        assertEquals(TransitionDirection.COLLAPSE, FoldTransitionManager.directionOf(BOOK, MEDIUM))
    }
}
