package ca.threeholepunchmedia.sofaglow
import android.graphics.*
import kotlin.math.*
object WeatherGlyph {
    fun draw(c:Canvas,x:Float,y:Float,size:Float,code:Int,opacity:Int,animated:Boolean){
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        val alpha=opacity.coerceIn(25,100)*255/100
        val t=if(animated)(android.os.SystemClock.elapsedRealtime()%4000L)/4000f else 0f
        c.save();c.translate(x,y);c.scale(size/100f,size/100f)
        fun color(v:Int){p.color=v;p.alpha=alpha}
        fun sun(cx:Float,cy:Float,r:Float){
            color(0xffffcc68.toInt());p.style=Paint.Style.FILL;c.drawCircle(cx,cy,r,p)
            p.strokeWidth=4f;p.strokeCap=Paint.Cap.ROUND
            for(i in 0..7){val angle=(i*Math.PI/4+t*Math.PI/4);val dx=cos(angle).toFloat();val dy=sin(angle).toFloat();c.drawLine(cx+dx*(r+6),cy+dy*(r+6),cx+dx*(r+13),cy+dy*(r+13),p)}
        }
        fun cloud(){
            color(0xffdce6f2.toInt());c.drawCircle(29f,49f,15f,p);c.drawCircle(49f,38f,22f,p);c.drawCircle(72f,49f,16f,p);c.drawRoundRect(14f,46f,88f,64f,10f,10f,p)
        }
        when(code){
            0->sun(50f,50f,23f)
            1,2->{sun(30f,30f,15f);cloud()}
            3->cloud()
            45,48->{cloud();color(0xffb4c7dc.toInt());p.strokeWidth=4f;p.strokeCap=Paint.Cap.ROUND;for(i in 0..2)c.drawLine(20f,73f+i*9,80f,73f+i*9,p)}
            else->{
                cloud()
                if(code in 71..77 || code in 85..86){
                    color(Color.WHITE);p.strokeWidth=2.5f
                    for(i in 0..2){val sx=26f+i*23;val sy=76f+((t*10+i*3)%12);for(j in 0..2){val angle=j*Math.PI/3;val dx=cos(angle).toFloat()*5;val dy=sin(angle).toFloat()*5;c.drawLine(sx-dx,sy-dy,sx+dx,sy+dy,p)}}
                }else if(code>=95){
                    color(0xffffcc68.toInt());val bolt=Path().apply{moveTo(53f,62f);lineTo(40f,82f);lineTo(53f,80f);lineTo(45f,99f);lineTo(70f,73f);lineTo(56f,75f);close()};c.drawPath(bolt,p)
                }else{
                    color(0xff72bbff.toInt());p.strokeWidth=5f;p.strokeCap=Paint.Cap.ROUND
                    for(i in 0..2){val sx=29f+i*22;val sy=70f+((t*12+i*4)%12);c.drawLine(sx,sy,sx-5,sy+11,p)}
                }
            }
        }
        c.restore()
    }
}
