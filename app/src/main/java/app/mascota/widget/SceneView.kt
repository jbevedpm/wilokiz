package app.mascota.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** The screen of the toy: the pet moves about on its own and answers to the finger. */
class SceneView(context: Context, private val pet: () -> Pet?, private val home: Home?) : View(context) {
    private val art = Art.get(context)
    private val scene = Scene(art)
    private val actor = Actor(50f)
    private val grid = Paint().apply { color = 0x24303A22 }
    private val src = Rect()
    private val dst = Rect()
    private var bitmap: Bitmap? = null
    private var unit = 1
    private var w = 100
    private var h = 100
    private var ticks = 0
    private var target = Float.NaN
    private var targetLift = 0f
    private var ballFrom = 0f
    private var ballTo = 0f
    private var ballT = 0
    private var throwing: Home.Show? = null
    private var running = false

    /** Only to look at the place: the pet stays put. */
    var still = false

    /** Called when the finger strokes the pet. */
    var onStroke: () -> Unit = {}
    var onPoop: () -> Unit = {}
    /** Called ten times a second. */
    var onTick: () -> Unit = {}

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            ticks++
            onTick()
            pet()?.let(::live)
            invalidate()
            postDelayed(this, TICK)
        }
    }

    fun start() { if (!running) { running = true; post(tick) } }
    fun stop() { running = false; removeCallbacks(tick) }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
    }

    override fun onSizeChanged(width: Int, height: Int, oldW: Int, oldH: Int) {
        if (width == 0 || height == 0) return
        unit = maxOf(1, width / LOGICAL_WIDTH, (height + MAX_HEIGHT - 1) / MAX_HEIGHT)
        // A pixel more than fits, so that no edge is left empty.
        w = (width + unit - 1) / unit
        h = minOf(MAX_HEIGHT, (height + unit - 1) / unit)
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        actor.x = w / 2f
        target = Float.NaN
    }

    private fun show(): Home.Show? = home?.show?.takeUnless { it.over(System.currentTimeMillis()) }

    private fun live(pet: Pet) {
        val show = show()
        val fish = pet.species == Species.FISH
        actor.moving = false
        if (still) return
        if (show != null && show.care == Care.PLAY && !show.refused) return chase(pet, show)
        throwing = null
        if (show != null) {
            if (show.care == Care.WALK && !show.refused) { actor.x = w / 2f - 8; actor.left = false }
            return
        }
        if (pet.asleep || pet.sick) return
        // Now and then it does one of its tricks because it feels like it.
        if (home != null && Random.nextInt(450) == 0 && (pet.mood == Mood.FINE || pet.mood == Mood.HAPPY)) pet.known.randomOrNull()?.let {
            home.show = Home.Show(Care.TRICK, false, "¡Mirá lo que hace!", System.currentTimeMillis(), it); return
        }
        if (target.isNaN() && !pet.verySad && Random.nextInt((if (fish) 18 else 45) * when (pet.trait) { Trait.PLAYFUL -> 1; Trait.CALM -> 4; else -> 2 } / 2) == 0) {
            target = 26f + Random.nextInt(maxOf(1, w - 52))
            targetLift = Random.nextInt(-1, 2) * maxOf(0f, (h - 70) / 3f)
        }
        if (!target.isNaN()) move(target, if (fish) 2.2f else 1.8f)
        if (fish && abs(targetLift - actor.lift) > 1) actor.lift += if (targetLift > actor.lift) .7f else -.7f
    }

    private fun move(to: Float, speed: Float) {
        val d = to - actor.x
        if (abs(d) <= speed) { actor.x = to; target = Float.NaN; return }
        actor.left = d < 0
        actor.x += if (d < 0) -speed else speed
        actor.moving = true
    }

    private fun chase(pet: Pet, show: Home.Show) {
        val floor = if (pet.species == Species.FISH) h / 2f + actor.lift else h - 14f
        if (throwing !== show) { throwing = show; throwTo(if (actor.x < w / 2) w - 24f else 24f) }
        ballT++
        val t = minOf(1f, ballT / 9f)
        actor.ballX = ballFrom + (ballTo - ballFrom) * t
        actor.ballY = floor - (if (t < 1) 34 * sin(t * Math.PI).toFloat() else 3 * abs(sin(ballT * .4)).toFloat())
        val side = if (actor.ballX > actor.x) -20 else 20
        if (ballT > 4 && abs(actor.ballX - actor.x) > 23) move((actor.ballX + side).coerceIn(20f, w - 20f), 5f)
        else if (ballT > 24) throwTo(if (actor.x < w / 2) w - 14f - Random.nextInt(20) else 14f + Random.nextInt(20))
    }

    private fun throwTo(x: Float) { ballFrom = actor.x; ballTo = x.coerceIn(10f, w - 10f); ballT = 0 }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val pet = pet() ?: return false
        if (home == null || still || e.actionMasked != MotionEvent.ACTION_DOWN && e.actionMasked != MotionEvent.ACTION_MOVE) return true
        val x = e.x / unit; val y = e.y / unit
        val show = show()
        if (e.actionMasked == MotionEvent.ACTION_DOWN && show == null) for (i in pet.poops - 1 downTo 0) {
            val (px, py) = Scene.poop(i, w, h, pet)
            if (x >= px - 3 && x < px + 19 && y >= py - 3 && y < py + 19) { onPoop(); return true }
        }
        val middle = if (pet.species == Species.FISH && !pet.asleep) h / 2f + actor.lift else h - 28f
        val touching = abs(x - actor.x) < 22 && abs(y - middle) < 24
        when {
            show?.care == Care.PLAY && !show.refused -> if (e.actionMasked == MotionEvent.ACTION_DOWN) throwTo(x)
            touching -> if (show == null) onStroke()
            e.actionMasked == MotionEvent.ACTION_DOWN && show == null -> { target = x.coerceIn(24f, w - 24f); targetLift = (y - h / 2f).coerceIn(-h / 4f, h / 4f) }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val pet = pet() ?: return
        val b = bitmap ?: return
        val now = System.currentTimeMillis()
        val show = show()
        val lcd = home?.lcd == true
        scene.draw(w, h, pet, show, if (show != null) ((now - show.start) / TICK).toInt() else ticks, now, lcd, actor, b)
        src.set(0, 0, w, h); dst.set(0, height - h * unit, w * unit, height)
        c.drawBitmap(b, src, dst, null)
        if (lcd) {
            for (x in 1 until w) c.drawRect((x * unit - 1).toFloat(), 0f, (x * unit).toFloat(), height.toFloat(), grid)
            for (y in 1 until h) c.drawRect(0f, (dst.top + y * unit - 1).toFloat(), width.toFloat(), (dst.top + y * unit).toFloat(), grid)
        }
    }

    companion object {
        const val TICK = 100L
        private const val LOGICAL_WIDTH = 108
        private const val MAX_HEIGHT = 176
    }
}
