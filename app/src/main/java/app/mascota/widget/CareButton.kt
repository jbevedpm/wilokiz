package app.mascota.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import android.widget.Button

/** A chunky button with its label underneath. */
class CareButton(context: Context) : View(context) {
    private val art = Art.get(context)
    private val density = resources.displayMetrics.density
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; typeface = art.font; textSize = 21 * resources.displayMetrics.scaledDensity
        setShadowLayer(1f, 0f, 1.5f * density, 0x80000000.toInt())
    }
    private val dst = Rect()
    private var label = ""
    private var painter: ((Int, Int, Boolean) -> Bitmap)? = null

    init { isClickable = true; isFocusable = true }

    fun set(label: String, state: String, painter: (Int, Int, Boolean) -> Bitmap) {
        this.label = label
        this.painter = painter
        contentDescription = if (state.isEmpty()) label else "$label, $state"
        invalidate()
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }

    override fun onDraw(c: Canvas) {
        val below = (text.textSize * 1.05f).toInt()
        val unit = maxOf(1, (3 * density).toInt())
        val w = width / unit; val h = (height - below) / unit
        if (w < 20 || h < 20) return
        val b = painter?.invoke(w, h, isPressed) ?: return
        val x = (width - w * unit) / 2
        dst.set(x, 0, x + w * unit, h * unit)
        c.drawBitmap(b, null, dst, null)
        c.drawText(label, width / 2f, h * unit + below * .8f, text)
    }
}
