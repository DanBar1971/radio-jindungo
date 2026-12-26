package pt.jindungo.radio

/** Layout policy in Android dp, not screenshot pixel dimensions. */
object DashboardLayout {
    data class Metrics(val threeColumns: Boolean,val compact: Boolean,val headerHeight: Int,val footerHeight: Int,val navWidth: Int,val navHeight: Int,val playSize: Int,val brandHeight: Int = 0)
    fun metrics(widthDp: Int,heightDp: Int,landscape: Boolean): Metrics {
        if(!landscape) return Metrics(false,false,48,56,0,48,60)
        val compact = heightDp < 420 || widthDp < 900
        val available = heightDp - 48 - 48 - 5 * (48 + 3) - 24
        val brand = if(compact || available < 40) 0 else available.coerceAtMost(72)
        return Metrics(true,compact,48,48,(widthDp * 0.145f).toInt().coerceIn(90,148),48,if(compact) 48 else 72,brand)
    }
}
