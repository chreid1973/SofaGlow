package ca.threeholepunchmedia.sofaglow

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MobileSetupServer(private val context:Context,address:Inet4Address,
    private val confirm:(JSONObject,(Boolean)->Unit)->Unit) {
    private val socket=ServerSocket().apply{bind(InetSocketAddress(address,0))}
    private val token=ByteArray(24).also{SecureRandom().nextBytes(it)}.joinToString(""){"%02x".format(it.toInt() and 255)}
    private val origin="http://"+address.hostAddress+":"+socket.localPort
    val url="$origin/$token/"
    private val deadline=SystemClock.elapsedRealtime()+600000
    @Volatile private var closed=false
    val isActive get()=!closed && SystemClock.elapsedRealtime()<deadline
    private val worker=Executors.newSingleThreadExecutor()
    private val acceptor=Executors.newSingleThreadExecutor()
    @Volatile private var client:Socket?=null
    private val busy=AtomicBoolean(false)
    private val prefs=GlowPrefs(context)
    private data class Field(val key:String,val label:String,val default:Any,val choices:List<Any> = emptyList(),val secret:Boolean=false)
    private val pos=listOf("Top left","Top center","Top right","Middle left","Center","Middle right","Bottom left","Bottom center","Bottom right")
    private val sizes=listOf(50,75,100,125,150)
    private val opacity=listOf(25,50,75,100)
    private val fields=listOf(
        Field("background","Background","Midnight",listOf("Midnight","Pure black","Warm amber","Forest","Cinema")),
        Field("color","Widget color","White",listOf("White","Amber","Ice blue")),
        Field("drift","Pixel shifting",true),Field("textShadow","Text shadows",true),
        Field("clock","Show clock",true),Field("date","Show date",true),Field("format","Time format","System",listOf("System","12-hour","24-hour")),
        Field("clockPos","Clock position",4,(0..8).toList()),Field("clockSize","Clock size",100,sizes),Field("clockOpacity","Clock opacity",100,opacity),
        Field("weather","Show weather",false),Field("city","Weather city",""),Field("units","Temperature units","Celsius",listOf("Celsius","Fahrenheit")),
        Field("weatherPos","Weather position",8,(0..8).toList()),Field("weatherSize","Weather size",100,sizes),Field("weatherOpacity","Weather opacity",100,opacity),
        Field("cinemaDim","Backdrop dimming",35,listOf(0,15,25,35,50,65,80)),Field("cinemaType","Content","Mixed",listOf("Mixed","Movies","Series")),
        Field("cinemaInterval","Rotation seconds",30,listOf(15,30,60,120,300)),Field("cinemaInfo","Show metadata",true),Field("cinemaLogo","Official title logos",true),
        Field("cinemaPos","Movie information position",6,(0..8).toList()),Field("logoSize","Logo size",100,sizes),
        Field("imageQuality","Backdrop quality","1280 wide",listOf("1280 wide","Original (downsampled)")),
        Field("cinemaSource","Cinema source","TMDB",listOf("TMDB","Personal catalogs","Mixed sources")),
        Field("catalogFallback","TMDB fallback",true),Field("tmdb","TMDB credential","",secret=true),Field("catalogUrls","Catalog manifests (one per line)","",secret=true),Field("mdbkey","MDBList API key","",secret=true),Field("showRatings","Show ratings",true)) + RatingOptions.providers.map{Field("rating_"+it.key,it.label,it.enabled)} + listOf(Field("ratingsSize","Ratings size",100,sizes),Field("ratingsOpacity","Ratings opacity",100,opacity),Field("metaRuntime","Runtime",false),Field("metaGenres","Genres",false),Field("metaCert","Age classification",false),Field("certRegion","Classification region","Provider default",DiscoveryOptions.regions),Field("discoveryFeed","TMDB discovery","Popular",DiscoveryOptions.feeds),Field("minYear","Earliest release year","Any",DiscoveryOptions.years),Field("maxYear","Latest release year","Any",DiscoveryOptions.years),Field("minRating","Minimum TMDB rating","Any",DiscoveryOptions.scores),Field("familyMode","Family-friendly mode",false),Field("catalogSelection","Catalog IDs (one per line; blank = all)","")) + DiscoveryOptions.genres.map{Field("include_"+it,"Include "+it,false)} + DiscoveryOptions.genres.map{Field("exclude_"+it,"Exclude "+it,false)}
    private val visualFields=listOf(Field("adaptiveGradient","Adaptive widget gradients (Cinema)",false),Field("gradientStrength","Gradient strength",50,opacity),Field("weatherIcon","Weather icon",true),Field("weatherAnimation","Animate weather icon",false),Field("cinemaMotion","Slow cinematic zoom",false),Field("metadataSize","Metadata text size",100,sizes))
    private val allFields get()=fields+visualFields
    fun start(){acceptor.execute{
        try {
            socket.soTimeout=1000
            while(isActive){
                val s=try{socket.accept()}catch(e:java.net.SocketTimeoutException){continue}
                if(!s.inetAddress.isSiteLocalAddress || !busy.compareAndSet(false,true)){s.close();continue}
                client=s
                worker.execute{try{s.use{handle(it)}}catch(_:Exception){}finally{client=null;busy.set(false)}}
            }
        }catch(_:Exception){}finally{close()}
    }}
    fun close(){closed=true;runCatching{socket.close()};runCatching{client?.close()};acceptor.shutdownNow();worker.shutdownNow()}
    private fun esc(s:String)=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;")
    private fun value(f:Field):Any=when(val d=f.default){is Boolean->prefs.flag(f.key,d);is Int->prefs.number(f.key,d);else->prefs.text(f.key,d.toString())}
    private fun html():String {
        val out=StringBuilder("""<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="no-referrer"><title>SofaGlow setup</title><style>body{font:16px system-ui;background:#0c111b;color:#eef4ff;margin:auto;padding:20px;max-width:720px}h1{margin-bottom:4px}label{display:block;margin:12px 0}input:not([type=checkbox]),select,textarea{display:block;box-sizing:border-box;width:100%;padding:12px;margin-top:5px;background:#1d2633;color:white;border:1px solid #506078;border-radius:8px;font:inherit}input[type=checkbox]{width:20px;height:20px;vertical-align:middle;margin-right:8px}button{background:#14538c;color:white;border:1px solid #87d2ff;padding:14px;border-radius:8px;width:100%;font:inherit}fieldset{border:1px solid #344256;border-radius:10px;margin:16px 0;padding:14px}small{color:#a8b9ce}details{margin:14px 0;border:1px solid #344256;border-radius:10px;padding:12px}summary{cursor:pointer;font-weight:600;padding:8px}details fieldset{border:0;margin:0;padding:0}</style></head><body><h1>SofaGlow</h1><small>Temporary local setup. Trusted network only; HTTP is unencrypted. Existing credentials are never returned to this page.</small><form id="form">""")
        for((i,f) in allFields.withIndex()){
            val group=when { f.key=="adaptiveGradient"->"Visual effects"; f.key=="discoveryFeed"->"Discovery"; f.key=="include_Action"->"Include genres (any selected)";f.key=="exclude_Action"->"Exclude genres";else->when(i){0->"Appearance";4->"Clock";10->"Weather";16->"Cinema";24->"Catalogs";26->"Connections";29->"Ratings & Metadata";else->null}}
            if(group!=null){if(i>0)out.append("</fieldset></details>");out.append("<details"+(if(i==0)" open" else "")+"><summary>"+group+"</summary><fieldset>")}
            val v=if(f.secret) "" else value(f)
            out.append("<label>")
            when {
                f.default is Boolean -> out.append("<input type=checkbox name='"+f.key+"' "+(if(v==true)"checked" else "")+">"+esc(f.label))
                f.choices.isNotEmpty()->{
                    out.append(esc(f.label)+"<select name='"+f.key+"'>")
                    for(c in f.choices){val caption=if(f.key.endsWith("Pos"))pos[c as Int]else c.toString();out.append("<option value='"+esc(c.toString())+"' "+(if(c==v)"selected" else "")+">"+esc(caption)+"</option>")}
                    out.append("</select>")
                }
                f.key=="catalogSelection"->out.append(esc(f.label)+"<textarea name='catalogSelection' rows='3'>"+esc(v.toString())+"</textarea>")
                f.key=="catalogUrls"->out.append(esc(f.label)+"<textarea name='catalogUrls' rows='4' autocomplete='off' placeholder='Leave blank to keep existing'></textarea>")
                else->out.append(esc(f.label)+"<input name='"+f.key+"' type='"+(if(f.secret)"password" else "text")+"' autocomplete='off' value='"+esc(v.toString())+"' placeholder='"+(if(f.secret)"Leave blank to keep existing" else "")+"'>")
            }
            out.append("</label>")
        }
        out.append("""</fieldset></details><button>Save settings</button></form><p id="status" role="status"></p><script nonce="PAIRNONCE">
const form=document.getElementById('form'), status=document.getElementById('status');
form.onsubmit=async e=>{e.preventDefault();const data={};for(const el of form.elements){if(!el.name)continue;if((el.name==='tmdb'||el.name==='catalogUrls'||el.name==='mdbkey')&&!el.value.trim())continue;data[el.name]=el.type==='checkbox'?el.checked:el.value;}const b=form.querySelector('button');b.disabled=true;status.textContent='Confirm the request on your TV…';try{const r=await fetch('save',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});status.textContent=await r.text();}catch(e){status.textContent='Connection ended or request timed out.';}finally{b.disabled=false;}};
</script></body></html>""".replace("PAIRNONCE",token))
        return out.toString()
    }
    private fun handle(s:Socket){
        s.soTimeout=5000
        val input=s.getInputStream()
        fun line():String {val b=java.io.ByteArrayOutputStream();while(b.size()<8192){val c=input.read();if(c<0)error("EOF");if(c==10)return b.toString("UTF-8").trimEnd('\r');b.write(c)};error("Header too long")}
        val req=line().split(" ")
        val headers=mutableMapOf<String,String>()
        for(i in 0 until 64){val l=line();if(l.isEmpty())break;val colon=l.indexOf(':');if(colon>0)headers[l.substring(0,colon).lowercase()]=l.substring(colon+1).trim()}
        fun reply(code:String,body:String,type:String="text/plain"){
            val bytes=body.toByteArray(Charsets.UTF_8)
            val header="HTTP/1.1 $code\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: "+bytes.size+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-$token'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'\r\n\r\n"
            s.getOutputStream().apply{write(header.toByteArray());write(bytes);flush()}
        }
        if(!isActive || req.size!=3 || headers["host"]!=origin.removePrefix("http://")){reply("403 Forbidden","Session unavailable");return}
        if(req[0]=="GET" && req[1]=="/$token/"){reply("200 OK",html(),"text/html");return}
        if(req[0]!="POST" || req[1]!="/$token/save" || headers["origin"]!=origin || headers["content-type"]?.substringBefore(';')!="application/json"){reply("403 Forbidden","Request denied");return}
        val n=headers["content-length"]?.toIntOrNull() ?: -1
        if(n !in 1..32768){reply("400 Bad Request","Invalid request");return}
        val bytes=ByteArray(n);java.io.DataInputStream(input).readFully(bytes)
        val proposed=JSONObject(String(bytes,Charsets.UTF_8))
        val changes=JSONObject()
        for(f in allFields){
            if(!proposed.has(f.key))continue
            val raw=proposed.get(f.key)
            val v:Any=when(f.default){
                is Boolean->raw as? Boolean ?: error("Invalid boolean")
                is Int->raw.toString().toIntOrNull() ?: error("Invalid number")
                else->(raw as? String ?: error("Invalid string")).trim()
            }
            if(f.choices.isNotEmpty() && v !in f.choices){reply("400 Bad Request","Invalid selection");return}
            if(v is String && v.length>(if(f.key=="catalogUrls")24000 else 4096)){reply("400 Bad Request","Value too long");return}
            if(f.key=="catalogUrls" && (v as String).lines().filter{it.isNotBlank()}.any{!it.startsWith("https://") && !it.startsWith("stremio://")}){reply("400 Bad Request","Manifest URLs must use HTTPS or stremio://");return}
            if(v!=value(f))changes.put(f.key,v)
        }
        if(changes.length()==0){reply("200 OK","No changes needed.");return}
        val approved=AtomicBoolean(false);val latch=CountDownLatch(1)
        confirm(changes){yes->approved.set(yes);latch.countDown()}
        if(!latch.await(90,TimeUnit.SECONDS)||!approved.get()||!isActive){reply("403 Forbidden","Changes not applied.");return}
        for(k in changes.keys()){when(val v=changes.get(k)){is Boolean->prefs.put(k,v);is Int->prefs.put(k,v);is String->prefs.put(k,v)}}
        reply("200 OK","Settings saved. Close pairing on your TV when finished.")
    }
}
