package ca.threeholepunchmedia.sofaglow
import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.content.res.ColorStateList
import android.view.View
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: GlowPrefs
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private var selectedRow = -1
    private val rows = mutableListOf<View>()
    private val positions=listOf("Top left","Top center","Top right","Middle left","Center","Middle right","Bottom left","Bottom center","Bottom right")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs=GlowPrefs(this)
        render()
    }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun render() {
        val oldY = if (::scroll.isInitialized) scroll.scrollY else 0
        rows.clear()
        scroll=ScrollView(this)
        scroll.setBackgroundColor(Color.rgb(12,17,27))
        body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(32),dp(20),dp(32),dp(32)) }
        scroll.addView(body)
        setContentView(scroll)
        heading("SofaGlow  •  v0.4.0",32f)
        action("Preview") { startActivity(Intent(this,PreviewActivity::class.java)) }
        action("System screensaver settings") { try { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) } catch(e:Exception) { Toast.makeText(this,"Use your device launcher manager to select SofaGlow",Toast.LENGTH_LONG).show() } }
        heading("Display")
        action("Presets: Minimal / Weather / Clock + Weather") {
            choose("Display preset",listOf("Minimal","Weather only","Clock + Weather")) {
                prefs.put("clock",it!=1); prefs.put("weather",it!=0); prefs.put("clockPos",4); prefs.put("weatherPos",8)
                if(it==1) prefs.put("weatherPos",4)
                render()
            }
        }
        stringSetting("Background","background",listOf("Midnight","Pure black","Warm amber","Forest","Cinema"),"Midnight")
        stringSetting("Widget color","color",listOf("White","Amber","Ice blue"),"White")
        toggle("Pixel shifting","drift",true)
        heading("Clock")
        toggle("Show clock","clock",true); toggle("Show date","date",true)
        stringSetting("Time format","format",listOf("System","12-hour","24-hour"),"System")
        position("Clock position","clockPos",4)
        amount("Clock size","clockSize",100,listOf(50,75,100,125,150))
        amount("Clock opacity","clockOpacity",100,listOf(25,50,75,100))
        heading("Weather")
        toggle("Show weather","weather",false)
        action("Weather city: "+prefs.text("city","").ifBlank{"Not set"}) {
            val edit=EditText(this).apply { setSingleLine(); setText(prefs.text("city","")); hint="City name, e.g. Saskatoon" }
            AlertDialog.Builder(this).setTitle("Weather city").setView(edit).setPositiveButton("Save"){_,_->prefs.put("city",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).show()
        }
        stringSetting("Temperature units","units",listOf("Celsius","Fahrenheit"),"Celsius")
        position("Weather position","weatherPos",8)
        amount("Weather size","weatherSize",100,listOf(50,75,100,125,150))
        amount("Weather opacity","weatherOpacity",100,listOf(25,50,75,100))
        heading("Cinema")
        action("TMDB API credential: "+if(prefs.text("tmdb","").isBlank()) "Not set" else "Configured") {
            val edit=EditText(this).apply { setSingleLine(); inputType=129; setText(prefs.text("tmdb","")); hint="API read access token or v3 key" }
            AlertDialog.Builder(this).setTitle("TMDB API credential").setView(edit).setPositiveButton("Save"){_,_->prefs.put("tmdb",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).show()
        }
        stringSetting("Content","cinemaType",listOf("Mixed","Movies","Series"),"Mixed")
        action("Rotation interval: "+prefs.number("cinemaInterval",30)+" seconds") { val values=listOf(15,30,60,120,300); choose("Rotation interval",values.map{"$it seconds"}){prefs.put("cinemaInterval",values[it]);render()} }
        amount("Backdrop dimming","cinemaDim",35,listOf(0,15,25,35,50,65,80))
        toggle("Show title and metadata","cinemaInfo",true)
        toggle("Prefer official title logos","cinemaLogo",true)
        position("Movie information position","cinemaPos",6)
        heading("Personal catalogs")
        stringSetting("Cinema source","cinemaSource",listOf("TMDB","Personal catalogs","Mixed sources"),"TMDB")
        action("Catalog manifests: "+prefs.text("catalogUrls","").lines().count{it.isNotBlank()}+" configured") {
            val edit=EditText(this).apply { setText(prefs.text("catalogUrls","")); hint="HTTPS manifest URLs, one per line"; minLines=3; inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD }
            AlertDialog.Builder(this).setTitle("Catalog manifests").setView(edit).setPositiveButton("Save"){_,_->prefs.put("catalogUrls",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).show()
        }
        toggle("Fallback to TMDB if catalogs fail","catalogFallback",true)
        toggle("Text shadows","textShadow",true)
        amount("Title logo size","logoSize",100,listOf(50,75,100,125,150))
        stringSetting("TMDB backdrop quality","imageQuality",listOf("1280 wide","Original (downsampled)"),"1280 wide")
        heading("Enable Cinema using Display > Background. Catalogs can supply their own artwork; TMDB credentials enrich missing artwork.",14f)
        heading("This product uses the TMDB API but is not endorsed or certified by TMDB.",14f)
        heading("Weather data: Open-Meteo",14f)
        val target = rows.getOrNull(selectedRow) ?: rows.firstOrNull()
        scroll.post { target?.requestFocus(); scroll.scrollTo(0,oldY) }
    }
    private fun heading(label:String,size:Float=22f) { body.addView(TextView(this).apply { text=label; textSize=size; setTextColor(Color.WHITE); setPadding(0,dp(16),0,dp(8)) }) }
    private fun rowStyle(view: View) {
        val index = rows.size
        rows.add(view)
        fun shape(fill:Int, stroke:Int): GradientDrawable = GradientDrawable().apply {
            setColor(fill); cornerRadius=dp(10).toFloat(); setStroke(dp(2),stroke)
        }
        view.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused),shape(Color.rgb(20,83,140),Color.rgb(135,210,255)))
            addState(intArrayOf(android.R.attr.state_pressed),shape(Color.rgb(27,100,166),Color.WHITE))
            addState(intArrayOf(),shape(Color.rgb(29,38,51),Color.rgb(49,61,77)))
        }
        view.isFocusable=true
        view.setOnFocusChangeListener { _, focused -> if(focused) selectedRow=index }
    }
    private fun action(label:String, run:()->Unit) {
        body.addView(Button(this).apply { text=label; isAllCaps=false; gravity=Gravity.CENTER_VERTICAL or Gravity.START; setPadding(dp(16),0,dp(16),0); setTextColor(Color.WHITE); rowStyle(this); setOnClickListener{ selectedRow=rows.indexOf(this); run() } },LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(54)).apply { bottomMargin=dp(6) })
    }
    private fun choose(label:String, choices:List<String>, run:(Int)->Unit) {
        val dialog=AlertDialog.Builder(this).setTitle(label).setItems(choices.toTypedArray()){_,i->run(i)}.setNegativeButton("Cancel",null).create()
        dialog.show()
        dialog.listView?.selector=GradientDrawable().apply { setColor(Color.rgb(20,83,140)); setStroke(dp(2),Color.rgb(135,210,255)); cornerRadius=dp(6).toFloat() }
    }
    private fun toggle(label:String,key:String,default:Boolean) { body.addView(Switch(this).apply { text=label; setTextColor(Color.WHITE); isChecked=prefs.flag(key,default); setPadding(dp(16),dp(12),dp(16),dp(12)); rowStyle(this); setOnCheckedChangeListener{_,v->prefs.put(key,v)} },LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(54)).apply { bottomMargin=dp(6) }) }
    private fun stringSetting(label:String,key:String,choices:List<String>,default:String) { action("$label: "+prefs.text(key,default)){choose(label,choices){prefs.put(key,choices[it]);render()}} }
    private fun position(label:String,key:String,default:Int) { action("$label: "+positions[prefs.number(key,default).coerceIn(0,8)]){choose(label,positions){prefs.put(key,it);render()}} }
    private fun amount(label:String,key:String,default:Int,choices:List<Int>) { action("$label: "+prefs.number(key,default)+"%"){choose(label,choices.map{"$it%"}){prefs.put(key,choices[it]);render()}} }
}
