package ca.threeholepunchmedia.sofaglow
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.URL
import java.net.URI
import android.net.Uri
import javax.net.ssl.HttpsURLConnection
import java.io.InputStream
import java.io.ByteArrayOutputStream

internal fun InputStream.readBytesLimited(limit:Int=24*1024*1024):ByteArray {
    val out=ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true){val n=read(buffer);if(n<0)break;require(out.size()+n<=limit){"Response too large"};out.write(buffer,0,n)}
    return out.toByteArray()
}
internal fun decodeArtwork(bytes:ByteArray):Bitmap {
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outWidth>0 && bounds.outHeight>0)
    var sample=1
    while(bounds.outWidth/sample>2560 || bounds.outHeight/sample>1440) sample*=2
    return BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample}) ?: error("Invalid artwork")
}
class CatalogClient {
    private data class Entry(val base:String,val meta:JSONObject,val kind:String)
    private val queue=java.util.ArrayDeque<Entry>()
    private var signature=""
    private var lastLoad=0L
    private fun bytes(url:String,limit:Int):ByteArray {
        val u=URL(url)
        require(u.protocol=="https" && u.userInfo==null)
        val c=(u.openConnection() as HttpsURLConnection).apply{connectTimeout=7000;readTimeout=10000;instanceFollowRedirects=false}
        return try{c.inputStream.use{it.readBytesLimited(limit)}}finally{c.disconnect()}
    }
    private fun json(url:String)=JSONObject(String(bytes(url,4*1024*1024),Charsets.UTF_8))
    private fun artwork(url:String)=decodeArtwork(bytes(url,24*1024*1024))
    private fun value(o:JSONObject,k:String)=o.optString(k,"").takeUnless{it=="null"}.orEmpty()
    private fun refill(raw:String,type:String,selection:String) {
        val items=linkedMapOf<String,Entry>()
        for(input in raw.lines().map{it.trim()}.filter{it.isNotBlank()}.distinct().take(8)) {
            runCatching {
                val url=input.replaceFirst("stremio://","https://")
                val uri=URI(url)
                require(uri.scheme=="https" && uri.path.endsWith("/manifest.json") && uri.rawQuery==null && uri.rawFragment==null)
                val base=url.removeSuffix("/manifest.json")
                val catalogs=json(url).getJSONArray("catalogs")
                for(i in 0 until minOf(catalogs.length(),24)) {
                    val c=catalogs.getJSONObject(i)
                    val kind=c.optString("type")
                    if(kind !in listOf("movie","series") || (type=="Movies" && kind!="movie") || (type=="Series" && kind!="series")) continue
                    val extras=c.optJSONArray("extra")
                    if(extras!=null && (0 until extras.length()).any{extras.getJSONObject(it).optBoolean("isRequired",false)}) continue
                    val id=c.getString("id")
                    val allowed=selection.lines().map{it.trim()}.filter{it.isNotBlank()}
                    if(allowed.isNotEmpty() && id !in allowed && "$kind:$id" !in allowed)continue
                    runCatching {
                        val metas=json("$base/catalog/${Uri.encode(kind)}/${Uri.encode(id)}.json").getJSONArray("metas")
                        for(j in 0 until minOf(metas.length(),150)) {
                            val m=metas.getJSONObject(j)
                            val mid=value(m,"id")
                            if(mid.isNotBlank())items.putIfAbsent("$kind:$mid",Entry(base,m,kind))
                        }
                    }
                }
            }
        }
        items.values.shuffled().forEach{queue.add(it)}
        lastLoad=android.os.SystemClock.elapsedRealtime()
    }
    fun next(raw:String,type:String,wantLogo:Boolean,key:String,tmdb:CinemaClient,quality:String,selection:String=""):CinemaClient.Frame {
        val sig=raw+":"+type+":"+selection
        if(sig!=signature || android.os.SystemClock.elapsedRealtime()-lastLoad>900000L){queue.clear();signature=sig}
        if(queue.isEmpty())refill(raw,type,selection)
        repeat(minOf(queue.size,12)) {
            val entry=queue.removeFirst()
            val m=entry.meta
            val id=value(m,"id")
            val result=runCatching {
                var full=m
                if(value(m,"background").isBlank()) full=runCatching{json("${entry.base}/meta/${Uri.encode(entry.kind)}/${Uri.encode(id)}.json").getJSONObject("meta")}.getOrDefault(m)
                fun field(k:String)=value(full,k).ifBlank{value(m,k)}
                val bg=field("background")
                if(bg.startsWith("https://")) {
                    val image=artwork(bg)
                    val logo=if(wantLogo && field("logo").startsWith("https://"))runCatching{artwork(field("logo"))}.getOrNull() else null
                    CinemaClient.Frame(image,logo,field("name").ifBlank{id},field("releaseInfo").ifBlank{field("year")},if(entry.kind=="movie")"Movie" else "Series",field("imdbRating"),"IMDb",mediaId=id,genres=genreNames(full.opt("genres")).ifBlank{genreNames(m.opt("genres"))}.ifBlank{genreNames(full.opt("genre"))})
                } else {
                    require(key.isNotBlank() && (id.matches(Regex("tt[0-9]+")) || id.matches(Regex("tmdb:[0-9]+"))))
                    tmdb.enrich(key,entry.kind,id,wantLogo,quality)
                }
            }
            if(result.isSuccess)return result.getOrThrow()
        }
        error("No usable catalog artwork")
    }
}
