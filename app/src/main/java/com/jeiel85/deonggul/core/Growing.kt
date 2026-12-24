package com.jeiel85.deonggul.core

/** One trellis being covered: the vine drawn so far for every pair of flowers. [log] is an earlier [Growing.log]. */
class Growing(val trellis: Trellis, log: String = "") {
    private val vines = List(trellis.pairs) { ArrayList<Int>() }
    private val owner = IntArray(trellis.cells) { -1 }

    init {
        // A log is used only when every vine in it could have been drawn that way, on bare cells.
        val old = log.split(";").map { v -> v.split(",").filter { it.isNotEmpty() }.map { it.toIntOrNull() } }
        val fine = old.size == vines.size && old.withIndex().all { (k, cells) ->
            cells.withIndex().all { (i, cell) -> cell != null && cell in owner.indices && owner[cell] < 0 && if (i == 0) trellis.flower[cell] == k && grasp(cell) == k else draw(k, cell) }
        }
        if (!fine) clear()
    }

    /** The cells of vine [k] from the flower it was begun at. */
    fun vine(k: Int): List<Int> = vines[k]
    /** The vine that lies in [cell], or -1. */
    fun at(cell: Int) = owner[cell]
    /** Vine [k] reaches from one flower of its pair to the other. */
    fun joined(k: Int) = vines[k].size > 1 && trellis.flower[vines[k].last()] == k
    val joins get() = vines.indices.count { joined(it) }
    val covered get() = owner.count { it >= 0 }
    val log get() = vines.joinToString(";") { it.joinToString(",") }
    val done get() = joins == vines.size && covered == owner.size

    private fun cut(k: Int, keep: Int) { val v = vines[k]; while (v.size > keep) owner[v.removeAt(v.lastIndex)] = -1 }
    private fun add(k: Int, cell: Int) { vines[k] += cell; owner[cell] = k }

    /**
     * Takes hold at [cell] to draw from there: at a flower its vine starts anew from that flower, on a vine it is cut back to that cell.
     * Returns the vine taken hold of, or -1 on a bare cell.
     */
    fun grasp(cell: Int): Int {
        if (cell !in owner.indices) return -1
        val k = trellis.flower[cell]
        if (k >= 0) { if (vines[k].size != 1 || vines[k][0] != cell) { cut(k, 0); add(k, cell) }; return k }
        val o = owner[cell]
        if (o >= 0) cut(o, vines[o].indexOf(cell) + 1)
        return o
    }

    /**
     * Draws vine [k] on into [cell] beside its tip. Back into its own cells it is taken back that far; through another vine it cuts that one off there.
     * False when the cell is not beside the tip, holds a flower of another pair, or the vine has already reached its second flower.
     */
    fun draw(k: Int, cell: Int): Boolean {
        val v = vines.getOrNull(k) ?: return false
        if (v.isEmpty() || !trellis.near(v.last(), cell)) return false
        if (owner[cell] == k) { cut(k, v.indexOf(cell) + 1); return true }
        if (joined(k) || trellis.flower[cell].let { it >= 0 && it != k }) return false
        val o = owner[cell]
        if (o >= 0) cut(o, vines[o].indexOf(cell))
        add(k, cell)
        return true
    }

    fun clear() { for (k in vines.indices) cut(k, 0) }

    /** Draws one vine as it was grown, the first that is not yet so; what lies in its way is cut off. False when done. */
    fun hint(): Boolean {
        if (done) return false
        val k = vines.indices.firstOrNull { vines[it] != trellis.stems[it].asList() && vines[it] != trellis.stems[it].reversed() } ?: return false
        cut(k, 0)
        for (cell in trellis.stems[k]) { val o = owner[cell]; if (o >= 0) cut(o, vines[o].indexOf(cell)); add(k, cell) }
        return true
    }
}
