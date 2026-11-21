package cz.ecmpilot.dashboard

import kotlin.math.abs

/** Gesture/settling state shared by the phone preview and the AA Surface. */
class ConsumptionPager {
    var view=0; private set
    var offset=0f; private set
    var dragging=false; private set
    var animating=false; private set
    private var x=0f
    private var y=0f
    private var from=0f
    private var to=0f
    private var target=0
    private var started=0L
    fun sync(selected: Int) { if(selected!=view) { reset();view=selected } }
    fun reset() { x=0f;y=0f;offset=0f;dragging=false;animating=false }
    fun drag(dx: Float,dy: Float,width: Float,slop: Float) {
        if(animating || width<=0)return
        x+=dx;y+=dy
        if(!dragging && (abs(x)<slop || abs(x)<abs(y)*1.5f))return
        dragging=true
        val edge=(view==0 && x>0)||(view==2 && x<0)
        offset=(if(edge)x*.22f else x).coerceIn(-width,width)
    }
    fun release(now: Long,width: Float,threshold: Float,velocity: Float=0f) {
        if(animating || width<=0)return
        val step=when {
            abs(velocity)>=400 -> if(velocity<0)1 else -1
            abs(offset)>=threshold -> if(offset<0)1 else -1
            else -> 0
        }
        target=(view+step).coerceIn(0,2)
        from=offset
        to=when {target>view -> -width;target<view -> width;else -> 0f}
        started=now;dragging=false;x=0f;y=0f
        animating=from!=to || target!=view
    }
    /** Returns a new persisted view only after its settling animation completes. */
    fun advance(now: Long): Int? {
        if(!animating)return null
        val t=((now-started)/220f).coerceIn(0f,1f)
        val eased=1f-(1f-t)*(1f-t)*(1f-t)
        offset=from+(to-from)*eased
        if(t<1f)return null
        val changed=target!=view
        view=target;offset=0f;animating=false
        return view.takeIf { changed }
    }
}
