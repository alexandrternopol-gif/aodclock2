package com.alex.aodclock

import kotlin.math.*

/** Native port of the approved revision-2 pose equations. Coordinates are in
 * the original 941 x 1672 drawing; the view maps them to 360 x 640 design space.
 * All motion is parametric: no decoded animation frames. */
internal class AodRigPose(time: Double, gripX: Double, gripY: Double, gripAngle: Double) {
    internal data class P(val x: Double, val y: Double)
    private class R(val o: P, val a: P, angle: Double) {
        private val c = cos(angle)
        private val s = sin(angle)
        fun at(p: P): P {
            val x = p.x - o.x; val y = p.y - o.y
            return P(a.x + c*x - s*y, a.y + s*x + c*y)
        }
    }
    private data class Bones(val hip: P, val knee: P, val ankle: P)
    private data class Leg(val rest: Bones, val th: Double, val sh: Double, val ft: Double, val k: P, val a: P, val upper: R)
    companion object {
        private const val DEG = Math.PI / 180.0
        private const val TAU = Math.PI * 2.0
        internal const val SPRITE_SCALE = .1975
        private val near = Bones(P(430.0,945.0),P(531.0,1038.0),P(420.0,1482.0))
        private val far = Bones(P(592.0,930.0),P(648.0,1031.0),P(762.0,1489.0))
        private val spine = P(430.0,864.0)
        private val neck = P(434.0,362.0)
        private val shoulder = P(562.0,414.0)
        private val elbow = P(598.0,664.0)
        private val wrist = P(696.0,550.0)
        private val scarfRoot = P(454.0,484.0)
        private val scarfMid = P(467.0,621.0)
        private fun lerp(a: Double,b: Double,t: Double) = a+(b-a)*t
        private fun mix(a: P,b: P,t: Double) = if(t<=0.0)a else if(t>=1.0)b else P(lerp(a.x,b.x,t),lerp(a.y,b.y,t))
        internal fun smooth(a: Double,b: Double,x: Double): Double { val t=((x-a)/(b-a)).coerceIn(0.0,1.0);return t*t*(3-2*t) }
        private fun rot(p: P,o: P,a: P,angle: Double) = R(o,a,angle).at(p)
        private fun localMap(a: P,b: P,c: P,d: P) = R(a,c,atan2(d.y-c.y,d.x-c.x)-atan2(b.y-a.y,b.x-a.x))
        private fun dist(a: P,b: P) = hypot(a.x-b.x,a.y-b.y)
        private fun distLine(p: P,a: P,b: P): Double {
            val vx=b.x-a.x;val vy=b.y-a.y;val t=(((p.x-a.x)*vx+(p.y-a.y)*vy)/(vx*vx+vy*vy)).coerceIn(0.0,1.0)
            return hypot(p.x-a.x-t*vx,p.y-a.y-t*vy)
        }
        private fun sample(a: DoubleArray,phase: Double): Double {
            val n=a.size;val z=((phase%1.0+1.0)%1.0)*n;val i=floor(z).toInt();val t=z-i
            val v0=a[(i+n-1)%n];val v1=a[i];val v2=a[(i+1)%n];val v3=a[(i+2)%n]
            return .5*((2*v1)+(-v0+v2)*t+(2*v0-5*v1+4*v2-v3)*t*t+(-v0+3*v1-3*v2+v3)*t*t*t)
        }
        private val NTHIGH = doubleArrayOf(0.0,0.0,-0.5,-1.0,-1.5,-2.0,-3.0,-4.0,-5.0,-6.0,-7.0,-8.0,-9.0,-10.0,-10.0,-9.0,-8.0,-6.5,-5.0,-3.0,-1.0,1.0,3.0,4.5,4.5,3.5,2.5,1.5,0.5,0.0)
        private val NSHIN = doubleArrayOf(0.0,0.0,-0.5,-1.0,-2.0,-4.0,-7.0,-11.0,-15.0,-19.0,-23.0,-26.0,-29.0,-31.0,-32.0,-31.0,-29.0,-26.0,-22.0,-17.0,-12.0,-6.0,0.0,6.0,8.0,7.0,5.0,3.0,1.0,0.0)
        private val NFOOT = doubleArrayOf(0.0,0.0,0.0,-0.5,-1.0,-1.0,0.0,1.0,2.0,3.0,4.0,5.0,6.0,7.0,7.0,6.0,5.0,3.0,2.0,0.0,-1.0,-2.0,-3.0,-4.0,-3.0,-2.0,-1.0,0.0,0.0,0.0)
        private val FTHIGH = doubleArrayOf(0.0,0.0,0.0,0.5,0.7,1.0,1.7,2.5,3.0,4.0,4.5,5.5,6.0,6.5,7.0,6.8,6.0,5.5,4.5,3.0,2.0,1.0,0.0,-2.0,-2.5,-2.0,-1.5,-0.5,0.0,0.0)
        private val FSHIN = doubleArrayOf(0.0,0.0,0.5,1.0,2.0,3.0,5.0,7.0,9.0,12.0,15.0,18.0,20.0,22.0,23.0,22.0,20.0,19.0,17.0,14.0,10.0,6.0,2.0,-3.0,-5.0,-4.0,-3.0,-2.0,-1.0,0.0)
        private val FFOOT = doubleArrayOf(0.0,0.0,0.0,0.2,0.5,1.0,1.3,1.5,2.0,3.0,4.0,4.0,5.0,5.0,5.0,4.0,3.0,2.0,1.0,0.0,-1.0,-2.0,-2.0,-2.0,-1.5,-1.0,0.0,0.0,0.0,0.0)
    }
    private val phase=(time/3.0)%1.0
    private val k=TAU*phase
    private val spineAngle=(1.35*sin(k-.45)+.48*sin(2*k+.7))*DEG
    private val breathing=3.5*sin(k+.2)
    val blink=smooth(2.03,2.17,phase*3)*(1-smooth(2.33,2.49,phase*3))
    private val headAngle=(3.2*sin(k+.35)+2.1*sin(2*k-.15)+2.1*blink)*DEG
    private val headShift=P(7*sin(k-.25),4*sin(k+1)+3*blink)
    private val scarf1=(5.5*sin(k-.7)+2.5*sin(2*k+.2))*DEG
    private val scarf2=(7.2*sin(k-1.15)+1.8*sin(3*k-.1))*DEG
    private val hair=10*sin(k-.88)+4*sin(2*k+.6)
    private val torsoR=R(spine,spine,spineAngle)
    private val headR: R
    private val scarfRootR=R(scarfRoot,scarfRoot,scarf1)
    private val scarfTailR=R(scarfMid,scarfRootR.at(scarfMid),scarf1+scarf2)
    private val nearLeg=leg(true)
    private val farLeg=leg(false)
    private val upperArmR: R
    private val lowerArmR: R
    private val handR: R
    init {
        val base=torso(neck)
        headR=R(neck,P(base.x+headShift.x,base.y+headShift.y),spineAngle+headAngle)
        val s=torso(shoulder);val d1=dist(elbow,shoulder);val d2=dist(wrist,elbow)
        val w=P(wrist.x+gripX/SPRITE_SCALE+1.4*sin(k),wrist.y+gripY/SPRITE_SCALE+1.8*sin(k+.7))
        val vx=wrist.x-shoulder.x;val vy=wrist.y-shoulder.y
        val side=if(vx*(elbow.y-shoulder.y)-vy*(elbow.x-shoulder.x)<0)-1.0 else 1.0
        val dx=w.x-s.x;val dy=w.y-s.y;val d=hypot(dx,dy)
        val len=d.coerceIn(abs(d1-d2)+1,d1+d2-1);val ux=dx/(if(d==0.0)1.0 else d);val uy=dy/(if(d==0.0)1.0 else d)
        val h0=(d1*d1-d2*d2+len*len)/(2*len);val h=sqrt(max(0.0,d1*d1-h0*h0))
        val e=P(s.x+ux*h0-uy*h*side,s.y+uy*h0+ux*h*side)
        val end=P(s.x+ux*len,s.y+uy*len)
        upperArmR=localMap(shoulder,elbow,s,e);lowerArmR=localMap(elbow,wrist,e,end)
        handR=R(wrist,end,gripAngle*DEG+1.2*DEG*sin(k-.3))
    }
    private fun torso(p: P): P {
        val w=1-smooth(790.0,925.0,p.y)
        if(w<=0.0)return p
        val q=torsoR.at(p)
        return mix(p,P(q.x,q.y+breathing*w),w)
    }
    private fun leg(isNear: Boolean): Leg {
        val q=if(isNear)near else far
        val th=sample(if(isNear) NTHIGH else FTHIGH,phase)*.12*DEG
        val raw=sample(if(isNear) NSHIN else FSHIN,phase)
        val sh=raw*(if(isNear){if(raw<0).78 else .35}else{if(raw>0).69 else .35})*DEG
        val ft=sample(if(isNear) NFOOT else FFOOT,phase)*.38*DEG
        val upper=R(q.hip,q.hip,th);val k=upper.at(q.knee);val a=rot(q.ankle,q.knee,k,th+sh)
        return Leg(q,th,sh,ft,k,a,upper)
    }
    fun legVertex(p: P,isNear: Boolean): P {
        val l=if(isNear)nearLeg else farLeg;val r=l.rest
        val planted=smooth(r.knee.y-55,r.knee.y-12,p.y)
        if(planted==0.0)return p
        val knee=smooth(r.knee.y-15,r.knee.y+70,p.y)
        val upper=l.upper.at(p);val shin=rot(upper,l.k,l.k,l.sh*knee)
        val foot=rot(shin,l.a,l.a,l.ft*smooth(r.ankle.y-44,r.ankle.y+48,p.y))
        return mix(p,foot,planted)
    }
    fun bodyVertex(p: P): P {
        val x=p.x;val y=p.y;var v=torso(p)
        val leftW=(1-smooth(210.0,320.0,x))*smooth(470.0,960.0,y)
        v=mix(v,p,leftW)
        val center=450+max(0.0,y-500)*.10
        val scarfW=(1-smooth(31.0,90.0,abs(x-center)))*smooth(476.0,540.0,y)*(1-smooth(755.0,827.0,y))
        if(scarfW>0) {
            val tail=mix(scarfRootR.at(p),scarfTailR.at(p),smooth(580.0,660.0,y))
            v=mix(v,torso(tail),scarfW)
        }
        val headW=1-smooth(322.0,407.0,y)
        if(headW>0) {
            val hairW=(1-smooth(34.0,85.0,min(abs(x-323),abs(x-546))))*smooth(217.0,352.0,y)*(1-smooth(359.0,400.0,y))
            v=mix(v,headR.at(P(x+hair*hairW,y+.14*abs(hair)*hairW)),headW)
        }
        val armW=smooth(539.0,608.0,x)*smooth(355.0,420.0,y)*(1-smooth(728.0,803.0,y))
        if(armW>0) {
            val fore=smooth(-32.0,32.0,distLine(p,shoulder,elbow)-distLine(p,elbow,wrist))
            val handW=smooth(635.0,675.0,x)*(1-smooth(535.0,579.0,y))
            val av=mix(mix(upperArmR.at(p),lowerArmR.at(p),fore),handR.at(p),handW)
            v=mix(v,av,armW)
        }
        return v
    }
}
