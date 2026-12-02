package ca.threeholepunchmedia.sofaglow
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import java.util.Locale

class CinemaClient {
    data class Item(val id:Int,val kind:String,val title:String,val year:String,val rating:String,val backdrop:String)
    data class Frame(val image:Bitmap,val logo:Bitmap?,val title:String,val year:String,val kind:String,val rating:String,val ratingSource:String="TMDB",val mediaId:String="",val scores:Map<String,String> = emptyMap(),val runtime:String="",val genres:String="",val certification:String="")
    private val queue=java.util.ArrayDeque<Item>()
    private val seen=mutableSetOf<String>()
    private var signature=""
    private var page=1
    private fun connection(url:String):HttpsURLConnection=(URL(url).openConnection() as HttpsURLConnection).apply { connectTimeout=10000; readTimeout=15000 }
    private fun json(path:String,key:String):JSONObject {
        val v3=key.length==32 && key.all { it in "0123456789abcdefABCDEF" }
        val suffix=if(v3) (if(path.contains("?")) "&" else "?")+"api_key="+URLEncoder.encode(key,"UTF-8") else ""
        val c=connection("https://api.themoviedb.org/3/"+path+suffix)
        if(!v3) c.setRequestProperty("Authorization","Bearer "+key)
        c.setRequestProperty("Accept","application/json")
        return try { c.inputStream.bufferedReader().use{JSONObject(it.readText())} } finally { c.disconnect() }
    }
    private fun bitmap(path:String,size:String):Bitmap {
        require(path.startsWith("/") && !path.contains(".."))
        val c=connection("https://image.tmdb.org/t/p/"+size+path)
        return try { val bytes=c.inputStream.use{it.readBytesLimited()}; decodeArtwork(bytes) } finally { c.disconnect() }
    }
    private fun refill(key:String,type:String,feed:String) {
        val kinds=if(feed=="Upcoming") { if(type=="Series") emptyList() else listOf("movie") } else when(type){"Movies"->listOf("movie");"Series"->listOf("tv");else->listOf("movie","tv")}
        val list=mutableListOf<Item>()
        for(kind in kinds) {
            val path=when(feed){"Trending"->"trending/$kind/week";"Top rated"->"$kind/top_rated";"Upcoming"->"movie/upcoming";else->"$kind/popular"}
            val results=json("$path?language=en-US&page=$page",key).getJSONArray("results")
            for(i in 0 until results.length()) {
                val o=results.getJSONObject(i)
                if(o.optBoolean("adult",false) || o.isNull("backdrop_path")) continue
                val path=o.optString("backdrop_path","")
                if(!path.startsWith("/")) continue
                val id=o.getInt("id")
                if("$kind:$id" in seen) continue
                val title=o.optString(if(kind=="movie")"title" else "name")
                if(title.isBlank()) continue
                val year=o.optString(if(kind=="movie")"release_date" else "first_air_date").take(4)
                list.add(Item(id,kind,title,year,String.format(Locale.US,"%.1f",o.optDouble("vote_average",0.0)),path))
            }
        }
        page=page%10+1
        if(list.isEmpty()) { seen.clear(); return }
        list.shuffled().forEach{queue.add(it)}
    }
    fun enrich(key:String,kind:String,id:String,wantLogo:Boolean,quality:String):Frame {
        val media=if(kind=="movie") "movie" else "tv"
        val o=if(id.startsWith("tt")) {
            val result=json("find/$id?external_source=imdb_id",key).getJSONArray(if(media=="movie")"movie_results" else "tv_results")
            result.getJSONObject(0)
        } else json("$media/"+id.removePrefix("tmdb:"),key)
        val numeric=o.getInt("id")
        val path=o.getString("backdrop_path")
        val image=bitmap(path,quality)
        val logo=if(wantLogo) runCatching {
            val logos=json("$media/$numeric/images?include_image_language=en,null",key).getJSONArray("logos")
            val best=(0 until logos.length()).map{logos.getJSONObject(it)}.filter{it.optString("file_path").endsWith(".png",true)}.sortedByDescending{it.optString("iso_639_1")=="en"}.firstOrNull()
            best?.let{bitmap(it.getString("file_path"),"w500")}
        }.getOrNull() else null
        return Frame(image,logo,o.optString(if(media=="movie")"title" else "name"),o.optString(if(media=="movie")"release_date" else "first_air_date").take(4),if(media=="movie")"Movie" else "Series",String.format(Locale.US,"%.1f",o.optDouble("vote_average",0.0)),mediaId="tmdb:$numeric")
    }
    fun withGenres(frame:Frame,key:String):Frame {
        if(frame.genres.isNotBlank() || key.isBlank())return frame
        val media=if(frame.kind=="Movie")"movie" else "tv"
        val id=frame.mediaId
        return runCatching {
            val numeric=when {
                id.matches(Regex("tmdb:[0-9]+"))->id.removePrefix("tmdb:")
                id.matches(Regex("tt[0-9]+"))->json("find/$id?external_source=imdb_id",key).getJSONArray(if(media=="movie")"movie_results" else "tv_results").getJSONObject(0).getInt("id").toString()
                else->return frame
            }
            val detail=json("$media/$numeric?language=en-US",key)
            frame.copy(genres=genreNames(detail.opt("genres")))
        }.getOrDefault(frame)
    }
    fun regionalCertification(frame:Frame,key:String,region:String):Frame {
        if(region=="Provider default")return frame
        val blank=frame.copy(certification="")
        if(key.isBlank())return blank
        return runCatching {
            val media=if(frame.kind=="Movie")"movie" else "tv"
            val id=frame.mediaId
            val numeric=when {
                id.matches(Regex("tmdb:[0-9]+"))->id.removePrefix("tmdb:")
                id.matches(Regex("tt[0-9]+"))->json("find/$id?external_source=imdb_id",key).getJSONArray(if(media=="movie")"movie_results" else "tv_results").getJSONObject(0).getInt("id").toString()
                else->return blank
            }
            val endpoint=if(media=="movie")"release_dates" else "content_ratings"
            val data=json("$media/$numeric/$endpoint",key).getJSONArray("results")
            val match=(0 until data.length()).map{data.getJSONObject(it)}.firstOrNull{it.optString("iso_3166_1")==region} ?: return blank
            val cert=if(media=="movie"){
                val dates=match.getJSONArray("release_dates")
                (0 until dates.length()).map{dates.getJSONObject(it)}.sortedBy{if(it.optInt("type")==3)0 else 1}.map{it.optString("certification","").trim()}.firstOrNull{it.isNotBlank()}.orEmpty()
            }else match.optString("rating","")
            blank.copy(certification=cert)
        }.getOrDefault(blank)
    }
    fun next(key:String,type:String,wantLogo:Boolean,quality:String="w1280",feed:String="Popular"):Frame {
        val sig=key+":"+type+":"+feed
        if(sig!=signature){queue.clear();seen.clear();page=1;signature=sig}
        repeat(3) {
            if(queue.isEmpty()) refill(key,type,feed)
            if(queue.isNotEmpty()) {
                val item=queue.removeFirst()
                val image=bitmap(item.backdrop,quality)
                seen.add("${item.kind}:${item.id}")
                val logo=if(wantLogo) runCatching {
                    val logos=json("${item.kind}/${item.id}/images?include_image_language=en,null",key).getJSONArray("logos")
                    val candidates=(0 until logos.length()).map{logos.getJSONObject(it)}.filter{it.optString("file_path").endsWith(".png",true)}
                    val best=candidates.sortedWith(compareByDescending<JSONObject>{it.optString("iso_639_1")=="en"}.thenByDescending{it.optDouble("vote_average")}).firstOrNull()
                    best?.let{bitmap(it.getString("file_path"),"w500")}
                }.getOrNull() else null
                return Frame(image,logo,item.title,item.year,if(item.kind=="movie")"Movie" else "Series",item.rating,mediaId="tmdb:"+item.id)
            }
        }
        error("No available backdrops")
    }
}
