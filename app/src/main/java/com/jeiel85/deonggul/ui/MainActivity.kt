package com.jeiel85.deonggul.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.deonggul.core.Growing
import com.jeiel85.deonggul.core.Trellis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            var number by remember { mutableIntStateOf(sp.getInt("trellis", 1)) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val growing = remember(number) { Growing(Trellis(number), sp.getString("log", "").orEmpty()) }
            val hour = if (album) LIGHTS[0] else growing.trellis.light
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (growing.done) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(growing, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            sp.edit { putInt("trellis", number + 1); putString("log", "") }; number++
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("빈 칸 없이 덮이니 울타리가 포근해요.", "돌아가는 길도 길이에요.", "덩굴은 서두르지 않아요.", "엉킨 것은 끊고 다시 이으면 돼요.", "오늘도 한 곳, 푸르게 덮었어요.")

private class Fly(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float)

@Composable
private fun Play(growing: Growing, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val trellis = growing.trellis; val light = trellis.light
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(growing.done) }
    // The vine under the finger, or -1.
    var held by remember { mutableIntStateOf(-1) }
    // How far the leaves of each joined vine have come out.
    val leaves = remember { FloatArray(trellis.pairs) { if (growing.joined(it)) 1f else 0f } }
    // A whole trellis is too much to lose to a slip of the finger: the first tap on the button asks, the second clears.
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(asking) { if (asking) { delay(3000); asking = false } }
    val flies = remember { ArrayList<Fly>() }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val wide = w > h; val bar = 60 * px; val gap = 20 * px
        val area = if (wide) Rect(gap, bar, w * .58f, h - bar) else Rect(gap, bar + gap, w - gap, h - 210 * px)
        val lattice = remember(w, h) { Lattice(trellis, area, 80 * px) }
        /** How many steps lie between two cells. */
        fun far(a: Int, b: Int) = abs(a % trellis.wide - b % trellis.wide) + abs(a / trellis.wide - b / trellis.wide)

        /** What follows a change to the vines; [joined] when a pair has just been joined. */
        fun changed(joined: Boolean) {
            version++
            if (joined) { sound.place(growing.joins); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else sound.tok(.1f)
        }
        /** The finger is up, or help has drawn: the vines are kept, and a covered trellis is done. */
        fun settled() {
            save(growing.log)
            if (growing.done && !finished) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }

        LaunchedEffect(w, h) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t; time += dt
                for (k in leaves.indices) leaves[k] = if (growing.joined(k)) (leaves[k] + dt * 3f).coerceAtMost(1f) else 0f
                flies.removeAll { f -> f.at += f.speed * dt; f.life -= dt * .14f; f.life <= 0 }
                if (finished && flies.size < 26 && Random.nextFloat() < dt * 5) flies += Fly(Offset(Random.nextFloat() * w, h * (.2f + Random.nextFloat() * .6f)), Offset((Random.nextFloat() - .5f) * 30 * px, -(8 + Random.nextFloat() * 22) * px), 1f, (1.6f + Random.nextFloat() * 2) * px, Random.nextFloat() * 6f)
            }
        }

        val told = when { version < 0 -> ""; finished -> "${trellis.number}번째 울타리를 덩굴로 다 덮었어요"; else -> "꽃 ${trellis.pairs}쌍 중 ${growing.joins}쌍을 이었어요. 빈 칸은 ${trellis.cells - growing.covered}칸이에요" }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = told }.pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                val from = lattice.cellAt(down.position) ?: return@awaitEachGesture
                val before = growing.covered
                val k = growing.grasp(from); if (k < 0) return@awaitEachGesture
                down.consume(); held = k; asking = false
                if (growing.covered != before) changed(false) else version++
                // Also a stroke that is broken off, by a turn of the screen for one, is kept.
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        // Where the finger is lifted counts too: a quick stroke over one cell may be reported by nothing else.
                        val to = lattice.cellAt(change.position, 1.5f) ?: if (change.pressed) continue else break
                        // The vine follows the finger cell by cell, also where the finger has skipped some: always to a cell nearer to it,
                        // and of two such cells rather back along itself or into a bare one than across another vine.
                        for (step in 0 until 12) {
                            val tip = growing.vine(k).lastOrNull() ?: break; if (tip == to) break
                            val was = growing.joined(k)
                            trellis.around(tip).filter { far(it, to) < far(tip, to) }
                                .sortedWith(compareBy({ growing.at(it).let { o -> if (o == k) 0 else if (o < 0) 1 else 2 } }, { (lattice.at(it) - change.position).getDistanceSquared() }))
                                .firstOrNull { growing.draw(k, it) } ?: break
                            changed(growing.joined(k) && !was)
                        }
                        if (!change.pressed) break
                    }
                } finally { held = -1; version++; settled() }
            }
        }) {
            time; version
            val c = lattice.cell
            fence(lattice, light)
            for (k in 0 until trellis.pairs) vine(lattice, growing.vine(k), k, growing.joined(k), leaves[k])
            for (cell in 0 until trellis.cells) { val k = trellis.flower[cell]; if (k >= 0) flower(k, lattice.at(cell), c * if (growing.joined(k)) .37f + .015f * sin(time * 2.2f + k) else .33f) }
            // The tip of a vine that is still on its way, larger under the finger.
            for (k in 0 until trellis.pairs) {
                val v = growing.vine(k); if (v.size < 2 || growing.joined(k)) continue
                val at = lattice.at(v.last())
                if (k == held) drawCircle(petal(k).copy(alpha = .28f), c * .46f, at)
                drawCircle(Color.White, c * .17f, at); drawCircle(petal(k), c * .11f, at)
            }
            if (held >= 0 && growing.vine(held).size == 1) drawCircle(petal(held).copy(alpha = .28f), c * .5f, lattice.at(growing.vine(held)[0]))
            for (f in flies) { val a = (f.life * 3).coerceAtMost(1f) * (.5f + .5f * sin(time * 4f + f.beat)); drawCircle(Color(0xFFFFD98A).copy(alpha = .25f * a), f.size * 3.2f, f.at); drawCircle(Color(0xFFFFF6DC).copy(alpha = a), f.size, f.at) }
        }
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${trellis.number}번째 울타리", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = light.ink)
            Text(if (version >= 0) "${growing.joins}/${trellis.pairs}쌍 · ${light.name}" else "", Modifier.weight(1f).padding(start = 10.dp), color = light.ink, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", light.ink, setSound)
            Tool(Icons.Outlined.GridView, "덮은 울타리 보기", light.ink, album)
        }
        if (!finished) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (asking) "한 번 더 누르면 모두 걷혀요"
                else if (version >= 0 && growing.joins == trellis.pairs) "덩굴이 닿지 않은 칸이 남았어요. 다른 길로 돌아가 보세요"
                else if (trellis.number < 3) "같은 꽃 두 송이를 끌어서 이어요. 울타리를 빈 칸 없이 덮으면 돼요"
                else if (trellis.number < 6) "다른 덩굴을 가로지르면 그 덩굴은 거기서 끊겨요" else "", Modifier.weight(1f).padding(start = 4.dp), color = light.ink)
            Tool(Icons.Outlined.Refresh, if (asking) "한 번 더 누르면 모두 걷혀요" else "모두 걷어 내기", light.ink) { if (held < 0 && growing.covered > 0) { if (asking) { growing.clear(); version++; sound.tok(.18f); save(growing.log) }; asking = !asking } }
            Tool(Icons.Outlined.Lightbulb, "한 줄기 이어 주기", light.ink) { asking = false; if (held < 0 && growing.hint()) { changed(true); settled() } }
        }
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).fillMaxWidth(if (wide) .42f else 1f), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text("덩굴 ${trellis.pairs}줄기가\n울타리를 덮었어요", color = light.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text(WORDS[trellis.number % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = light.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(light.ink, light.ground)) { Text("다음 울타리로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Light, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 덮은 울타리가\n없어요" else "덩굴 덮인 울타리\n${done}곳", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Trellis, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Trellis(i).let { it to portrait(it) } } }
            val light = card?.first?.light ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 울타리" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${light.name}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Light) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
