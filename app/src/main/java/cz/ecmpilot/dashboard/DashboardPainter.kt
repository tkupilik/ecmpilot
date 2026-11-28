// Adapted from Android Dash contributors (2026), BSD-3-Clause. See third_party/android-dash-LICENSE.
package cz.ecmpilot.dashboard

import android.graphics.*
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

sealed interface DashboardAction {
    data class Tab(val index: Int) : DashboardAction
    data class Distance(val km: Int) : DashboardAction
    data class ConsumptionView(val index: Int) : DashboardAction
}

/** One renderer and hit map for the phone preview and Android Auto Surface. */
class DashboardPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val background = Color.rgb(16,23,34)
    private val panel = Color.rgb(28,41,57)
    private val selected = Color.rgb(41,63,86)
    private val foreground = Color.rgb(238,244,251)
    private val muted = Color.rgb(163,180,201)
    private val accent = Color.rgb(128,199,255)
    private val grid = Color.rgb(52,70,90)
    private val amber = Color.rgb(237,180,124)
    var consumptionWidth=0f; private set
    private var hits = emptyList<Pair<RectF,DashboardAction>>()
    fun hit(x: Float, y: Float): DashboardAction? = hits.firstOrNull { it.first.contains(x,y) }?.second

    fun render(canvas: Canvas, area: Rect, snapshot: TelemetrySnapshot, textScale: Float,
        header: Boolean = true, page: Int = 0, smallTextScale: Float = 1f,
        distanceKm: Int = HistoryDistances.defaultKm, headerTabs: Boolean = true, minimumHeaderHeightPx: Float = 0f,consumptionView: Int=0,consumptionOffset: Float=0f) {
        canvas.drawColor(background)
        hits = emptyList()
        if (area.width() < 80 || area.height() < 100) return
        val saved = canvas.save()
        try {
            canvas.clipRect(area)
            val scale = minOf(area.width()/800f, area.height()/440f).coerceIn(.5f,4f)
            val padding = 12*scale
            val left = area.left+padding
            val right = area.right-padding
            var top = area.top+padding
            val controls = mutableListOf<Pair<RectF,DashboardAction>>()
            if (header) {
                val brandWidth = (right-left)*.23f
                text(canvas,"eCMPilot",left,top+20*scale,20*scale,accent,true,brandWidth-8*scale)
                val status=if(snapshot.demo) "DEMO" else when(snapshot.status) {
                    "Gateway offline"->"GW offline";"Gateway connected via Bluetooth"->"Bluetooth";"Gateway connected"->"Wi-Fi";else->"Waiting for GW"
                }
                text(canvas,status,
                    left,top+38*scale,10*scale*smallTextScale,muted,maxWidth=brandWidth-8*scale)
                if (headerTabs) {
                    val tabWidth = (right-left-brandWidth)/3
                    DashboardTabs.titles.forEachIndexed { index,title ->
                        val rect=RectF(left+brandWidth+index*tabWidth,top,left+brandWidth+(index+1)*tabWidth-3*scale,top+43*scale)
                        if(index==page) rounded(canvas,rect,selected,8*scale)
                        center(canvas,title,rect.centerX(),top+27*scale,15*scale,if(index==page)foreground else muted,rect.width()-8*scale)
                        controls += rect to DashboardAction.Tab(index)
                    }
                }
                top = maxOf(top + 56*scale, area.top + minimumHeaderHeightPx)
            }
            val content=RectF(left,top,right,(area.bottom-padding).coerceAtLeast(top))
            if(content.height()<1)return
            when(page) {
                1 -> consumption(canvas,content,snapshot,scale,textScale,smallTextScale,distanceKm,controls,consumptionView,consumptionOffset)
                2 -> hvac(canvas,content,snapshot.hvac,scale,textScale,smallTextScale)
                else -> overview(canvas,content,snapshot,scale,textScale,smallTextScale)
            }
            hits=controls
        } finally { canvas.restoreToCount(saved) }
    }

    private fun overview(canvas: Canvas, area: RectF, snapshot: TelemetrySnapshot, scale: Float, numbers: Float, small: Float) {
        DashboardLayout.tiles(area.width(),area.height(),snapshot.values.size,9*scale).forEachIndexed { index,tile ->
            val m=snapshot.values[index]
            val r=RectF(area.left+tile.left,area.top+tile.top,area.left+tile.right,area.top+tile.bottom)
            rounded(canvas,r,panel,10*scale)
            val color=if(m.stale)muted else when(m.unit) {
                "kWh", "kWh/100 km" -> Color.rgb(196,178,255)
                "\u00b0C" -> Color.rgb(103,222,181)
                else -> accent
            }
            val inset=10*scale
            rounded(canvas,RectF(r.left+inset,r.top+8*scale,r.left+inset+26*scale,r.top+11*scale),color,2*scale)
            text(canvas,m.title,r.left+inset,r.top+inset+19*scale,12*scale*small,muted,maxWidth=r.width()-2*inset)
            val size=minOf(34*scale*numbers,r.height()*.34f)
            text(canvas,m.formatted(),r.left+inset,r.top+r.height()*.68f,size,color,true,r.width()-2*inset)
            text(canvas,m.unit,r.left+inset,r.bottom-9*scale,11*scale*small,muted,maxWidth=r.width()-2*inset)
        }
    }

    private fun consumption(canvas: Canvas, area: RectF, snapshot: TelemetrySnapshot, scale: Float,numbers: Float,
        small: Float,km: Int,controls: MutableList<Pair<RectF,DashboardAction>>,view: Int,offset: Float) {
        val body=RectF(area)
        if(body.height()<1)return
        val portrait=body.width()/body.height().coerceAtLeast(1f)<1.3f
        val aside=if(portrait)RectF(body.left,body.top+body.height()*.63f,body.right,body.bottom)
            else RectF(body.right-180*scale,body.top,body.right,body.bottom)
        val main=if(portrait)RectF(body.left,body.top,body.right,aside.top-10*scale)
            else RectF(body.left,body.top,aside.left-18*scale,body.bottom)
        val content=RectF(main.left,main.top,main.right,main.bottom-18*scale)
        consumptionWidth=content.width()
        fun drawView(index: Int,shift: Float) {
            val saved=canvas.save()
            canvas.clipRect(content)
            canvas.translate(shift,0f)
            if(index==2)chart(canvas,content,snapshot.consumption?.points.orEmpty(),km,scale,small,!snapshot.demo && snapshot.status=="Gateway offline")
            else energySummary(canvas,content,snapshot.consumption,index,km,scale,numbers,small)
            canvas.restoreToCount(saved)
        }
        drawView(view,offset)
        if(offset<0 && view<2)drawView(view+1,offset+content.width())
        if(offset>0 && view>0)drawView(view-1,offset-content.width())
        repeat(3) { index ->
            paint.color=if(index==view)accent else grid
            canvas.drawCircle(main.centerX()+(index-1)*15*scale,main.bottom-6*scale,3.5f*scale,paint)
        }
        val buttonsTop=aside.bottom-48*scale
        rangeSummary(canvas,RectF(aside.left,aside.top,aside.right,buttonsTop-8*scale),snapshot.consumption,scale,numbers,small)
        HistoryDistances.options.forEachIndexed { i,value ->
            val w=aside.width()/2
            val r=RectF(aside.left+i*w+2*scale,buttonsTop,aside.left+(i+1)*w-2*scale,aside.bottom)
            rounded(canvas,r,if(value==km)selected else panel,8*scale)
            center(canvas,"$value km",r.centerX(),r.centerY()+5*scale,15*scale,if(value==km)foreground else muted,r.width()-8*scale)
            controls+=r to DashboardAction.Distance(value)
        }
    }

    private fun energySummary(canvas: Canvas,area: RectF,data: ConsumptionDisplay?,view: Int,km: Int,scale: Float,numbers: Float,small: Float) {
        val t=if(view==0)data?.trip ?: EnergyTotals() else ConsumptionMath.totals(data?.points.orEmpty(),km)
        val available=if(view==0)t.measuredIntervals>0 else t.distanceKm>0
        val s=minOf(scale,area.height()/237f).coerceAtLeast(.05f)
        val top=area.top
        val label=if(view==0)"Trip energy" else "Last $km km"
        text(canvas,label,area.left,top+14*s,12*s*small,muted)
        text(canvas,if(available)number(t.balanceWh/1000,2)+" kWh" else "-",area.left,top+61*s,40*s*numbers,foreground,true,area.width()*.48f)
        val mid=area.left+area.width()*.53f
        text(canvas,"Average consumption",mid,top+14*s,12*s*small,muted,maxWidth=area.width()*.45f)
        text(canvas,t.average?.let {number(it,1)+" kWh/100 km"} ?: "-",mid,top+45*s,23*s*numbers,foreground,maxWidth=area.width()*.45f)
        val duration=t.startedAt?.let { ((t.endedAt ?: System.currentTimeMillis())-it).coerceAtLeast(0)/60_000 }
        val context=if(view==0)duration?.let {"$it min · AA session"} ?: "Connect Android Auto to start a trip" else "Across AA sessions"
        text(canvas,context,area.left,top+84*s,11*s*small,muted,maxWidth=area.width()*.52f)
        text(canvas,if(available)"Trip: "+number(t.distanceKm,1)+" km" else "-",mid,top+78*s,12*s*small,muted,maxWidth=area.width()*.45f)
        val max=maxOf(1.0,t.usedWh,kotlin.math.abs(t.balanceWh),t.recoveredWh)
        listOf("Used" to t.usedWh,"Recovered" to t.recoveredWh,"Net" to t.balanceWh).forEachIndexed { i,(name,value) ->
            val y=top+(115+i*29)*s
            text(canvas,name,area.left,y,12*s*small,muted,maxWidth=94*s)
            val r=RectF(area.left+100*s,y-10*s,area.right-110*s,y-2*s)
            if(r.width()>0) {
                rounded(canvas,r,panel,3*s)
                if(available && value!=0.0)rounded(canvas,RectF(r.left,r.top,r.left+(kotlin.math.abs(value)/max*r.width()).toFloat(),r.bottom),if(i==1)Color.rgb(108,206,168) else if(i==0)muted else accent,3*s)
            }
            text(canvas,if(available)number(value/1000,2)+" kWh" else "-",area.right-103*s,y,14*s,foreground,maxWidth=103*s)
        }
        if(t.partial)text(canvas,"Incomplete recording",area.left,area.bottom-2*s,10*s*small,muted)
    }

    private fun rangeSummary(canvas: Canvas, aside: RectF, data: ConsumptionDisplay?, scale: Float, numbers: Float, small: Float) {
        val s=minOf(scale,aside.height()/265f).coerceAtLeast(.05f)
        val x=aside.left+5*s
        var y=aside.top+16*s
        val stale=data?.estimate?.stale != false
        text(canvas,"Estimated range",x,y,12*s*small,muted,maxWidth=aside.width())
        y+=38*s
        text(canvas,data?.estimate?.rangeKm?.let { number(it,0)+" km" } ?: "—",x,y,32*s*numbers,if(stale)muted else foreground,true,aside.width()-5*s)
        y+=26*s
        text(canvas,"Driving average · last 50 km",x,y,11*s*small,muted,maxWidth=aside.width())
        y+=24*s
        text(canvas,data?.estimate?.average?.let { number(it,1)+" kWh/100 km" } ?: "—",x,y,19*s,if(stale)muted else foreground,maxWidth=aside.width()-5*s)
        y+=26*s
        text(canvas,"Remaining energy",x,y,11*s*small,muted,maxWidth=aside.width())
        y+=23*s
        text(canvas,data?.energy?.value?.let { number(it,2)+" kWh" } ?: "—",x,y,20*s,if(data?.energy?.stale!=false)muted else foreground,maxWidth=aside.width()-5*s)
        y+=26*s
        text(canvas,"Battery SOC",x,y,11*s*small,muted,maxWidth=aside.width())
        y+=24*s
        text(canvas,data?.soc?.value?.let {number(it,0)+" %"} ?: "—",x,y,19*s,if(data?.soc?.stale!=false)muted else foreground,maxWidth=aside.width()-5*s)
        y+=26*s
        text(canvas,"Last 5 min",x,y,11*s*small,muted,maxWidth=aside.width())
        y+=24*s
        text(canvas,data?.recentConsumption?.value?.let {number(it,1)+" kWh/100 km"} ?: "—",x,y,19*s,
            if(data?.recentConsumption?.stale!=false)muted else foreground,maxWidth=aside.width()-5*s)
    }

    private fun chart(canvas: Canvas, area: RectF, points: List<ConsumptionPoint>, km: Int, scale: Float, small: Float, stale: Boolean) {
        text(canvas,"Consumption",area.left,area.top+15*scale,14*scale,foreground)
        text(canvas,"kWh/100 km",area.left,area.top+32*scale,11*scale*small,muted)
        val window=DistanceWindow.of(points,km)
        val origin=window.origin
        val start=window.start
        val speeds=points.filter {it.odometerKm>=start && it.startKm<=window.end}.mapNotNull {it.averageSpeedKmh}
        val plot=RectF(area.left+34*scale,area.top+44*scale,area.right-(if(speeds.isEmpty())8 else 40)*scale,area.bottom-29*scale)
        if(plot.width()<=0 || plot.height()<=0)return
        val smoothed=ConsumptionMath.smoothed(points)
        // Include the left neighbour so a moving window has no artificial gap at its edge.
        val firstVisible=smoothed.indexOfFirst { it.odometerKm>=start }
        val visible=if(firstVisible<0)emptyList() else smoothed.drop((firstVisible-1).coerceAtLeast(0))
        val maximum=maxOf(30.0,ceil((visible.maxOfOrNull { it.consumption } ?: 20.0)/10)*10)
        val minimum=minOf(0.0,floor((visible.minOfOrNull {it.consumption} ?: 0.0)/10)*10)
        fun x(distance: Double)=plot.left+((distance-start)/km*plot.width()).toFloat()
        fun y(consumption: Double)=plot.bottom-((consumption-minimum)/(maximum-minimum)*plot.height()).toFloat()
        val maximumSpeed=maxOf(50.0,ceil((speeds.maxOrNull() ?: 0.0)/50)*50)
        fun speedY(speed: Double)=plot.bottom-(speed/maximumSpeed*plot.height()).toFloat()
        if(speeds.isNotEmpty()) {
            text(canvas,"Average speed",area.right-113*scale,area.top+15*scale,11*scale*small,amber,maxWidth=113*scale)
            text(canvas,"km/h",plot.right+5*scale,area.top+32*scale,10*scale*small,amber,maxWidth=35*scale)
            listOf(0.0,maximumSpeed/2,maximumSpeed).forEach {v ->
                text(canvas,number(v,0),plot.right+6*scale,speedY(v)+4*scale,10*scale*small,amber,maxWidth=34*scale)
            }
        }
        listOf(minimum,(maximum+minimum)/2,maximum).forEach { value ->
            line(canvas,plot.left,y(value),plot.right,y(value),grid,scale)
            text(canvas,number(value,0),plot.left-28*scale,y(value)+4*scale,11*scale,muted)
        }
        for(i in 0..2) {
            val px=plot.left+i*plot.width()/2
            line(canvas,px,plot.top,px,plot.bottom,grid,scale)
            val label=number(start-origin+i*km/2.0,if((start-origin)%1>.01)1 else 0)
            val width=paint.apply { textSize=11*scale }.measureText(label)
            val tx=when(i){0->px;2->px-width;else->px-width/2}
            text(canvas,label,tx,plot.bottom+17*scale,11*scale,muted)
        }
        text(canvas,"Distance (km)",plot.left,area.bottom-1*scale,11*scale*small,muted,maxWidth=plot.width())
        val saved=canvas.save();canvas.clipRect(plot)
        val cyan=if(stale)muted else Color.rgb(92,224,226)
        val green=if(stale)muted else Color.rgb(157,239,191)
        val baseline=y(0.0)
        val runs=ConsumptionMath.runs(visible)
        runs.forEach { part ->
            val curve=Path()
            // A stored value represents the whole interval, including its start.
            // Only missing distance splits a curve; an AA pause is a marker.
            curve.moveTo(x(part.first().startKm),y(part.first().consumption))
            part.forEachIndexed { i,p ->
                val px=x(p.odometerKm);val py=y(p.consumption)
                if(i==0)curve.lineTo(px,py) else {
                    val old=part[i-1]
                    // Midpoint quadratics have continuous tangents and remain within
                    // adjacent values, avoiding both overshoot and per-sample ripples.
                    curve.quadTo(x(old.odometerKm),y(old.consumption),
                        (x(old.odometerKm)+px)/2,(y(old.consumption)+py)/2)
                }
            }
            part.last().let { curve.quadTo(x(it.odometerKm),y(it.consumption),x(it.odometerKm),y(it.consumption)) }
            val fill=Path(curve).apply {
                lineTo(x(part.last().odometerKm),baseline)
                lineTo(x(part.first().startKm),baseline);close()
            }
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(0f,plot.top,0f,plot.bottom,
                Color.argb(if(stale)65 else 145,Color.red(green),Color.green(green),Color.blue(green)),
                Color.argb(8,Color.red(cyan),Color.green(cyan),Color.blue(cyan)),Shader.TileMode.CLAMP)
            canvas.drawPath(fill,paint)
            paint.shader=LinearGradient(0f,plot.top,0f,plot.bottom,green,cyan,Shader.TileMode.CLAMP)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=2.5f*scale
            canvas.drawPath(curve,paint)
            paint.shader=null;paint.style=Paint.Style.FILL
        }
        if(speeds.isNotEmpty())runs.forEach {part ->
            var speedCurve=Path()
            var drawing=false
            fun finish() {
                if(drawing) {
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=1.75f*scale;paint.color=amber
                    canvas.drawPath(speedCurve,paint)
                }
                speedCurve=Path();drawing=false
            }
            part.forEach {p ->
                val speed=p.averageSpeedKmh
                if(speed==null)finish() else {
                    if(!drawing) {speedCurve.moveTo(x(p.startKm),speedY(speed));drawing=true}
                    speedCurve.lineTo(x(p.odometerKm),speedY(speed))
                }
            }
            finish()
        }
        paint.style=Paint.Style.STROKE;paint.strokeWidth=scale;paint.color=muted
        paint.pathEffect=DashPathEffect(floatArrayOf(3*scale,4*scale),0f)
        val pauses=ConsumptionMath.pauses(points).filter {it>=start && it<=window.end}
        pauses.forEach {at -> canvas.drawLine(x(at),plot.top,x(at),plot.bottom,paint)}
        paint.pathEffect=null;paint.style=Paint.Style.FILL
        pauses.forEach {at ->
            paint.color=muted;canvas.drawCircle(x(at),plot.top+3*scale,2.5f*scale,paint)
            text(canvas,"Pause",x(at)+4*scale,plot.top+12*scale,9*scale*small,muted,maxWidth=40*scale)
        }
        canvas.restoreToCount(saved)
        if(points.isEmpty())center(canvas,"Waiting for driving data",plot.centerX(),plot.centerY(),13*scale,muted,plot.width())
    }

    private fun hvac(canvas: Canvas, area: RectF, data: HvacDisplay?, scale: Float, numbers: Float, small: Float) {
        hvacBody(canvas,area,data,minOf(scale,area.height()/320f).coerceAtLeast(.05f),numbers,small)
    }
    private fun hvacBody(canvas: Canvas, area: RectF, data: HvacDisplay?, scale: Float, numbers: Float, small: Float) {
        text(canvas,"Cabin climate",area.left,area.top+17*scale,16*scale,foreground,true)
        text(canvas,"Operating mode: ${data?.mode ?: "—"}",area.left,area.top+36*scale,11*scale*small,muted,maxWidth=area.width())
        val gap=20*scale
        val tail=48*scale
        val width=(area.width()-tail-3*gap)/3
        val top=area.top+53*scale
        val bottom=minOf(area.top+area.height()*.74f,top+195*scale)
        val stages=List(3) { i -> RectF(area.left+i*(width+gap),top,area.left+i*(width+gap)+width,bottom) }
        stages.forEachIndexed { i,r ->
            rounded(canvas,r,when(i){1->Color.rgb(25,46,64);2->Color.rgb(54,43,37);else->panel},10*scale)
            text(canvas,listOf("Intake","Evaporator","Heater")[i],r.left+10*scale,r.top+23*scale,15*scale,foreground,true,r.width()-20*scale)
            if(i>0)line(canvas,r.left+10*scale,r.top+31*scale,r.right-10*scale,r.top+31*scale,if(i==1)accent else amber,2*scale)
            val fields=when(i){0->listOf("Upstream air" to "hvac_upstream_c","Airflow" to "airflow_gps")
                1->listOf("Actual · probe" to "evaporator_c","Target" to "evaporator_setpoint_c")
                else->listOf("Actual · water" to "heater_outlet_c","Target · water" to "heater_setpoint_c")}
            fields.forEachIndexed { row,(label,key) ->
                val m=data?.readings?.get(key)
                val y=r.top+51*scale+row*(r.height()-45*scale)/2
                text(canvas,label,r.left+10*scale,y,11*scale*small,muted,maxWidth=r.width()-20*scale)
                text(canvas,(m?.formatted() ?: "—")+(m?.unit?.let { " $it" } ?: ""),r.left+10*scale,y+27*scale,
                    23*scale*numbers,if(m?.stale!=false)muted else foreground,maxWidth=r.width()-20*scale)
            }
            arrow(canvas,r.right+4*scale,r.centerY(),r.right+gap-4*scale,r.centerY(),scale)
        }
        val cabinX=area.right-tail+4*scale
        text(canvas,"To",cabinX,top+(bottom-top)/2-2*scale,11*scale,muted,maxWidth=tail)
        text(canvas,"cabin",cabinX,top+(bottom-top)/2+14*scale,11*scale,muted,maxWidth=tail)
        val equipmentTop=bottom+20*scale
        line(canvas,area.left,equipmentTop-8*scale,area.right,equipmentTop-8*scale,grid,scale)
        listOf("Compressor","HV heater","2-way valve","3-way valve").forEachIndexed { i,label ->
            val x=area.left+i*area.width()/4
            val w=area.width()/4-5*scale
            text(canvas,label,x,equipmentTop+10*scale,11*scale*small,muted,maxWidth=w)
            text(canvas,data?.equipment?.get(label) ?: "—",x,equipmentTop+33*scale,18*scale,muted,maxWidth=w)
        }
    }

    private fun arrow(canvas: Canvas,x1: Float,y1: Float,x2: Float,y2: Float,scale: Float) {
        line(canvas,x1,y1,x2,y2,muted,1.5f*scale)
        line(canvas,x2-4*scale,y2-4*scale,x2,y2,muted,1.5f*scale)
        line(canvas,x2-4*scale,y2+4*scale,x2,y2,muted,1.5f*scale)
    }
    private fun line(canvas: Canvas,x1: Float,y1: Float,x2: Float,y2: Float,color: Int,width: Float) {
        paint.color=color;paint.strokeWidth=width;canvas.drawLine(x1,y1,x2,y2,paint)
    }
    private fun rounded(canvas: Canvas,r: RectF,color: Int,radius: Float) { paint.color=color;canvas.drawRoundRect(r,radius,radius,paint) }
    private fun center(canvas: Canvas,value: String,x: Float,baseline: Float,size: Float,color: Int,maxWidth: Float) {
        paint.textSize=size;paint.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        val adjusted=minOf(size,size*maxWidth/paint.measureText(value).coerceAtLeast(1f))
        paint.textSize=adjusted
        text(canvas,value,x-paint.measureText(value)/2,baseline,adjusted,color)
    }
    private fun text(canvas: Canvas,value: String,x: Float,baseline: Float,size: Float,color: Int,bold: Boolean=false,maxWidth: Float=Float.POSITIVE_INFINITY) {
        paint.color=color;paint.textSize=size;paint.typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL)
        val measured=paint.measureText(value)
        if(measured>maxWidth && measured>0)paint.textSize*=maxWidth.coerceAtLeast(1f)/measured
        canvas.drawText(value,x,baseline,paint)
    }
    private fun number(value: Double,decimals: Int)=String.format(Locale.UK,"%.${decimals}f",value)
}
