package pt.jindungo.radio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Small, read-only frequency display; no artificial animation. */
class SpectrumView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bars = FloatArray(SpectrumBands.COUNT)
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    fun display(levels: FloatArray) {
        for(i in bars.indices) {
            val next = levels.getOrElse(i) { 0f }.coerceIn(0f,1f)
            bars[i] = maxOf(next,bars[i]*0.55f)
        }
        invalidate()
    }
    fun clear() { bars.fill(0f); invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val w = width.toFloat() / bars.size
        val gap = minOf(2f*density,w*0.25f)
        val baseline = height - density
        if(w <= 0f || baseline <= 0f) return
        for(i in bars.indices) {
            val left = i*w + gap/2
            val right = (i+1)*w-gap/2
            paint.color = Color.rgb(73,35,42)
            canvas.drawRect(left,baseline-density,right,baseline,paint)
            if(bars[i] > 0.01f) {
                paint.color = Color.rgb(255,(65+100*bars[i]).toInt(),65)
                canvas.drawRect(left,baseline-bars[i]*(baseline-density),right,baseline,paint)
            }
        }
    }
}
