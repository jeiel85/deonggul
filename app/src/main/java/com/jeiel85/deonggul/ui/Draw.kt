package com.jeiel85.deonggul.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jeiel85.deonggul.core.Trellis
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** The light a trellis stands in. */
class Light(val name: String, ground: Long, ink: Long, fence: Long, slat: Long) { val ground = Color(ground); val ink = Color(ink); val fence = Color(fence); val slat = Color(slat) }
val LIGHTS = listOf(Light("아침 울타리", 0xFFE6EFD8, 0xFF30402B, 0xFFF8F4E7, 0xFFE2DAC2), Light("한낮 담장", 0xFFF4EBD6, 0xFF4A3A26, 0xFFFFFAEC, 0xFFE9DBBB), Light("노을 담장", 0xFFF6DDCB, 0xFF4D2F2A, 0xFFFFF1E4, 0xFFEFD0B9), Light("달밤 울타리", 0xFF1E2A3A, 0xFFE4ECF5, 0xFF2C3B4F, 0xFF384B63))
val Trellis.light get() = LIGHTS[(number - 1) % LIGHTS.size]
private val PETALS = listOf(0xFFE5677B, 0xFFF2A03D, 0xFF5DA9E9, 0xFF9B7EDE, 0xFFEFC844, 0xFF3FB5A3, 0xFFF29BC1, 0xFF4C6FD8, 0xFFB8405E, 0xFFA3C552, 0xFFB07B4F, 0xFF8FA3B8).map { Color(it) }
private val LEAF = Color(0xFF6FAE5B)
fun petal(kind: Int) = PETALS[kind % PETALS.size]

/** Where the cells of a trellis lie in [area]. The same for the screen, the touches and the album. */
class Lattice(val trellis: Trellis, area: Rect, most: Float) {
    /** A split screen can leave no room at all; the cells are then small, never of no size. */
    val cell = minOf(area.width / trellis.wide, area.height / trellis.tall, most).coerceAtLeast(4f)
    val left = area.center.x - trellis.wide * cell / 2
    val top = area.center.y - trellis.tall * cell / 2
    /** The middle of [c]. */
    fun at(c: Int) = Offset(left + (c % trellis.wide + .5f) * cell, top + (c / trellis.wide + .5f) * cell)
    /** The cell at [p]; with [slack], also for a finger that has strayed that many cells over the edge. */
    fun cellAt(p: Offset, slack: Float = 0f): Int? {
        val x = (p.x - left) / cell; val y = (p.y - top) / cell
        if (x < -slack || y < -slack || x >= trellis.wide + slack || y >= trellis.tall + slack) return null
        return floor(y).toInt().coerceIn(0, trellis.tall - 1) * trellis.wide + floor(x).toInt().coerceIn(0, trellis.wide - 1)
    }
}

/** The trellis itself: a board of slats. */
fun DrawScope.fence(lattice: Lattice, light: Light) {
    val t = lattice.trellis; val c = lattice.cell; val edge = c * .14f
    val at = Offset(lattice.left - edge, lattice.top - edge); val size = Size(t.wide * c + 2 * edge, t.tall * c + 2 * edge)
    drawRoundRect(Color.Black.copy(alpha = .12f), at + Offset(0f, c * .06f), size, CornerRadius(c * .24f))
    drawRoundRect(light.fence, at, size, CornerRadius(c * .24f))
    for (x in 1 until t.wide) drawLine(light.slat, Offset(lattice.left + x * c, lattice.top), Offset(lattice.left + x * c, lattice.top + t.tall * c), c * .05f)
    for (y in 1 until t.tall) drawLine(light.slat, Offset(lattice.left, lattice.top + y * c), Offset(lattice.left + t.wide * c, lattice.top + y * c), c * .05f)
    drawRoundRect(light.slat, at, size, CornerRadius(c * .24f), style = Stroke(c * .06f))
}

/** A vine through [cells]. Its cells are tinted, so that bare ones stand out; once it is [joined] its leaves come out as [grown] runs to 1. */
fun DrawScope.vine(lattice: Lattice, cells: List<Int>, kind: Int, joined: Boolean, grown: Float) {
    if (cells.isEmpty()) return
    val c = lattice.cell; val colour = petal(kind)
    for (cell in cells) lattice.at(cell).let { drawRoundRect(colour.copy(alpha = if (joined) .24f else .15f), it - Offset(c * .46f, c * .46f), Size(c * .92f, c * .92f), CornerRadius(c * .14f)) }
    if (cells.size < 2) return
    if (joined && grown > 0f) for (i in 1 until cells.size) {
        val a = lattice.at(cells[i - 1]); val b = lattice.at(cells[i]); val side = if (i % 2 == 0) 1f else -1f
        val out = Offset(-(b.y - a.y), b.x - a.x) / c * side; val mid = (a + b) / 2f + out * (c * .2f)
        val long = c * .26f * grown; val wide = c * .13f * grown
        rotate(Math.toDegrees(atan2(out.y.toDouble(), out.x.toDouble())).toFloat(), mid) { drawOval(LEAF, mid - Offset(long / 2, wide / 2), Size(long, wide)) }
    }
    val path = Path().apply { lattice.at(cells[0]).let { moveTo(it.x, it.y) }; for (cell in cells.drop(1)) lattice.at(cell).let { lineTo(it.x, it.y) } }
    drawPath(path, lerp(colour, Color.Black, .12f), style = Stroke(c * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, colour, style = Stroke(c * .26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = .3f), style = Stroke(c * .06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A flower of pair [kind]: the colour tells the pair, and so does the number of petals, for eyes that do not tell colours apart. */
fun DrawScope.flower(kind: Int, at: Offset, r: Float) {
    if (r <= 0f) return
    val colour = petal(kind); val petals = listOf(5, 6, 4, 8)[kind % 4] + if (kind >= 8) 2 else 0
    val far = r * .52f; val size = r * if (petals > 6) .36f else .46f
    drawCircle(Color.Black.copy(alpha = .16f), r * .9f, at + Offset(0f, r * .1f))
    for (k in 0 until petals) { val a = Math.toRadians(360.0 * k / petals - 90); drawCircle(lerp(colour, Color.Black, .1f), size, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * far) }
    for (k in 0 until petals) { val a = Math.toRadians(360.0 * k / petals - 90); drawCircle(lerp(colour, Color.White, .12f), size * .86f, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * far) }
    drawCircle(Color(0xFFF7DC6F), r * .3f, at); drawCircle(Color(0xFFE0B94A), r * .3f, at, style = Stroke(r * .06f))
}

/** A covered trellis as a picture, for the album. */
fun portrait(trellis: Trellis, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) {
        val lattice = Lattice(trellis, Rect(side * .07f, side * .07f, side * .93f, side * .93f), side.toFloat())
        fence(lattice, trellis.light)
        for ((k, stem) in trellis.stems.withIndex()) vine(lattice, stem.asList(), k, true, 1f)
        for ((k, stem) in trellis.stems.withIndex()) for (end in listOf(stem.first(), stem.last())) flower(k, lattice.at(end), lattice.cell * .36f)
    }
}
