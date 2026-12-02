package ca.threeholepunchmedia.sofaglow
import android.service.dreams.DreamService

class SofaGlowDreamService : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(AmbientView(this))
    }
}
