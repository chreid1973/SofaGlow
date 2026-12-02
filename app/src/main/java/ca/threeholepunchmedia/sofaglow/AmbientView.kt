package ca.threeholepunchmedia.sofaglow
import android.content.Context
import android.graphics.*
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import android.text.format.DateFormat

class AmbientView(context: Context) : View(context) {
    private val prefs = GlowPrefs(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val executor = Executors.newSingleThreadExecutor()
    private var weather: WeatherClient.Weather? = null
    private var lastFetch = 0L
    private var failed = false
    private var attached = false
    private val tick = object : Runnable {
        override fun run() {
            if (!attached) return
            if (prefs.flag("weather",false) && System.currentTimeMillis()-lastFetch >= 900000L) {
                lastFetch = System.currentTimeMillis()
                val city = prefs.text("city","").trim()
                if (city.isNotEmpty()) executor.execute {
                    val result = runCatching { WeatherClient.fetch(city) }
                    post { if (attached) { result.onSuccess { weather=it; failed=false }; result.onFailure { failed=true }; invalidate() } }
                }
            }
            invalidate()
            postDelayed(this,1000L)
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); attached=true; post(tick) }
    override fun onDetachedFromWindow() { attached=false; removeCallbacks(tick); executor.shutdownNow(); super.onDetachedFromWindow() }
    private fun widget(canvas: Canvas, lines: List<Pair<String,Float>>, pos: Int, scale: Float, opacity: Int, color: Int, drift: Boolean) {
        val w=width.toFloat(); val h=height.toFloat()
        val col=pos.coerceIn(0,8)%3; val row=pos.coerceIn(0,8)/3
        val sizes=lines.map { it.second*h*scale }
        val total=sizes.sum()+h*.015f*(lines.size-1)
        val m=System.currentTimeMillis()/60000L
        val dx=if(drift) kotlin.math.sin(m.toDouble()).toFloat()*w*.008f else 0f
        val dy=if(drift) kotlin.math.cos(m.toDouble()).toFloat()*h*.008f else 0f
        val x=(when(col){0->w*.06f;1->w*.5f;else->w*.94f})+dx
        var y=(when(row){0->h*.07f;1->(h-total)/2;else->h*.93f-total})+dy
        paint.textAlign=when(col){0->Paint.Align.LEFT;1->Paint.Align.CENTER;else->Paint.Align.RIGHT}
        paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
        paint.color=color
        paint.alpha=(opacity.coerceIn(10,100)*255/100)
        lines.forEachIndexed { i,line ->
            paint.textSize=sizes[i]
            val available=if(col==1) w*.86f else w*.43f
            val measured=paint.measureText(line.first)
            if(measured>available) paint.textSize*=available/measured
            y+=sizes[i]
            canvas.drawText(line.first,x,y-paint.descent(),paint)
            y+=h*.015f
        }
        paint.alpha=255
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w=width.toFloat(); val h=height.toFloat()
        if(w<=0 || h<=0) return
        canvas.drawColor(Color.BLACK)
        if(prefs.text("background","Midnight")!="Pure black") {
            val shade=when(prefs.text("background","Midnight")){"Warm amber"->Color.rgb(65,39,25);"Forest"->Color.rgb(21,52,41);else->Color.rgb(33,46,66)}
            paint.shader=RadialGradient(w*.55f,h*.65f,w*.75f,intArrayOf(shade,Color.rgb(7,10,16),Color.BLACK),null,Shader.TileMode.CLAMP)
            canvas.drawRect(0f,0f,w,h,paint); paint.shader=null
        }
        val now=Date()
        val format=when(prefs.text("format","System")){"12-hour"->"h:mm a";"24-hour"->"HH:mm";else->if(DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"}
        val color=when(prefs.text("color","White")){"Amber"->Color.rgb(241,192,121);"Ice blue"->Color.rgb(170,211,245);else->Color.rgb(230,234,240)}
        val drift=prefs.flag("drift",true)
        if(prefs.flag("clock",true)) {
            val lines=mutableListOf(SimpleDateFormat(format,Locale.getDefault()).format(now) to .12f)
            if(prefs.flag("date",true)) lines.add(SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(now) to .035f)
            widget(canvas,lines,prefs.number("clockPos",4),prefs.number("clockSize",100)/100f,prefs.number("clockOpacity",100),color,drift)
        }
        if(prefs.flag("weather",false)) {
            val current=weather
            val lines=if(current!=null) {
                val fahrenheit=prefs.text("units","Celsius")=="Fahrenheit"
                val t=if(fahrenheit) current.temp*9/5+32 else current.temp
                listOf(String.format(Locale.getDefault(),"%.0f°%s",t,if(fahrenheit)"F" else "C") to .075f, (current.place+" · "+WeatherClient.description(current.code)) to .027f)
            } else listOf((if(prefs.text("city","").isBlank()) "Set weather city in SofaGlow" else if(failed) "Weather unavailable" else "Loading weather…") to .035f)
            widget(canvas,lines,prefs.number("weatherPos",8),prefs.number("weatherSize",100)/100f,prefs.number("weatherOpacity",100),color,drift)
        }
    }
}
