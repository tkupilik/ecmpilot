package cz.ecmpilot.dashboard

import org.junit.Assert.*
import org.junit.Test

class ConsumptionPagerTest {
    @Test fun dragTracksFingerThenSettlesAndCommitsOnlyOnce() {
        val p=ConsumptionPager()
        p.drag(-120f,0f,600f,8f)
        assertEquals(-120f,p.offset,0f)
        assertEquals(0,p.view)
        p.release(100,600f,64f)
        assertNull(p.advance(210))
        assertTrue(p.offset < -120f && p.offset > -600f)
        assertEquals(1,p.advance(320))
        assertEquals(0f,p.offset,0f)
        assertFalse(p.animating)
        assertNull(p.advance(500))
    }
    @Test fun shortDragReturnsAndVerticalScrollDoesNotMoveContent() {
        val p=ConsumptionPager()
        p.drag(-20f,100f,600f,8f)
        assertFalse(p.dragging);assertEquals(0f,p.offset,0f)
        p.reset();p.drag(-30f,0f,600f,8f)
        p.release(0,600f,64f)
        assertNull(p.advance(220));assertEquals(0,p.view)
        assertEquals(0f,p.offset,0f)
    }
    @Test fun edgesResistAndNeverWrap() {
        val p=ConsumptionPager()
        p.drag(200f,0f,600f,8f)
        assertEquals(44f,p.offset,.001f)
        p.release(0,600f,64f,1000f)
        assertNull(p.advance(220));assertEquals(0,p.view)
        p.sync(2);p.drag(-200f,0f,600f,8f)
        p.release(300,600f,64f,-1000f)
        assertNull(p.advance(520));assertEquals(2,p.view)
    }
    @Test fun flingAndFullWidthDragCommitAndRepeatedReleaseCannotSkipViews() {
        val p=ConsumptionPager()
        p.release(0,600f,64f,-800f)
        p.release(50,600f,64f,-800f)
        assertEquals(1,p.advance(220))
        p.drag(-900f,0f,600f,8f)
        assertEquals(-600f,p.offset,0f)
        p.release(300,600f,64f)
        assertEquals(2,p.advance(520))
    }
    @Test fun externalTabSelectionCancelsAnInFlightAnimation() {
        val p=ConsumptionPager()
        p.drag(-100f,0f,600f,8f);p.release(0,600f,64f)
        p.sync(2)
        assertFalse(p.animating);assertFalse(p.dragging)
        assertNull(p.advance(500));assertEquals(2,p.view)
        assertEquals(0f,p.offset,0f)
    }
}
