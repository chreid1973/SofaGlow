package ca.threeholepunchmedia.sofaglow
import android.content.Context
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import java.util.Locale

object RatingOptions {
    data class Provider(val key:String,val label:String,val badge:String,val color:Int,val enabled:Boolean)
    val providers=listOf(
        Provider("tomatoes","Rotten Tomatoes critics","RT",0xffb83b37.toInt(),false),
        Provider("popcorn","Rotten Tomatoes audience","AUD",0xffb76224.toInt(),false),
        Provider("metacritic","Metacritic","MC",0xff536eab.toInt(),true),
        Provider("imdb","IMDb","IMDb",0xff9a7516.toInt(),true),
        Provider("trakt","Trakt","TR",0xffa83949.toInt(),true),
        Provider("tmdb","TMDB","TM",0xff14778a.toInt(),true),
        Provider("letterboxd","Letterboxd","LB",0xff237b59.toInt(),true))
}
class RatingsClient(context:Context) {
    private val cache=context.getSharedPreferences("ratingCache",Context.MODE_PRIVATE)
    private var blockedUntil=0L
    private var lastKey=""
    private fun string(o:JSONObject,k:String)=o.optString(k,"").takeUnless{it=="null"}.orEmpty()
    private fun get(path:String,key:String):JSONObject? {
        val c=(URL("https://api.mdblist.com/"+path+"/?apikey="+URLEncoder.encode(key,"UTF-8")).openConnection() as HttpsURLConnection).apply{connectTimeout=3500;readTimeout=4500;instanceFollowRedirects=false}
        return try {
            if(c.responseCode!=200) {
                if(c.responseCode==429) blockedUntil=System.currentTimeMillis()+((c.getHeaderField("Retry-After")?.toLongOrNull() ?: 3600L).coerceIn(60,86400)*1000L)
                else if(c.responseCode==401 || c.responseCode==403) blockedUntil=System.currentTimeMillis()+3600000L
                null
            } else JSONObject(String(c.inputStream.use{it.readBytesLimited(512*1024)},Charsets.UTF_8))
        } finally{c.disconnect()}
    }
    fun enrich(frame:CinemaClient.Frame,key:String):CinemaClient.Frame {
        val scores=linkedMapOf<String,String>()
        val initial=frame.rating.toDoubleOrNull()
        if(initial!=null && initial in 0.0..10.0 && initial>0) scores[if(frame.ratingSource=="IMDb")"imdb" else "tmdb"]=String.format(Locale.US,"%.1f",initial)
        val id=frame.mediaId
        val provider=when{ id.matches(Regex("tt[0-9]+"))->"imdb";id.matches(Regex("tmdb:[0-9]+"))->"tmdb";else->""}
        if(key!=lastKey){lastKey=key;blockedUntil=0L}
        if(key.isBlank() || provider.isBlank())return frame.copy(scores=scores)
        val path="$provider/"+(if(frame.kind=="Movie")"movie" else "show")+"/"+id.removePrefix("tmdb:")
        val now=System.currentTimeMillis()
        val cached=runCatching{JSONObject(cache.getString(path,"") ?: "")}.getOrNull()
        val data=if(cached!=null && now-cached.optLong("at")<86400000L)cached.optJSONObject("data") else if(now<blockedUntil) null else runCatching{get(path,key)}.getOrNull()?.also {
            val editor=cache.edit()
            if(cache.all.size>=500)editor.clear()
            editor.putString(path,JSONObject().put("at",now).put("data",it).toString()).apply()
        }
        if(data==null)return frame.copy(scores=scores)
        val arr=data.optJSONArray("ratings")
        if(arr!=null)for(i in 0 until arr.length()){
            val r=arr.optJSONObject(i) ?: continue
            val source=when(val name=string(r,"source").lowercase(Locale.US)){
                "tomatoes","rtomatoes","rottentomatoes"->"tomatoes"
                "popcorn","rtaudience","audience"->"popcorn"
                "metacritic","imdb","trakt","tmdb","letterboxd"->name
                else->continue
            }
            val value=r.optDouble("value",Double.NaN)
            val normalized=r.optDouble("score",Double.NaN)
            val max=when(source){"imdb"->10.0;"letterboxd"->5.0;else->100.0}
            val n=if(value.isFinite() && value in 0.0..max) value else if(normalized.isFinite() && normalized in 0.0..100.0) normalized*max/100 else continue
            if(source=="imdb"||source=="letterboxd")scores[source]=String.format(Locale.US,"%.1f",n)
            else if(source=="tmdb")scores[source]=String.format(Locale.US,"%.1f",n/10)
            else scores[source]=String.format(Locale.US,"%.0f",n)+(if(source=="tomatoes"||source=="popcorn"||source=="trakt")"%" else "")
        }
        val runtime=data.optInt("runtime",0).takeIf{it>0}?.let{"${it/60}h ${it%60}m"}.orEmpty()
        val genres=genreNames(data.opt("genres")).ifBlank{genreNames(data.opt("genre"))}.ifBlank{frame.genres}
        return frame.copy(scores=scores,runtime=runtime.ifBlank{frame.runtime},genres=genres,certification=string(data,"certification").ifBlank{frame.certification})
    }
}

internal fun genreNames(raw:Any?):String {
    val values=when(raw){
        is org.json.JSONArray -> (0 until raw.length()).mapNotNull{i->when(val v=raw.opt(i)){is JSONObject->listOf("name","genre","title").map{v.optString(it,"")}.firstOrNull{it.isNotBlank() && it!="null"};is String->v;else->null}}
        is String -> raw.split(",", "|")
        else -> emptyList()
    }
    return values.map{it.trim()}.filter{it.isNotBlank() && it!="null" && it!="[]"}.distinct().take(3).joinToString(", ")
}
