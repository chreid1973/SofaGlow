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
    private val ratingsClient = RatingsClient(context)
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
        val feed=prefs.text("discoveryFeed","Popular")
        val selection=prefs.text("catalogSelection","")
        val quality=if(prefs.text("imageQuality","1280 wide")=="1280 wide") "w1280" else "original"
        val catalogTurn=source=="Personal catalogs" || (source=="Mixed sources" && (key.isBlank() || alternate))
        alternate=!alternate
        cinemaExecutor.execute {
            val enriched=runCatching {
                var accepted:CinemaClient.Frame?=null
                for(attempt in 0 until 5) {
                val result=runCatching {
                if(catalogTurn) {
                    runCatching { catalogClient.next(urls,type,logo,key,cinemaClient,quality,selection) }.getOrElse {
                        if(fallback && key.isNotBlank()) cinemaClient.next(key,type,logo,quality,feed) else throw it
                    }
                } else {
                    runCatching { cinemaClient.next(key,type,logo,quality,feed) }.getOrElse {
                        if(source=="Mixed sources" && urls.isNotBlank()) catalogClient.next(urls,type,logo,key,cinemaClient,quality,selection) else throw it
                    }
                }
            }
            val candidate=result.getOrThrow().let { frame ->
                val needsMetadata=prefs.flag("showRatings",true)||DiscoveryOptions.needsGenres(prefs)||prefs.flag("metaRuntime",false)||prefs.flag("metaCert",false)
                val rated=runCatching{ratingsClient.enrich(frame,if(needsMetadata) prefs.text("mdbkey","").trim() else "")}.getOrDefault(frame)
                val withGenres=if(DiscoveryOptions.needsGenres(prefs)) cinemaClient.withGenres(rated,key) else rated
                if(prefs.flag("metaCert",false)||prefs.flag("familyMode",false)) cinemaClient.regionalCertification(withGenres,key,prefs.text("certRegion","Provider default")) else withGenres
            }
                if(DiscoveryOptions.passes(candidate,prefs)){accepted=candidate;break}
                }
                accepted ?: error("No matching content")
            }
            post {
                if(attached) {
                    cinemaBusy=false
                    enriched.onSuccess {
                        previous=cinema; cinema=it; cinemaError=false
                        fadeStart=android.os.SystemClock.elapsedRealtime()
                    }
                    enriched.onFailure { cinemaError=true }
                    nextCinema=android.os.SystemClock.elapsedRealtime()+if(enriched.isSuccess) prefs.number("cinemaInterval",30)*1000L else 30000L
                    invalidate()
                }
            }
        }
    }
    private fun backdrop(canvas:Canvas, image:Bitmap, alpha:Int) {
        val w=width.toFloat(); val h=height.toFloat()
        val motion=prefs.flag("cinemaMotion",false)
        val phase=((android.os.SystemClock.elapsedRealtime()-fadeStart).coerceAtLeast(0L)/(prefs.number("cinemaInterval",30).coerceAtLeast(15)*1000f)).coerceIn(0f,1f)
        val zoom=if(motion)1.025f+phase*.055f else 1f
        val scale=maxOf(w/image.width,h/image.height)*zoom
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
        if(progress<1f) postInvalidateOnAnimation() else { previous=null; if(prefs.flag("cinemaMotion",false)) postInvalidateDelayed(50L) }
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
    private fun drawMovieInfo(canvas:Canvas,frame:CinemaClient.Frame,color:Int,stackHeight:Float=0f,stackOffset:Float=0f,measureOnly:Boolean=false):Float {
        val w=width.toFloat(); val h=height.toFloat()
        val pos=prefs.number("cinemaPos",6).coerceIn(0,8)
        val col=pos%3; val row=pos/3
        val logo=frame.logo?.takeIf{prefs.flag("cinemaLogo",true)}
        val factor=prefs.number("logoSize",100)/100f
        val ls=logo?.let{minOf(w*.32f*factor/it.width,h*.11f*factor/it.height)} ?: 0f
        val lw=logo?.width?.times(ls) ?: 0f
        val lh=logo?.height?.times(ls) ?: h*.065f
        val details=listOf(frame.year,frame.kind,frame.runtime.takeIf{prefs.flag("metaRuntime",false)}.orEmpty(),frame.genres.split(", ").take(3).joinToString(", ").takeIf{prefs.flag("metaGenres",false)}.orEmpty(),frame.certification.takeIf{prefs.flag("metaCert",false)}.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")
        val entries=if(prefs.flag("showRatings",true)) RatingOptions.providers.mapNotNull{p->frame.scores[p.key]?.takeIf{prefs.flag("rating_"+p.key,p.enabled)}?.let{p to it}} else emptyList()
        val size=h*.027f*prefs.number("ratingsSize",100)/100f
        val gap=h*.012f
        val maxW=if(col==1)w*.86f else w*.43f
        paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        paint.textSize=size*.68f
        val badgeWidths=entries.map{maxOf(size,paint.measureText(it.first.badge)+size*.48f)}
        paint.textSize=size
        val widths=entries.mapIndexed{i,e->badgeWidths[i]+size*.25f+paint.measureText(e.second)+size*.55f}
        val scale=if(widths.sum()>maxW) maxW/widths.sum() else 1f
        val stripH=if(entries.isEmpty())0f else size*scale*1.35f+gap
        val metaScale=prefs.number("metadataSize",100).coerceIn(50,150)/100f
        val metaH=h*.035f*metaScale
        val total=lh+gap+metaH+stripH
        if(measureOnly)return total
        val anchor=when(col){0->w*.06f;1->w*.5f;else->w*.94f}
        fun left(width:Float)=when(col){0->anchor;1->anchor-width/2;else->anchor-width}
        val group=if(stackHeight>0f)stackHeight else total
        var y=(when(row){0->h*.07f;1->(h-group)/2;else->h*.93f-group})+stackOffset
        paint.alpha=255;paint.color=Color.WHITE
        if(logo!=null){paint.isFilterBitmap=true;canvas.drawBitmap(logo,null,RectF(left(lw),y,left(lw)+lw,y+lh),paint)}
        else {
            paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);paint.textSize=h*.055f
            if(paint.measureText(frame.title)>maxW)paint.textSize*=maxW/paint.measureText(frame.title)
            paint.textAlign=Paint.Align.LEFT;canvas.drawText(frame.title,left(paint.measureText(frame.title)),y+lh-paint.descent(),paint)
        }
        y+=lh+gap
        paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL);paint.textSize=h*.027f*metaScale;paint.color=color;paint.textAlign=Paint.Align.LEFT
        if(paint.measureText(details)>maxW)paint.textSize*=maxW/paint.measureText(details)
        if(prefs.flag("textShadow",true))paint.setShadowLayer(h*.004f,0f,h*.002f,Color.BLACK)
        canvas.drawText(details,left(paint.measureText(details)),y-paint.ascent(),paint);paint.clearShadowLayer()
        y+=metaH+gap
        var x=left(widths.sum()*scale)
        val alpha=prefs.number("ratingsOpacity",100).coerceIn(25,100)*255/100
        for((i,e) in entries.withIndex()){
            val bw=badgeWidths[i]*scale;val bh=size*scale
            paint.color=e.first.color;paint.alpha=alpha
            canvas.drawRoundRect(RectF(x,y,x+bw,y+bh),bh*.18f,bh*.18f,paint)
            paint.color=Color.WHITE;paint.alpha=alpha;paint.textAlign=Paint.Align.CENTER;paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);paint.textSize=bh*.68f
            canvas.drawText(e.first.badge,x+bw/2,y+bh/2-(paint.ascent()+paint.descent())/2,paint)
            paint.textAlign=Paint.Align.LEFT;paint.textSize=bh;paint.typeface=Typeface.create("sans-serif-light",Typeface.NORMAL);paint.color=color;paint.alpha=alpha
            canvas.drawText(e.second,x+bw+bh*.25f,y+bh/2-(paint.ascent()+paint.descent())/2,paint)
            x+=widths[i]*scale
        }
        paint.alpha=255
        return total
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
        val frame=cinema?.takeIf{cinemaMode && prefs.flag("cinemaInfo",true)}
        val current=weather?.takeIf{prefs.flag("weather",false) && prefs.text("city","").isNotBlank()}
        val clockVisible=prefs.flag("clock",true)
        val clockPos=prefs.number("clockPos",4).coerceIn(0,8)
        val weatherPos=prefs.number("weatherPos",8).coerceIn(0,8)
        val moviePos=prefs.number("cinemaPos",6).coerceIn(0,8)
        val clockScale=prefs.number("clockSize",100)/100f
        val weatherScale=prefs.number("weatherSize",100)/100f
        val clockLines=mutableListOf(SimpleDateFormat(format,Locale.getDefault()).format(now) to .12f)
        if(prefs.flag("date",true))clockLines.add(SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(now) to .035f)
        val weatherLines=current?.let {
            val fahrenheit=prefs.text("units","Celsius")=="Fahrenheit"
            val t=if(fahrenheit)it.temp*9/5+32 else it.temp
            listOf(String.format(Locale.getDefault(),"%.0f°%s",if(kotlin.math.abs(t)<.5)0.0 else t,if(fahrenheit)"F" else "C") to .075f,(it.place+" · "+WeatherClient.description(it.code)) to .027f)
        }
        fun heightOf(lines:List<Pair<String,Float>>,scale:Float)=h*(lines.sumOf{it.second.toDouble()}.toFloat()*scale+.015f*(lines.size-1))
        val iconEnabled=current!=null && prefs.flag("weatherIcon",true)
        val iconH=if(iconEnabled)h*.065f*weatherScale else 0f
        val heights=floatArrayOf(if(clockVisible)heightOf(clockLines,clockScale) else 0f,if(weatherLines!=null)heightOf(weatherLines,weatherScale)+iconH else 0f,if(frame!=null)drawMovieInfo(canvas,frame,color,measureOnly=true) else 0f)
        val positions=intArrayOf(clockPos,weatherPos,moviePos)
        val gap=h*.025f
        for(pos in 0..8){
            val members=(0..2).filter{positions[it]==pos && heights[it]>0f}
            if(members.isEmpty())continue
            val total=members.sumOf{heights[it].toDouble()}.toFloat()+gap*(members.size-1)
            val top=when(pos/3){0->h*.07f;1->(h-total)/2;else->h*.93f-total}
            val scale=minOf(1f,h*.84f/total)
            val anchor=when(pos%3){0->w*.06f;1->w*.5f;else->w*.94f}
            if(cinemaMode && prefs.flag("adaptiveGradient",false)){
                val strength=prefs.number("gradientStrength",50).coerceIn(0,100)*190/100
                val cx=when(pos%3){0->w*.12f;1->w*.5f;else->w*.88f}
                paint.color=Color.WHITE;paint.alpha=255
                paint.shader=RadialGradient(cx,top+total/2,maxOf(w*.29f,total*.8f),intArrayOf(Color.argb(strength,0,0,0),Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
                canvas.drawRect(0f,0f,w,h,paint);paint.shader=null
            }
            canvas.save()
            if(scale<1f)canvas.scale(scale,scale,anchor,when(pos/3){0->h*.07f;1->h*.5f;else->h*.93f})
            var offset=0f
            for(i in members){
                when(i){
                    0->widget(canvas,clockLines,pos,clockScale,prefs.number("clockOpacity",100),color,drift,total,offset)
                    1->{
                        if(iconEnabled && current!=null){
                            val minute=System.currentTimeMillis()/60000L
                            val dx=if(drift)kotlin.math.sin(minute.toDouble()).toFloat()*w*.008f else 0f
                            val dy=if(drift)kotlin.math.cos(minute.toDouble()).toFloat()*h*.008f else 0f
                            val iconSize=iconH*.85f
                            val x=when(pos%3){0->anchor;1->anchor-iconSize/2;else->anchor-iconSize}+dx
                            WeatherGlyph.draw(canvas,x,top+offset+dy,iconSize,current.code,prefs.number("weatherOpacity",100),prefs.flag("weatherAnimation",false))
                            if(prefs.flag("weatherAnimation",false))postInvalidateDelayed(80L)
                        }
                        widget(canvas,weatherLines!!,pos,weatherScale,prefs.number("weatherOpacity",100),color,drift,total,offset+iconH)
                    }
                    2->if(frame!=null)drawMovieInfo(canvas,frame,color,total,offset)
                }
                offset+=heights[i]+gap
            }
            canvas.restore()
        }
        if(cinemaMode && prefs.flag("cinemaInfo",true) && frame==null)widget(canvas,listOf((if(cinemaError)"No matching content · retrying" else "Loading Cinema…") to .032f),6,1f,100,color,false)

    }
}
