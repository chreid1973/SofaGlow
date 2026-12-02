package ca.threeholepunchmedia.sofaglow
import android.content.Context
class GlowPrefs(context: Context) {
    private val p = context.getSharedPreferences("glow", Context.MODE_PRIVATE)
    fun text(key: String, fallback: String) = p.getString(key, fallback) ?: fallback
    fun number(key: String, fallback: Int) = p.getInt(key, fallback)
    fun flag(key: String, fallback: Boolean) = p.getBoolean(key, fallback)
    fun put(key: String, value: String) { p.edit().putString(key,value).apply() }
    fun put(key: String, value: Int) { p.edit().putInt(key,value).apply() }
    fun put(key: String, value: Boolean) { p.edit().putBoolean(key,value).apply() }
}
