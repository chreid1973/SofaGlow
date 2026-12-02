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
    private val cinemaExecutor = Executors.newSingleThreadExecutor()
    private var cinema: CinemaClient.Frame? = null
    private var previous: CinemaClient.Frame? = null
    private var cinemaBusy = false
    private var cinemaError = false
    private var nextCinema = 0L
    private var fadeStart = 0L
    private val cinemaClient = CinemaClient()
    private val catalogClient = CatalogClient() 
    private var alternate = false
    private fun updateCinema() {
        if(prefs.text("background","Midnight")!="Cinema" || cinemaBusy || android.os.SystemClock.elapsedRealtime()<nextCinema) return
        val key=prefs.text("tmdb","").trim()
        val source=prefs.text("cinemaSource","TMDB")
        val urls=prefs.text("catalogUrls","")
        if(key.isEmpty() && (source=="TMDB" || urls.isBlank())) return
        cinemaBusy=true
        val type=prefs.text("cinemaType","Mixed")
        val logo=prefs.flag("cinemaLogo",true)
        val fallback=prefs.flag("catalogFallback",true)
        val quality=if(prefs.text("imageQuality","1280 wide")=="1280 wide") "w1280" else "original"
        val catalogTurn=source=="Personal catalogs" || (source=="Mixed sources" && (key.isBlank() || alternate))
        alternate=!alternate
        cinemaExecutor.execute {
            val result=runCatching {
                if(catalogTurn) {
                    runCatching { catalogClient.next(urls,type,logo,key,cinemaClient,quality) }.getOrElse {
                        if(fallback && key.isNotBlank()) cinemaClient.next(key,type,logo,quality) else throw it
                    }
                } else {
                    runCatching { cinemaClient.next(key,type,logo,quality) }.getOrElse {
                        if(source=="Mixed sources" && urls.isNotBlank()) catalogClient.next(urls,type,logo,key,cinemaClient,quality) else throw it
                    }
                }
            }
            post {
                if(attached) {
                    cinemaBusy=false
                    result.onSuccess {
                        previous=cinema; cinema=it; cinemaError=false
                        fadeStart=android.os.SystemClock.elapsedRealtime()
                    }
                    result.onFailure { cinemaError=true }
                    nextCinema=android.os.SystemClock.elapsedRealtime()+if(result.isSuccess) prefs.number("cinemaInterval",30)*1000L else 30000L
                    invalidate()
                }
            }
        }
    }
    private fun backdrop(canvas:Canvas, image:Bitmap, alpha:Int) {
        val w=width.toFloat(); val h=height.toFloat()
        val scale=maxOf(w/image.width,h/image.height)
        val iw=image.width*scale; val ih=image.height*scale
        paint.color=Color.WHITE; paint.alpha=alpha; paint.isFilterBitmap=true
        canvas.drawBitmap(image,null,RectF((w-iw)/2,(h-ih)/2,(w+iw)/2,(h+ih)/2),paint)
        paint.alpha=255
    }
    private fun drawCinema(canvas:Canvas) {
        val frame=cinema ?: return
        val progress=((android.os.SystemClock.elapsedRealtime()-fadeStart)/1200f).coerceIn(0f,1f)
        previous?.let { if(progress<1f) backdrop(canvas,it.image,255) }
        backdrop(canvas,frame.image,(progress*255).toInt())
        canvas.drawColor(Color.argb(prefs.number("cinemaDim",35).coerceIn(0,100)*255/100,0,0,0))
        if(progress<1f) postInvalidateOnAnimation() else previous=null
    }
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
            updateCinema()
            invalidate()
            postDelayed(this,1000L)
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); attached=true; post(tick) }
    override fun onDetachedFromWindow() { attached=false; removeCallbacks(tick); executor.shutdownNow(); cinemaExecutor.shutdownNow(); super.onDetachedFromWindow() }
    private fun widget(canvas: Canvas, lines: List<Pair<String,Float>>, pos: Int, scale: Float, opacity: Int, color: Int, drift: Boolean, stackHeight: Float = 0f, stackOffset: Float = 0f) {
        val w=width.toFloat(); val h=height.toFloat()
        val col=pos.coerceIn(0,8)%3; val row=pos.coerceIn(0,8)/3
        val sizes=lines.map { it.second*h*scale }
        val total=if(stackHeight>0f) stackHeight else sizes.sum()+h*.015f*(lines.size-1)
        val m=System.currentTimeMillis()/60000L
        val dx=if(drift) kotlin.math.sin(m.toDouble()).toFloat()*w*.008f else 0f
        val dy=if(drift) kotlin.math.cos(m.toDouble()).toFloat()*h*.008f else 0f
        val x=(when(col){0->w*.06f;1->w*.5f;else->w*.94f})+dx
        var y=(when(row){0->h*.07f;1->(h-total)/2;else->h*.93f-total})+dy+stackOffset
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
            if(prefs.flag("textShadow",true)) paint.setShadowLayer(h*.004f,0f,h*.002f,Color.BLACK)
            canvas.drawText(line.first,x,y-paint.descent(),paint)
            paint.clearShadowLayer()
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
        val cinemaMode=prefs.text("background","Midnight")=="Cinema"
        if(cinemaMode) drawCinema(canvas)
        val now=Date()
        val format=when(prefs.text("format","System")){"12-hour"->"h:mm a";"24-hour"->"HH:mm";else->if(DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"}
        val color=when(prefs.text("color","White")){"Amber"->Color.rgb(241,192,121);"Ice blue"->Color.rgb(170,211,245);else->Color.rgb(230,234,240)}
        val drift=prefs.flag("drift",true)
        if(cinemaMode && prefs.flag("cinemaInfo",true)) {
            val frame=cinema
            if(frame!=null) {
                val pos=prefs.number("cinemaPos",6)
                val logo=frame.logo
                val details=listOf(listOf(frame.year,frame.kind,frame.rating.takeIf{it.isNotBlank()}?.let{frame.ratingSource+" "+it}.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ") to .027f)
                if(logo!=null && prefs.flag("cinemaLogo",true)) {
                    val factor=prefs.number("logoSize",100)/100f; val maxW=w*.32f*factor; val maxH=h*.11f*factor
                    val scale=minOf(maxW/logo.width,maxH/logo.height)
                    val lw=logo.width*scale; val lh=logo.height*scale
                    val x=when(pos%3){0->w*.06f;1->(w-lw)/2;else->w*.94f-lw}
                    val y=when(pos/3){0->h*.07f;1->(h-lh)/2-h*.03f;else->h*.90f-lh}
                    paint.color=Color.WHITE; paint.alpha=255; paint.isFilterBitmap=true
                    canvas.drawBitmap(logo,null,RectF(x,y,x+lw,y+lh),paint)
                    paint.textSize=h*.027f; paint.color=color; paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL); paint.textAlign=when(pos%3){0->Paint.Align.LEFT;1->Paint.Align.CENTER;else->Paint.Align.RIGHT}
                    if(prefs.flag("textShadow",true)) paint.setShadowLayer(h*.004f,0f,h*.002f,Color.BLACK)
                    canvas.drawText(details[0].first,when(pos%3){0->w*.06f;1->w*.5f;else->w*.94f},y+lh+h*.032f,paint); paint.clearShadowLayer()
                } else widget(canvas,listOf(frame.title to .055f)+details,pos,1f,100,color,drift)
            } else widget(canvas,listOf((if(prefs.text("tmdb","").isBlank() && (prefs.text("cinemaSource","TMDB")=="TMDB" || prefs.text("catalogUrls","").isBlank())) "Configure Cinema source in SofaGlow" else if(cinemaError) "Cinema unavailable · retrying" else "Loading Cinema…") to .032f),6,1f,100,color,false)
        }
        val clockVisible=prefs.flag("clock",true)
        val weatherVisible=prefs.flag("weather",false) && prefs.text("city","").isNotBlank() && weather!=null
        val clockPos=prefs.number("clockPos",4)
        val weatherPos=prefs.number("weatherPos",8)
        val stacked=clockVisible && weatherVisible && clockPos==weatherPos
        val clockScale=prefs.number("clockSize",100)/100f
        val weatherScale=prefs.number("weatherSize",100)/100f
        val clockHeight=h*(.12f*clockScale+if(prefs.flag("date",true)) .035f*clockScale+.015f else 0f)
        val weatherHeight=h*(.102f*weatherScale+.015f)
        val stackGap=h*.035f
        val stackHeight=if(stacked) clockHeight+stackGap+weatherHeight else 0f
        if(clockVisible) {
            val lines=mutableListOf(SimpleDateFormat(format,Locale.getDefault()).format(now) to .12f)
            if(prefs.flag("date",true)) lines.add(SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(now) to .035f)
            widget(canvas,lines,clockPos,clockScale,prefs.number("clockOpacity",100),color,drift,stackHeight)
        }
        if(weatherVisible) {
            val current=weather
            val lines=if(current!=null) {
                val fahrenheit=prefs.text("units","Celsius")=="Fahrenheit"
                val t=if(fahrenheit) current.temp*9/5+32 else current.temp
                listOf(String.format(Locale.getDefault(),"%.0f°%s",if(kotlin.math.abs(t)<0.5) 0.0 else t,if(fahrenheit)"F" else "C") to .075f, (current.place+" · "+WeatherClient.description(current.code)) to .027f)
            } else listOf((if(prefs.text("city","").isBlank()) "Set weather city in SofaGlow" else if(failed) "Weather unavailable" else "Loading weather…") to .035f)
            widget(canvas,lines,weatherPos,weatherScale,prefs.number("weatherOpacity",100),color,drift,stackHeight,if(stacked) clockHeight+stackGap else 0f)
        }
    }
}
