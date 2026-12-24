package pt.jindungo.radio

/** Manual selection only. An embed does not expose a documented end event. */
object EmbedSelection {
    fun canStep(size: Int,index: Int,direction: Int,shuffle: Boolean): Boolean =
        index in 0 until size && direction in listOf(-1,1) && (if(shuffle && direction > 0) size > 1 else index + direction in 0 until size)
    fun nextIndex(size: Int,index: Int,direction: Int,shuffle: Boolean,random: kotlin.random.Random = kotlin.random.Random.Default): Int? {
        if(!canStep(size,index,direction,shuffle)) return null
        if(shuffle && direction > 0) {
            val r = random.nextInt(size-1)
            return if(r >= index) r+1 else r
        }
        return index + direction
    }
}
