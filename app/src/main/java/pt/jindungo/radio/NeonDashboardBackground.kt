package pt.jindungo.radio

import android.graphics.*
import android.graphics.drawable.Drawable

/** Resolution-independent dashboard finish. Static decoration, not a simulated audio visualizer. */
class NeonDashboardBackground : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var frame: Bitmap? = null

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if(w <= 0 || h <= 0) { frame = null; return }
        // Render once per size, at most 1600 px wide, keeping proportions.
        val scale = minOf(1f,1600f/maxOf(w,h))
        val bitmap = Bitmap.createBitmap((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.scale(bitmap.width/1000f,bitmap.height/600f)
        c.drawColor(Color.rgb(5,3,5))
        fun glow(x: Float,y: Float,r: Float, color: Int) {
            paint.shader = RadialGradient(x,y,r,intArrayOf(color,Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,1000f,600f,paint)
            paint.shader = null
        }
        glow(90f,12f,370f,0x8068000C.toInt())
        glow(930f,80f,290f,0x705D000A.toInt())
        glow(520f,590f,340f,0x90780010.toInt())
        glow(0f,520f,180f,0x70B00013.toInt())
        // Carbon weave, restricted to the dark corner accents.
        for(side in 0..1) {
            c.save()
            val clip = Path().apply {
                if(side == 0) { moveTo(0f,0f); lineTo(160f,0f); lineTo(0f,130f) }
                else { moveTo(1000f,0f); lineTo(870f,0f); lineTo(1000f,110f) }
                close()
            }
            c.clipPath(clip)
            val origin = if(side == 0) 0 else 850
            for(y in 0..130 step 8) for(x in origin..origin+160 step 8) {
                paint.color = if((x/8+y/8)%2 == 0) 0xFF202025.toInt() else 0xFF101014.toInt()
                c.drawRect(x.toFloat(),y.toFloat(),x+8f,y+4f,paint)
                paint.color = 0xFF09090B.toInt()
                c.drawRect(x.toFloat(),y+4f,x+8f,y+8f,paint)
            }
            c.restore()
        }
        fun arc(path: Path, bright: Boolean) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            val widths = floatArrayOf(26f,14f,7f,3f,1.3f)
            val colors = intArrayOf(0x10FF0015,0x22FF0015,0x40FF0015,0x99FE1425.toInt(),if(bright) 0xFFFF7873.toInt() else 0xAADD101C.toInt())
            for(i in widths.indices) { paint.strokeWidth = widths[i]; paint.color = colors[i]; c.drawPath(path,paint) }
            paint.style = Paint.Style.FILL
        }
        arc(Path().apply { moveTo(-20f,115f); cubicTo(60f,-5f,145f,-12f,420f,4f) },true)
        arc(Path().apply { moveTo(760f,-10f); cubicTo(900f,5f,965f,65f,1020f,148f) },false)
        arc(Path().apply { moveTo(-30f,505f); cubicTo(25f,452f,110f,450f,235f,400f) },false)
        arc(Path().apply { moveTo(18f,584f); cubicTo(290f,581f,690f,581f,982f,584f) },true)
        frame = bitmap
    }

    override fun draw(canvas: Canvas) {
        frame?.let { canvas.drawBitmap(it,null,bounds,paint) }
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.OPAQUE
}
