package ca.threeholepunchmedia.sofaglow
import android.content.Context
import android.graphics.*
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AmbientView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clock = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val date = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val minute = System.currentTimeMillis() / 60000L
        val x = w * (0.5f + 0.06f * kotlin.math.sin(minute.toDouble()).toFloat())
        val y = h * (0.48f + 0.06f * kotlin.math.cos(minute.toDouble()).toFloat())
        paint.shader = RadialGradient(w * .55f, h * .65f, w * .75f, intArrayOf(Color.rgb(33,46,66), Color.rgb(7,10,16), Color.BLACK), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        paint.color = Color.rgb(230,234,240)
        paint.textSize = h * .15f
        val now = Date()
        canvas.drawText(clock.format(now), x, y, paint)
        paint.textSize = h * .038f
        paint.color = Color.rgb(163,175,190)
        canvas.drawText(date.format(now), x, y + h * .065f, paint)
        postInvalidateDelayed(1000L)
    }
}
