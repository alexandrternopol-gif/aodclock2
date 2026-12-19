package com.alex.aodclock

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*

/** Native layered character rig, revision 2 approved in the animation preview.
 * The five texture surfaces are loaded once; articulated joints are evaluated
 * from time and hand-contact position, at 20 FPS only while AOD is visible. */
class AodSceneView(context: Context) : View(context) {
    companion object {
        private const val W = 360f
        private const val H = 640f
        private const val SPRITE_X = 107.0
        private const val SPRITE_Y = 160.0
        private const val FRAME_MS = 50L
        private const val CACHE_SCALE = 2.4f
        private const val PAD = 16f
        private val ACTIVE = arrayOf("abcdef","bc","abged","abgcd","fgbc","afgcd","afgecd","abc","abcdefg","abfgcd")
        private val digitX = floatArrayOf(19f,91f,223f,294f)
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; style=Paint.Style.FILL }
    private val partPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private class Part(val bitmap: Bitmap, val x: Int, val y: Int, val cols: Int, val rows: Int) {
        val rest = Array((cols+1)*(rows+1)) { i ->
            AodRigPose.P(x+bitmap.width*(i%(cols+1)).toDouble()/cols,y+bitmap.height*(i/(cols+1)).toDouble()/rows)
        }
        val verts = FloatArray(rest.size*2)
    }
    private fun part(name: String, x: Int, y: Int, w: Int,h: Int,nx: Int,ny: Int): Part {
        val opts=BitmapFactory.Options().apply { inScaled=false; inPreferredConfig=Bitmap.Config.ARGB_8888 }
        val b=context.assets.open("aod_rig/$name.webp").use { checkNotNull(BitmapFactory.decodeStream(it,null,opts)) }
        require(b.width==w && b.height==h) { "Unexpected mesh texture dimensions: $name" }
        return Part(b,x,y,nx,ny)
    }
    private val far by lazy(LazyThreadSafetyMode.NONE) { part("far",510,866,380,806,16,36) }
    private val near by lazy(LazyThreadSafetyMode.NONE) { part("near",305,875,300,797,16,36) }
    private val body by lazy(LazyThreadSafetyMode.NONE) { part("body",0,0,880,1064,28,36) }
    private val tie by lazy(LazyThreadSafetyMode.NONE) { part("tie",415,450,110,335,14,28) }
    private val head by lazy(LazyThreadSafetyMode.NONE) { part("head",240,0,380,405,28,30) }
    private val eyes by lazy(LazyThreadSafetyMode.NONE) { part("eyes",369,178,196,92,16,8) }
    private val fingers by lazy(LazyThreadSafetyMode.NONE) { part("fingers",655,435,144,120,12,12) }
    private val digitCache = arrayOfNulls<Bitmap>(10)
    private var digits = intArrayOf(1,2,3,4)
    private var clockVisible = true
    private var characterVisible = true
    private var hasClock = false
    private var start = SystemClock.uptimeMillis()
    private data class Grip(val x: Double,val y: Double,val angle: Double)
    private fun gripFor(n: Int): Grip = if(ACTIVE[n].contains('a')) Grip(0.0,0.0,0.0) else Grip(20.2,7.0,50.0)
    private var gripFrom=gripFor(3)
    private var gripTo=gripFrom
    private var gripAt=start
    private fun grip(now: Long): Grip {
        val f=AodRigPose.smooth(0.0,400.0,(now-gripAt).toDouble())
        fun lerp(a: Double,b: Double)=a+(b-a)*f
        return Grip(lerp(gripFrom.x,gripTo.x),lerp(gripFrom.y,gripTo.y),lerp(gripFrom.angle,gripTo.angle))
    }

    init { setBackgroundColor(Color.BLACK) }
    fun setClockText(value: String) {
        val parsed=value.mapNotNull { ch -> Character.digit(ch,10).takeIf { it in 0..9 } }.toIntArray()
        if(parsed.size!=4)return
        val now=SystemClock.uptimeMillis()
        if(!hasClock) { gripTo=gripFor(parsed[2]);gripFrom=gripTo;gripAt=now;hasClock=true }
        else if(parsed[2]!=digits[2]) { gripFrom=grip(now);gripTo=gripFor(parsed[2]);gripAt=now }
        if(!digits.contentEquals(parsed)){digits=parsed;invalidate()}
    }
    fun setClockVisible(visible: Boolean) {
        if(clockVisible!=visible){clockVisible=visible;invalidate()}
    }
    fun setCharacterVisible(visible: Boolean) {
        if(characterVisible!=visible) {
            characterVisible=visible
            if(visible)start=SystemClock.uptimeMillis()
            invalidate()
        }
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();start=SystemClock.uptimeMillis();invalidate()}
    override fun onWindowVisibilityChanged(visibility: Int){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)invalidate()}

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        if(!clockVisible || width==0 || height==0)return
        val scale=minOf(width/W,height/H)
        val save=canvas.save()
        canvas.translate((width-W*scale)/2f,(height-H*scale)/2f);canvas.scale(scale,scale)
        if(!characterVisible) {
            for(i in 0..3)drawDigit(canvas,i,0f,0f,0)
            canvas.drawCircle(180f,286f,7.5f,white);canvas.drawCircle(180f,333f,7.5f,white)
            canvas.restoreToCount(save)
            return // No character textures or recurring animation ticks in clock-only mode.
        }
        val now=SystemClock.uptimeMillis();val elapsed=now-start;val time=elapsed/1000.0
        // The approved gentle lift: a single smooth gesture in each nine-second cycle.
        val cycle=time%9.0
        val lift=if(cycle in 8.1..8.95)sin(Math.PI*(cycle-8.1)/.85) else 0.0
        val dx=4.0*lift;val dy=-6.0*lift;val g=grip(now)
        val pose=AodRigPose(time,g.x+dx,g.y+dy,g.angle)
        // Digits one, two and four remain behind the character. Digit three
        // is a movable object with lower/back and upper/front depth sections.
        for(i in 0..3)if(i!=2)drawDigit(canvas,i,0f,0f,0)
        drawDigit(canvas,2,dx.toFloat(),dy.toFloat(),1)
        drawPart(canvas,far,pose,-1)
        drawPart(canvas,near,pose,1)
        drawPart(canvas,body,pose,0)
        drawPart(canvas,tie,pose,4)
        drawPart(canvas,head,pose,2)
        if(pose.blink>.001)drawPart(canvas,eyes,pose,3,pose.blink.toFloat())
        drawDigit(canvas,2,dx.toFloat(),dy.toFloat(),2)
        drawPart(canvas,fingers,pose,0)
        canvas.drawCircle(180f,286f,7.5f,white);canvas.drawCircle(180f,333f,7.5f,white)
        canvas.restoreToCount(save)
        if(isAttachedToWindow && windowVisibility==VISIBLE)postInvalidateDelayed(FRAME_MS-elapsed%FRAME_MS)
    }
    private fun drawPart(c: Canvas, part: Part, pose: AodRigPose, leg: Int, opacity: Float=1f) {
        for(i in part.rest.indices) {
            val p=when(leg){0->pose.bodyVertex(part.rest[i]);2->pose.headVertex(part.rest[i]);3->pose.torsoVertex(part.rest[i]);4->pose.tieVertex(part.rest[i]);else->pose.legVertex(part.rest[i],leg>0)}
            part.verts[2*i]=(SPRITE_X+AodRigPose.SPRITE_SCALE*p.x).toFloat()
            part.verts[2*i+1]=(SPRITE_Y+AodRigPose.SPRITE_SCALE*p.y).toFloat()
        }
        partPaint.alpha=(255*opacity).roundToInt().coerceIn(0,255)
        c.drawBitmapMesh(part.bitmap,part.cols,part.rows,part.verts,0,null,0,partPaint)
    }

    private fun drawDigit(c: Canvas,index: Int,dx: Float,dy: Float,layer: Int) {
        val bitmap=digitCache[digits[index]] ?: makeDigit(digits[index]).also {digitCache[digits[index]]=it}
        val l=digitX[index]+dx-PAD;val top=257f+dy-PAD
        val save=c.save()
        if(layer==1)c.clipRect(0f,324f+dy,W,H)
        if(layer==2)c.clipRect(0f,0f,W,324f+dy)
        c.drawBitmap(bitmap,null,RectF(l,top,l+bitmap.width/CACHE_SCALE,top+bitmap.height/CACHE_SCALE),bitmapPaint)
        c.restoreToCount(save)
    }
    /** Build the same seven-segment polygons as the reference; only ten small
     * images can ever be cached and no texture is re-decoded during animation. */
    private fun makeDigit(n: Int): Bitmap {
        val b=Bitmap.createBitmap(ceil((54f+2*PAD)*CACHE_SCALE).toInt(),ceil((103f+2*PAD)*CACHE_SCALE).toInt(),Bitmap.Config.ARGB_8888)
        val c=Canvas(b)
        c.scale(CACHE_SCALE,CACHE_SCALE);c.translate(PAD,PAD)
        val t=9.7f;val half=t/2;val mid=103f/2;val gap=2.2f
        fun poly(vararg p: Float): Path = Path().apply {moveTo(p[0],p[1]);for(i in 2 until p.size step 2)lineTo(p[i],p[i+1]);close()}
        fun hor(yy: Float): Path {
            val l=half+gap;val r=54f-half-gap
            return poly(l+half,yy-half,r-half,yy-half,r,yy,r-half,yy+half,l+half,yy+half,l,yy)
        }
        fun vert(xx: Float,top: Float,bottom: Float)=poly(xx,top,xx+half,top+half,xx+half,bottom-half,xx,bottom,xx-half,bottom-half,xx-half,top+half)
        val paths=mapOf('a' to hor(half),'g' to hor(mid),'d' to hor(103f-half),
            'f' to vert(half,half+gap,mid-gap),'b' to vert(54f-half,half+gap,mid-gap),
            'e' to vert(half,mid+gap,103f-half-gap),'c' to vert(54f-half,mid+gap,103f-half-gap))
        for(key in ACTIVE[n])paths[key]?.let {c.drawPath(it,white)}
        addGlow(b)
        return b
    }

    /** Bake the visible light halo into the digit's alpha bitmap. Unlike
     * Paint's mask filter this is independent of hardware/Canvas blur support.
     * Each digit is generated just once, not once per animation frame. */
    private fun addGlow(b: Bitmap) {
        val w=b.width;val h=b.height
        val pixels=IntArray(w*h)
        b.getPixels(pixels,0,w,0,0,w,h)
        val a=IntArray(pixels.size) { pixels[it] ushr 24 }
        val blur=a.copyOf()
        val temp=IntArray(a.size)
        val radius=(4.2f*CACHE_SCALE).roundToInt().coerceAtLeast(1)
        val window=2*radius+1
        // Three separable box passes approximate a Gaussian at a small cost.
        repeat(3) {
            for(y in 0 until h) {
                val row=y*w
                var sum=0
                for(x in 0..minOf(radius,w-1))sum+=blur[row+x]
                for(x in 0 until w) {
                    temp[row+x]=(sum+window/2)/window
                    val remove=x-radius;val add=x+radius+1
                    if(remove>=0)sum-=blur[row+remove]
                    if(add<w)sum+=blur[row+add]
                }
            }
            for(x in 0 until w) {
                var sum=0
                for(y in 0..minOf(radius,h-1))sum+=temp[y*w+x]
                for(y in 0 until h) {
                    blur[y*w+x]=(sum+window/2)/window
                    val remove=y-radius;val add=y+radius+1
                    if(remove>=0)sum-=temp[remove*w+x]
                    if(add<h)sum+=temp[add*w+x]
                }
            }
        }
        for(i in pixels.indices) {
            val core=a[i]
            val halo=(blur[i]*83+50)/100
            val alpha=core+((255-core)*halo+127)/255
            pixels[i]=(alpha shl 24) or 0x00ffffff
        }
        b.setPixels(pixels,0,w,0,0,w,h)
    }
}
