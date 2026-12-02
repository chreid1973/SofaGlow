package ca.threeholepunchmedia.sofaglow
import java.util.Locale

object DiscoveryOptions {
    val feeds=listOf("Popular","Trending","Top rated","Upcoming")
    val regions=listOf("Provider default","CA","US","GB","AU")
    val genres=listOf("Action","Adventure","Animation","Comedy","Crime","Documentary","Drama","Family","Fantasy","History","Horror","Music","Mystery","Romance","Science Fiction","Thriller","War","Western")
    val years=listOf("Any","1950","1960","1970","1980","1990","2000","2010","2015","2020","2023","2024","2025","2026","2027","2030")
    val scores=listOf("Any","5","6","7","8","9")
    fun passes(f:CinemaClient.Frame,p:GlowPrefs):Boolean {
        val min=p.text("minYear","Any").toIntOrNull()
        val max=p.text("maxYear","Any").toIntOrNull()
        val year=Regex("[0-9]{4}").find(f.year)?.value?.toIntOrNull()
        if(min!=null && (year==null || year<min))return false
        if(max!=null && (year==null || year>max))return false
        val rating=p.text("minRating","Any").toDoubleOrNull()
        val score=f.scores["tmdb"]?.toDoubleOrNull() ?: f.rating.takeIf{f.ratingSource=="TMDB"}?.toDoubleOrNull()
        if(rating!=null && (score==null || score<rating))return false
        val actual=f.genres.split(",").map{it.trim().lowercase(Locale.US)}.toSet()
        val include=genres.filter{p.flag("include_"+it,false)}
        val exclude=genres.filter{p.flag("exclude_"+it,false)}
        if(include.isNotEmpty() && include.none{it.lowercase(Locale.US) in actual})return false
        if(exclude.isNotEmpty() && (f.genres.isBlank() || exclude.any{it.lowercase(Locale.US) in actual}))return false
        if(p.flag("familyMode",false)) {
            // Deliberately conservative: unknown or unrecognized classifications never pass.
            val cert=f.certification.uppercase(Locale.US).trim()
            val region=p.text("certRegion","Provider default")
            val safe=when(region){
                "CA"->if(f.kind=="Movie")setOf("G","PG") else setOf("C","C8","G","PG")
                "US"->if(f.kind=="Movie")setOf("G","PG") else setOf("TV-Y","TV-Y7","TV-Y7-FV","TV-G","TV-PG")
                "GB"->setOf("U","PG")
                "AU"->setOf("G","PG")
                else->emptySet()
            }
            if(cert !in safe)return false
        }
        return true
    }
    fun needsGenres(p:GlowPrefs)=p.flag("metaGenres",false)||genres.any{p.flag("include_"+it,false)||p.flag("exclude_"+it,false)}
}
