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
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var prefs: GlowPrefs
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private var section = 0
    private val categories = listOf("General","Appearance","Clock","Weather","Cinema","Catalogs","Connections","About","Ratings & Metadata","Discovery")
    private val rememberedRows = IntArray(categories.size)
    private val rememberedScroll = IntArray(categories.size)
    private val sidebarRows = mutableListOf<Button>()
    private lateinit var panel: LinearLayout
    private lateinit var nav: LinearLayout
    private var rebuildingNavigation=false
    private var rebuildingPanel=false
    private var inSettings=false
    private var pendingRestore=false
    private var focusGeneration=0
    private fun restoreFocus() {
        if(!::scroll.isInitialized || !hasWindowFocus()) { pendingRestore=true; return }
        pendingRestore=false
        val target=if(inSettings) rows.getOrNull(rememberedRows[section]) ?: rows.firstOrNull() ?: sidebarRows[section] else sidebarRows[section]
        target.requestFocus()
        if(rows.contains(target)) {
            val rect=android.graphics.Rect()
            target.getDrawingRect(rect)
            scroll.offsetDescendantRectToMyCoords(target,rect)
            if(rect.top<scroll.scrollY) scroll.scrollTo(0,rect.top)
            else if(rect.bottom>scroll.scrollY+scroll.height) scroll.scrollTo(0,rect.bottom-scroll.height)
        }
    }
    private fun scheduleRestore() {
        val generation=++focusGeneration
        window.decorView.post { if(generation==focusGeneration) restoreFocus() }
    }
    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && pendingRestore) scheduleRestore()
    }
    private var phoneSetupOpened=false
    override fun onResume() {
        super.onResume()
        if(::scroll.isInitialized) {
            if(phoneSetupOpened) { phoneSetupOpened=false; refreshSidebar(); render() } else scheduleRestore()
        }
    }
    private fun cinemaEnabled()=prefs.text("background","Midnight")=="Cinema"
    private fun visibleCategories()=if(cinemaEnabled()) listOf(0,1,4,9,8,5,2,3,6,7) else listOf(0,1,2,3,6,7)
    private var selectedRow = 0
    private val rows = mutableListOf<View>()
    private val positions=listOf("Top left","Top center","Top right","Middle left","Center","Middle right","Bottom left","Bottom center","Bottom right")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs=GlowPrefs(this)
        section = savedInstanceState?.getInt("section")?.coerceIn(0,categories.lastIndex) ?: 0
        savedInstanceState?.getIntArray("rows")?.takeIf{it.size==categories.size}?.copyInto(rememberedRows)
        savedInstanceState?.getIntArray("scroll")?.takeIf{it.size==categories.size}?.copyInto(rememberedScroll)
        inSettings=savedInstanceState?.getBoolean("inSettings") ?: false
        if(section !in visibleCategories()) { section=1; inSettings=false }
        render(true)
    }
    override fun onSaveInstanceState(outState: Bundle) { if(::scroll.isInitialized) rememberedScroll[section]=scroll.scrollY; outState.putInt("section",section); outState.putIntArray("rows",rememberedRows); outState.putIntArray("scroll",rememberedScroll); outState.putBoolean("inSettings",inSettings); super.onSaveInstanceState(outState) }
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun render(initial:Boolean) {
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(12,17,27)); setPadding(dp(24),dp(12),dp(24),dp(12)) }
        root.addView(TextView(this).apply { text="SofaGlow  •  Settings"; textSize=28f; setTextColor(Color.WHITE); setPadding(dp(8),0,0,dp(12)) })
        val split=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        root.addView(split,LinearLayout.LayoutParams(-1,0,1f))
        val navScroll=ScrollView(this).apply { isFocusable=false; isFillViewport=true }
        nav=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(0,0,dp(14),0) }
        navScroll.addView(nav)
        split.addView(navScroll,LinearLayout.LayoutParams(0,-1,0.30f))
        split.addView(View(this).apply { setBackgroundColor(Color.rgb(49,61,77)) },LinearLayout.LayoutParams(dp(1),-1))
        panel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),0,0,0) }
        split.addView(panel,LinearLayout.LayoutParams(0,-1,0.70f))
        sidebarRows.clear()
        categories.forEachIndexed { index,name ->
            val button=Button(this).apply {
                id=View.generateViewId(); text=name; isAllCaps=false; textSize=18f
                gravity=Gravity.CENTER_VERTICAL or Gravity.START; setPadding(dp(14),0,dp(8),0); setTextColor(Color.WHITE)
                isFocusable=true; setOnFocusChangeListener { _, focused -> if(focused && !rebuildingNavigation && !rebuildingPanel) { inSettings=false; if(section!=index) openSection(index,false) } }
                setOnClickListener { if(section==index) { inSettings=rows.isNotEmpty(); restoreFocus() } else openSection(index,true) }
            }
            sidebarRows.add(button)

        }
        refreshSidebar()
        root.addView(TextView(this).apply { text="LEFT / RIGHT  Switch panels     •     BACK  Return to categories"; textSize=12f; setTextColor(Color.LTGRAY); setPadding(dp(8),dp(8),0,0) })
        rebuildingNavigation=true
        setContentView(root)
        rebuildingNavigation=false
        openSection(section,inSettings)
    }
    private fun refreshSidebar() {
        rebuildingNavigation=true
        nav.removeAllViews()
        val visible=visibleCategories()
        visible.forEachIndexed { i,index ->
            val button=sidebarRows[index]
            nav.addView(button,LinearLayout.LayoutParams(-1,dp(46)).apply { bottomMargin=dp(4) })
            button.nextFocusUpId=sidebarRows[visible[maxOf(0,i-1)]].id
            button.nextFocusDownId=sidebarRows[visible[minOf(visible.lastIndex,i+1)]].id
            button.background=focusBackground(index==section)
        }
        rebuildingNavigation=false
    }
    private fun openSection(index:Int,enter:Boolean) {
        if(index !in visibleCategories()) return
        if(::scroll.isInitialized) { rememberedScroll[section]=scroll.scrollY }
        section=index
        inSettings=enter
        selectedRow=rememberedRows[index]
        sidebarRows.forEachIndexed { i,v -> v.background=focusBackground(i==section) }
        rebuildPanel(enter)
    }
    private fun render() {
        rememberedRows[section]=selectedRow.coerceAtLeast(0)
        rememberedScroll[section]=scroll.scrollY
        inSettings=true
        rebuildPanel(true)
    }
    private fun rebuildPanel(enter:Boolean) {
        rebuildingPanel=true
        val savedRow=rememberedRows[section]
        val savedY=rememberedScroll[section]
        if(currentFocus in rows) { sidebarRows[section].requestFocus() }
        panel.removeAllViews()
        rows.clear()
        scroll=ScrollView(this).apply { isFocusable=false; isFillViewport=true }
        body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(0,0,dp(8),dp(12)) }
        scroll.addView(body)
        panel.addView(scroll,LinearLayout.LayoutParams(-1,-1))
        heading(categories[section],25f)
        when(section) {
            0 -> {
        action("Preview") { startActivity(Intent(this,PreviewActivity::class.java)) }
        action("System screensaver settings") { try { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) } catch(e:Exception) { Toast.makeText(this,"Use your device launcher manager to select SofaGlow",Toast.LENGTH_LONG).show() } }
        action("Presets: Minimal / Weather / Clock + Weather") {
            choose("Display preset",listOf("Minimal","Weather only","Clock + Weather")) {
                prefs.put("clock",it!=1); prefs.put("weather",it!=0); prefs.put("clockPos",4); prefs.put("weatherPos",8)
                if(it==1) prefs.put("weatherPos",4)
                render()
            }
        }
        toggle("Pixel shifting","drift",true)

            }
            1 -> {
        stringSetting("Background","background",listOf("Midnight","Pure black","Warm amber","Forest","Cinema"),"Midnight")
        stringSetting("Widget color","color",listOf("White","Amber","Ice blue"),"White")
        toggle("Text shadows","textShadow",true)
        toggle("Adaptive widget gradients (Cinema)","adaptiveGradient",false)
        amount("Gradient strength","gradientStrength",50,listOf(25,50,75,100))

            }
            2 -> {
        toggle("Show clock","clock",true); toggle("Show date","date",true)
        stringSetting("Time format","format",listOf("System","12-hour","24-hour"),"System")
        position("Clock position","clockPos",4)
        amount("Clock size","clockSize",100,listOf(50,75,100,125,150))
        amount("Clock opacity","clockOpacity",100,listOf(25,50,75,100))

            }
            3 -> {
        toggle("Show weather","weather",false)
        toggle("Weather icon","weatherIcon",true)
        toggle("Animate weather icon","weatherAnimation",false)
        action("Weather city: "+prefs.text("city","").ifBlank{"Not set"}) {
            val edit=EditText(this).apply { setSingleLine(); setText(prefs.text("city","")); hint="City name, e.g. Saskatoon" }
            showSettingsDialog(AlertDialog.Builder(this).setTitle("Weather city").setView(edit).setPositiveButton("Save"){_,_->prefs.put("city",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).create())
        }
        stringSetting("Temperature units","units",listOf("Celsius","Fahrenheit"),"Celsius")
        position("Weather position","weatherPos",8)
        amount("Weather size","weatherSize",100,listOf(50,75,100,125,150))
        amount("Weather opacity","weatherOpacity",100,listOf(25,50,75,100))

            }
            4 -> {
        amount("Backdrop dimming","cinemaDim",35,listOf(0,15,25,35,50,65,80))
        toggle("Slow cinematic zoom","cinemaMotion",false)
        stringSetting("Content","cinemaType",listOf("Mixed","Movies","Series"),"Mixed")
        action("Rotation interval: "+prefs.number("cinemaInterval",30)+" seconds") { val values=listOf(15,30,60,120,300); choose("Rotation interval",values.map{"$it seconds"}){prefs.put("cinemaInterval",values[it]);render()} }
        toggle("Show title and metadata","cinemaInfo",true)
        toggle("Prefer official title logos","cinemaLogo",true)
        position("Movie information position","cinemaPos",6)
        amount("Title logo size","logoSize",100,listOf(50,75,100,125,150))
        stringSetting("TMDB backdrop quality","imageQuality",listOf("1280 wide","Original (downsampled)"),"1280 wide")

            }
            5 -> {
        stringSetting("Cinema source","cinemaSource",listOf("TMDB","Personal catalogs","Mixed sources"),"TMDB")
        action("Catalog manifests: "+prefs.text("catalogUrls","").lines().count{it.isNotBlank()}+" configured") {
            val edit=EditText(this).apply { setText(prefs.text("catalogUrls","")); hint="HTTPS manifest URLs, one per line"; minLines=3; inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD }
            showSettingsDialog(AlertDialog.Builder(this).setTitle("Catalog manifests").setView(edit).setPositiveButton("Save"){_,_->prefs.put("catalogUrls",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).create())
        }
        action("Selected catalog IDs: "+prefs.text("catalogSelection","").lines().count{it.isNotBlank()}.let{if(it==0)"All" else it.toString()}) {
            val edit=EditText(this).apply{setText(prefs.text("catalogSelection","")); minLines=3; hint="One catalog ID or type:id per line; blank = all"}
            showSettingsDialog(AlertDialog.Builder(this).setTitle("Select catalog IDs").setView(edit).setPositiveButton("Save"){_,_->prefs.put("catalogSelection",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).create())
        }
        toggle("Fallback to TMDB if catalogs fail","catalogFallback",true)

            }
            6 -> {
        action("MDBList API key: "+if(prefs.text("mdbkey","").isBlank()) "Not set" else "Configured") {
            val edit=EditText(this).apply { setSingleLine(); inputType=129; setText(prefs.text("mdbkey","")); hint="Personal MDBList API key" }
            showSettingsDialog(AlertDialog.Builder(this).setTitle("MDBList API key").setView(edit).setPositiveButton("Save"){_,_->prefs.put("mdbkey",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).create())
        }
        action("Configure from phone") { phoneSetupOpened=true; startActivity(Intent(this,MobileSetupActivity::class.java)) }
        action("TMDB API credential: "+if(prefs.text("tmdb","").isBlank()) "Not set" else "Configured") {
            val edit=EditText(this).apply { setSingleLine(); inputType=129; setText(prefs.text("tmdb","")); hint="API read access token or v3 key" }
            showSettingsDialog(AlertDialog.Builder(this).setTitle("TMDB API credential").setView(edit).setPositiveButton("Save"){_,_->prefs.put("tmdb",edit.text.toString().trim());render()}.setNegativeButton("Cancel",null).create())
        }

            }
            9 -> {
        stringSetting("TMDB discovery","discoveryFeed",DiscoveryOptions.feeds,"Popular")
        stringSetting("Earliest release year","minYear",DiscoveryOptions.years,"Any")
        stringSetting("Latest release year","maxYear",DiscoveryOptions.years,"Any")
        stringSetting("Minimum TMDB rating","minRating",DiscoveryOptions.scores,"Any")
        toggle("Family-friendly mode","familyMode",false)
        heading("Family mode requires an explicit rating region and excludes unknown classifications.",14f)
        action("Include genres (any selected)") { genreDialog("include_","Include genres") }
        action("Exclude genres") { genreDialog("exclude_","Exclude genres") }
            }
            8 -> {
        toggle("Show ratings","showRatings",true)
        RatingOptions.providers.forEach{p->toggle(p.label,"rating_"+p.key,p.enabled)}
        amount("Ratings size","ratingsSize",100,listOf(50,75,100,125,150))
        amount("Ratings opacity","ratingsOpacity",100,listOf(25,50,75,100))
        amount("Metadata text size","metadataSize",100,listOf(50,75,100,125,150))
        toggle("Runtime","metaRuntime",false)
        toggle("Genres","metaGenres",false)
        toggle("Age classification","metaCert",false)
        stringSetting("Classification region","certRegion",DiscoveryOptions.regions,"Provider default")
        heading("Additional scores require a personal MDBList key. RT display is opt-in; use only with applicable permissions.",14f)
            }
            7 -> {
        heading("Version 0.9.0",22f)
        heading("3 Hole Punch Media",18f)
        heading("github.com/chreid1973/SofaGlow",16f)
        heading("This product uses the TMDB API but is not endorsed or certified by TMDB.",16f)
        heading("Weather data: Open-Meteo",16f)

            }
        }
        val target=rows.getOrNull(savedRow) ?: rows.firstOrNull()
        rows.forEachIndexed { i,v ->
            v.nextFocusLeftId=sidebarRows[section].id
            v.nextFocusRightId=v.id
            v.nextFocusUpId=rows[maxOf(0,i-1)].id
            v.nextFocusDownId=rows[minOf(rows.lastIndex,i+1)].id
        }
        sidebarRows[section].nextFocusRightId=target?.id ?: sidebarRows[section].id
        val currentScroll=scroll
        selectedRow=if(target!=null) rows.indexOf(target) else 0
        rememberedRows[section]=selectedRow
        inSettings=enter && target!=null
        rebuildingPanel=false
        val generation=++focusGeneration
        currentScroll.post { if(currentScroll===scroll && generation==focusGeneration) { currentScroll.scrollTo(0,savedY); restoreFocus() } }
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean {
        if(event.action==KeyEvent.ACTION_DOWN) {
            val focus=currentFocus
            if(event.keyCode==KeyEvent.KEYCODE_DPAD_RIGHT && sidebarRows.contains(focus)) {
                inSettings=rows.isNotEmpty(); restoreFocus()
                return true
            }
            if(event.keyCode==KeyEvent.KEYCODE_DPAD_LEFT && rows.contains(focus)) { rememberedScroll[section]=scroll.scrollY; inSettings=false; ++focusGeneration; sidebarRows[section].requestFocus(); return true }
        }
        return super.dispatchKeyEvent(event)
    }
    override fun onBackPressed() {
        if(inSettings || rows.contains(currentFocus)) { rememberedScroll[section]=scroll.scrollY; inSettings=false; ++focusGeneration; sidebarRows[section].requestFocus() } else super.onBackPressed()
    }
    private fun heading(label:String,size:Float=22f) { body.addView(TextView(this).apply { text=label; textSize=size; setTextColor(Color.WHITE); setPadding(0,dp(16),0,dp(8)) }) }
    private fun focusBackground(active:Boolean):StateListDrawable {
        fun shape(fill:Int,stroke:Int)=GradientDrawable().apply { setColor(fill); cornerRadius=dp(10).toFloat(); setStroke(dp(2),stroke) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed),shape(Color.rgb(27,100,166),Color.WHITE))
            addState(intArrayOf(android.R.attr.state_focused),shape(Color.rgb(20,83,140),Color.rgb(135,210,255)))
            addState(intArrayOf(),if(active) shape(Color.rgb(28,53,77),Color.rgb(67,112,151)) else shape(Color.rgb(29,38,51),Color.rgb(49,61,77)))
        }
    }
    private fun rowStyle(view: View) {
        val index = rows.size
        rows.add(view)
        view.id=View.generateViewId()
        view.background=focusBackground(false)
        view.isFocusable=true
        view.setOnFocusChangeListener { _, focused -> if(focused && !rebuildingPanel && !rebuildingNavigation && rows.getOrNull(index)===view) { inSettings=true; selectedRow=index; rememberedRows[section]=index } }
    }
    private fun action(label:String, run:()->Unit) {
        body.addView(Button(this).apply { text=label; isAllCaps=false; gravity=Gravity.CENTER_VERTICAL or Gravity.START; setPadding(dp(16),0,dp(16),0); setTextColor(Color.WHITE); rowStyle(this); setOnClickListener{ selectedRow=rows.indexOf(this); rememberedRows[section]=selectedRow; inSettings=true; run() } },LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(54)).apply { bottomMargin=dp(6) })
    }
    private fun genreDialog(prefix:String,title:String) {
        val names=DiscoveryOptions.genres
        val checked=BooleanArray(names.size){prefs.flag(prefix+names[it],false)}
        val dialog=AlertDialog.Builder(this).setTitle(title).setMultiChoiceItems(names.toTypedArray(),checked){_,i,v->checked[i]=v}.setPositiveButton("Save"){_,_->names.forEachIndexed{i,n->prefs.put(prefix+n,checked[i])};render()}.setNegativeButton("Cancel",null).create()
        showSettingsDialog(dialog)
    }
    private fun choose(label:String, choices:List<String>, run:(Int)->Unit) {
        val dialog=AlertDialog.Builder(this).setTitle(label).setItems(choices.toTypedArray()){_,i->run(i)}.setNegativeButton("Cancel",null).create()
        showSettingsDialog(dialog)
        dialog.listView?.selector=GradientDrawable().apply { setColor(Color.rgb(20,83,140)); setStroke(dp(2),Color.rgb(135,210,255)); cornerRadius=dp(6).toFloat() }
    }
    private fun showSettingsDialog(dialog:AlertDialog) {
        val originalSection=section
        val originalRow=selectedRow
        dialog.setOnDismissListener {
            if(section==originalSection) {
                selectedRow=originalRow
                rememberedRows[section]=originalRow
                inSettings=true
                scheduleRestore()
            }
        }
        dialog.show()
    }
    private fun toggle(label:String,key:String,default:Boolean) { body.addView(Switch(this).apply { text=label; setTextColor(Color.WHITE); isChecked=prefs.flag(key,default); setPadding(dp(16),dp(12),dp(16),dp(12)); rowStyle(this); setOnCheckedChangeListener{_,v->prefs.put(key,v)} },LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(54)).apply { bottomMargin=dp(6) }) }
    private fun stringSetting(label:String,key:String,choices:List<String>,default:String) { action("$label: "+prefs.text(key,default)){choose(label,choices){prefs.put(key,choices[it]); if(key=="background") { val row=selectedRow; refreshSidebar(); selectedRow=row; rememberedRows[section]=row }; render()}} }
    private fun position(label:String,key:String,default:Int) { action("$label: "+positions[prefs.number(key,default).coerceIn(0,8)]){choose(label,positions){prefs.put(key,it);render()}} }
    private fun amount(label:String,key:String,default:Int,choices:List<Int>) { action("$label: "+prefs.number(key,default)+"%"){choose(label,choices.map{"$it%"}){prefs.put(key,choices[it]);render()}} }
}
