package ca.threeholepunchmedia.sofaglow
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import java.util.Locale
object WeatherClient {
    data class Weather(val place: String, val temp: Double, val code: Int)
    private fun json(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpsURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        return try { c.inputStream.bufferedReader().use { JSONObject(it.readText()) } } finally { c.disconnect() }
    }
    fun fetch(city: String): Weather {
        val query = URLEncoder.encode(city.trim(), "UTF-8")
        val result = json("https://geocoding-api.open-meteo.com/v1/search?name=$query&count=1&language=en&format=json").getJSONArray("results").getJSONObject(0)
        val lat = result.getDouble("latitude")
        val lon = result.getDouble("longitude")
        val current = json("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code").getJSONObject("current")
        return Weather(result.getString("name"), current.getDouble("temperature_2m"), current.getInt("weather_code"))
    }
    fun description(code: Int): String = when(code) {
        0 -> "Clear"; 1,2 -> "Partly cloudy"; 3 -> "Overcast"; 45,48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"
        in 80..82 -> "Rain showers"; 85,86 -> "Snow showers"; in 95..99 -> "Thunderstorms"; else -> "Weather"
    }
}
