package ca.threeholepunchmedia.sofaglow
import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32,32,32,32)
            setBackgroundColor(Color.rgb(12,17,27))
        }
        layout.addView(TextView(this).apply { text = "SofaGlow"; textSize = 42f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
        layout.addView(TextView(this).apply { text = "Ambient screensaver • v0.1.0"; textSize = 18f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER })
        val preview = Button(this).apply { text = "Preview"; setOnClickListener { startActivity(Intent(this@MainActivity, PreviewActivity::class.java)) } }
        layout.addView(preview)
        layout.addView(Button(this).apply {
            text = "System screensaver settings"
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }
                catch (e: Exception) { Toast.makeText(this@MainActivity, "Screensaver settings unavailable on this device", Toast.LENGTH_LONG).show() }
            }
        })
        setContentView(layout)
        preview.requestFocus()
    }
}
