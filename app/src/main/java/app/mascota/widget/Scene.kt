package app.mascota.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.sin

/** Where the pet is and what it is doing. Only the app moves it about; in the widget it stays in the middle. */
class Actor(var x: Float, var lift: Float = 0f, var left: Boolean = false, var moving: Boolean = false) {
    var ballX = 0f
    var ballY = 0f
}

/** Paints the scene, a few pixels wide, as an old handheld game would. The app and the widget share it. */
class Scene(private val art: Art) {
    private val paint = Paint()
    private val line = Paint().apply { style = Paint.Style.STROKE }
    /** The same that tools/arte.py does to the backgrounds at night. */
    private val night = Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(.36f, 0f, 0f, 0f, 4f, 0f, .4f, 0f, 0f, 6f, 0f, 0f, .62f, 0f, 20f, 0f, 0f, 0f, 1f, 0f))
    }
    private val src = Rect()
    private val dst = Rect()

    /** [t] counts tenths of a second, more or less. Within a show it starts at 0. */
    fun draw(w: Int, h: Int, pet: Pet, show: Home.Show?, t: Int, now: Long, lcd: Boolean, actor: Actor? = null, reuse: Bitmap? = null): Bitmap {
        val b = reuse ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val fish = pet.species == Species.FISH
        val care = show?.care?.takeUnless { show.refused }
        val time = Pet.dayTime(now)
        background(c, w, h, pet, care, time, t, if (actor == null) shift(w) else 0)
        // On the grey screen the background is faint, so that the pet stands out.
        if (lcd) c.drawColor(if (time == DayTime.NIGHT && pet.asleep) 0x59FFFFFF else 0x96FFFFFF.toInt())

        val x = actor?.x?.toInt() ?: (w / 2 + shift(w))
        val top = if (fish) (h - Art.PET) / 2 - 2 + (actor?.lift ?: 0f).toInt() else h - 8 - 47
        if (care != Care.WALK && care != Care.CLEAN) mess(c, w, h, pet, t, if (actor == null) shift(w) else 0)

        val frame = frame(pet, show, t, actor?.moving == true)
        if (care == Care.TRICK) trick(c, w, h, pet, show, x, top, t, actor)
        else if (frame.startsWith("sleep") && fish) art.pet(c, pet, frame, x - 24, h - 8 - 48, actor?.left == true)
        else art.pet(c, pet, frame, x - 24, top, actor?.left == true)

        if (pet[Need.CLEAN] < Pet.LOW && care == null && pet.species != Species.FISH) {
            if (!pet.asleep) { art.thing(c, "suciedad", x - 11, top + 28 + pet.stage.drop / 2) }
            art.thing(c, "mosca", x - 8 + (18 * sin(t * .35)).toInt(), top - 2 + (5 * sin(t * .8)).toInt())
        }
        if (fish && pet[Need.CLEAN] < 60 && care != Care.CLEAN) c.drawColor(((60 - pet[Need.CLEAN]) * 2.3).toInt() shl 24 or 0x5E7A2A)
        val head = top + if (fish) 0 else pet.stage.drop
        effects(c, w, h, pet, show, care, x, head, t, actor)
        if (show == null) wish(c, w, h, pet, x, head, t)
        if (lcd) toLcd(b, w, h)
        return b
    }

    private fun background(c: Canvas, w: Int, h: Int, pet: Pet, care: Care?, time: DayTime, t: Int, shift: Int) {
        if (care == Care.WALK) {
            val b = art.background("parque_" + when (time) { DayTime.DAY -> "dia"; DayTime.EVENING -> "tarde"; DayTime.NIGHT -> "noche" })
            val from = (t * 3 + 20) % b.width
            var x = -from
            while (x < w) { copy(c, b, 0, x, b.width, h); x += b.width }
            return
        }
        val outdoors = pet.species.outdoors
        val name = when {
            time == DayTime.DAY -> "dia"
            // Indoors, the lights are on until the pet goes to sleep.
            time == DayTime.NIGHT && (pet.asleep || outdoors) -> "noche"
            else -> "tarde"
        }
        val wall = pet.decor[Place.WALL]?.let { "${it.id}_" } ?: ""
        val b = art.background("${pet.species.id}_$wall$name")
        val left = (w - b.width) / 2 + shift
        copy(c, b, 0, left, b.width, h)
        // Wider than the drawing: carry on with its reflection.
        for (edge in listOf(left, left + b.width)) if (edge in 1 until w) {
            c.save(); c.translate(2f * edge, 0f); c.scale(-1f, 1f)
            copy(c, b, 0, left, b.width, h); c.restore()
        }
        decorate(c, w, h, pet, name == "noche", w / 2 + shift)
    }

    private fun decorate(c: Canvas, w: Int, h: Int, pet: Pet, dark: Boolean, middle: Int) {
        val how = if (dark) night else null
        // Clear of the text of the widget, and not lost up there on a tall screen.
        pet.decor[Place.GARLAND]?.let {
            val b = art.decor(it.id); val y = maxOf(if (h < 100) 14 else 2, h - 104)
            var x = middle % b.width - b.width
            while (x < w) { c.drawBitmap(b, x.toFloat(), y.toFloat(), if (it == Decor.LIGHTS) null else how); x += b.width }
        }
        for ((place, x) in listOf(Place.LEFT to middle - 54, Place.RIGHT to middle + 22)) pet.decor[place]?.let {
            c.drawBitmap(art.decor(it.id), x.toFloat(), h - 26f - 43, how)
            // The shelf is for the best things found.
            if (it == Decor.SHELF) pet.finds.keys.sortedBy { f -> f.often }.take(2).forEachIndexed { i, f -> art.thing(c, f.id, x + 8, h - 26 - 43 + 8 + i * 16, how) }
        }
        pet.decor[Place.RUG]?.let { c.drawBitmap(art.decor(it.id), middle - 47f, h - 21f, how) }
    }

    private fun copy(c: Canvas, b: Bitmap, from: Int, x: Int, w: Int, h: Int) {
        src.set(from, b.height - h, from + w, b.height); dst.set(x, 0, x + w, h)
        c.drawBitmap(b, src, dst, null)
    }

    private fun frame(pet: Pet, show: Home.Show?, t: Int, moving: Boolean): String = when {
        show != null && show.refused -> if (pet.asleep) "sleep${t / 6 % 2}" else "no${t / 3 % 2}"
        show != null -> when (show.care) {
            Care.FEED -> "eat${t / 2 % 2}"
            Care.PLAY -> if (moving) "walk${t % 4}" else "happy${t / 3 % 2}"
            Care.CLEAN -> if (pet.species == Species.CAT) "idle${t / 4 % 2}" else "happy${t / 6 % 2}"
            Care.WALK -> "walk${t % 4}"
            Care.CUDDLE -> "happy${t / 4 % 2}"
            Care.TRICK, Care.PARTY -> "happy${t / 3 % 2}"
            Care.CURE -> if (t < 14) "eat0" else "happy${t / 3 % 2}"
            Care.SLEEP -> if (!pet.asleep) "happy${t / 4 % 2}" else if (t < 16) "yawn" else "sleep${t / 6 % 2}"
        }
        pet.asleep -> "sleep${t / 6 % 2}"
        pet.sick -> "sick${t / 6 % 2}"
        moving -> "walk${t % 4}"
        pet.verySad -> "sad${t / 6 % 2}"
        pet.mood == Mood.TIRED && t / 4 % 8 == 0 -> "yawn"
        pet.mood == Mood.HAPPY && t / 4 % 20 in 12..15 -> "happy${t / 3 % 2}"
        pet.trait == Trait.PLAYFUL && t / 4 % 20 in 8..9 -> "happy${t / 3 % 2}"
        pet.trait == Trait.CUDDLY && loving(t) -> "happy0"
        pet.trait == Trait.CALM && t / 4 % 20 in 8..13 -> "idle2"
        else -> "idle${IDLE[t / 4 % IDLE.length]}"
    }

    private fun loving(t: Int) = t / 4 % 20 in 12..15

    /** The tricks are made of the same frames, moved about. While it's learning, the first few times go wrong. */
    private fun trick(c: Canvas, w: Int, h: Int, pet: Pet, show: Home.Show, x: Int, top: Int, t: Int, actor: Actor?) {
        val fish = pet.species == Species.FISH
        val left = x - 24
        fun put(frame: String, dx: Int = 0, dy: Int = 0, flip: Boolean = false) = art.pet(c, pet, frame, left + dx, top + dy, flip)
        if (show.clumsy && t >= 12) return put(if (t < 30) "no${t / 3 % 2}" else "idle${t / 4 % 2}")
        if (t >= 36) return put("happy${t / 3 % 2}")
        val drop = if (fish) 0 else pet.stage.drop
        when (show.trick!!) {
            Trick.PAW -> put("paw${t / 3 % 2}")
            Trick.SPIN -> when (t / 2 % 4) { 0 -> put("idle0"); 1 -> put("walk0"); 2 -> put("idle0", flip = true); else -> put("walk0", flip = true) }
            Trick.ROLL -> {
                val k = t / 3 % 4
                c.save()
                // On its side it's taller, so its middle has to be higher.
                val middle = if (fish) top + 24f else if (k % 2 == 0) h - 17f else h - 27f
                c.translate(x + if (fish) 0f else 12 * sin(t * .26).toFloat(), middle)
                c.rotate(90f * k)
                art.pet(c, pet, if (fish) "walk1" else "sleep0", -24, if (fish) -24 else -38, false)
                c.restore()
            }
            Trick.HOOP -> {
                val p = t % 24 / 23f; val back = t / 24 % 2 == 1
                val dx = ((if (back) 1 - p else p) * 52 - 26).toInt()
                val dy = -(14 * sin(p * Math.PI)).toInt()
                val middle = if (fish) top + 24f else h - 38f + drop / 2
                hoop(c, x.toFloat(), middle, 90f)
                put("walk${t / 2 % 4}", dx, dy, back)
                hoop(c, x.toFloat(), middle, 270f)
            }
            Trick.SING -> {
                put(if (t / 4 % 2 == 0) "eat0" else "happy0")
                for (i in 0..2) art.thing(c, "nota", x - 32 + i * 22 + (3 * sin(t * .4 + i)).toInt(), top + drop + 12 - (t * 2 + i * 13) % 34)
            }
            Trick.BUBBLES -> {
                put(if (t / 4 % 2 == 0) "eat0" else "idle0")
                for (i in 0..4) if (t > i * 4) art.thing(c, if (i % 2 == 0) "burbuja" else "burbujita", x + 8 + (4 * sin(t * .3 + i)).toInt() + i * 3, top + 16 - ((t - i * 4) * 3) % 50)
            }
            Trick.BALANCE -> {
                put("idle${t / 4 % 2}")
                val head = art.head(pet, "idle${t / 4 % 2}")
                for (i in 0..2) if (t > i * 6) art.thing(c, "mandarina", left + head.x - 7 + ((i + 1) * 1.3 * sin(t * .4)).toInt(), top + head.y - 14 - i * 9)
            }
            Trick.RAIN -> {
                if (t > 14) c.drawBitmap(art.decor("arcoiris"), x - 42f, h - 54f, null)
                put(if (t / 4 % 2 == 0) "happy0" else "idle0", dy = -10)
                for (i in 0..4) art.thing(c, "gota", x - 24 + i * 9, h - 26 + (t * 3 + i * 7) % 20)
            }
        }
    }

    private fun hoop(c: Canvas, x: Float, y: Float, from: Float) {
        for ((width, color) in listOf(4f to Art.OUTLINE, 2f to 0xFFF2C230.toInt())) {
            line.strokeWidth = width; line.color = color
            c.drawArc(x - 9, y - 25, x + 9, y + 25, from, 180f, false, line)
        }
    }

    private fun mess(c: Canvas, w: Int, h: Int, pet: Pet, t: Int, shift: Int) {
        for (i in 0 until pet.poops) {
            val (x0, y) = poop(i, w, h, pet)
            val x = x0 + shift
            art.thing(c, "caca", x, y)
            if (t / 5 % 3 == i) art.thing(c, "mosca", x + 1, y - 8)
        }
    }

    private fun effects(c: Canvas, w: Int, h: Int, pet: Pet, show: Home.Show?, care: Care?, x: Int, top: Int, t: Int, actor: Actor?) {
        val fish = pet.species == Species.FISH
        val side = if (x < w - 42) 1 else -1
        if (fish) for (i in 0..2) art.thing(c, "burbujita", w / 2 - 44 + i * 37, h - 12 - (t * (2 + i) + i * 29) % (h + 8))
        when (care) {
            Care.FEED -> when {
                fish -> art.thing(c, "escamas", x + 10, minOf(top + 14, -10 + t * 2))
                pet.species == Species.CAPYBARA -> if (t < 24) art.thing(c, "pasto", x + side * 27 - 8, h - 21)
                pet.species == Species.PONY || pet.species == Species.CLOUD -> if (t < 24) art.thing(c, art.icon(Care.FEED, pet), x + side * 27 - 8, h - 22 - t / 3 % 2)
                else -> art.thing(c, if (t < 24) "platolleno" else "plato", x + side * 28 - 8, h - 20)
            }
            Care.PLAY -> {
                val icon = when (pet.species) { Species.CAT -> "ovillo"; Species.FISH -> "burbuja"; else -> "jugar" }
                if (actor != null) art.thing(c, icon, actor.ballX.toInt() - 8, actor.ballY.toInt() - 8)
                else art.thing(c, icon, x + 24, h - 24 - (26 * abs(sin(t * .3))).toInt())
            }
            Care.CLEAN -> if (pet.species == Species.CAT) {
                val tray = w / 2 + 50 + if (actor == null) shift(w) else 0
                art.thing(c, "limpiar", tray + (6 * sin(t * .7)).toInt() - 6, h - 34)
                if (t > 18) art.thing(c, "brillo", tray + 8, h - 36 - t % 4)
            } else if (fish) for (i in 0..5) art.thing(c, if (i % 2 == 0) "burbuja" else "brillo", w / 2 - 52 + i * 18, h - (t * (3 + i % 3) + i * 17) % (h + 16))
            else {
                for ((i, p) in FOAM.withIndex()) if (t / 2 + 2 > i) art.thing(c, "espuma", x - 8 + p.first, top + p.second + (t / 3 + i) % 2)
                for (i in 0..2) art.thing(c, "burbuja", x - 30 + i * 24, h - 20 - (t * 2 + i * 19) % (h - 10))
            }
            Care.CUDDLE -> for (i in 0..2) if (t >= i * 3) art.thing(c, "corazon", x - 28 + i * 20, top + 8 - (t - i * 3) * 2)
            Care.CURE -> if (t < 14) art.thing(c, "jarabe", x + side * 24 - 8, top + 14) else for (i in 0..2) art.thing(c, "brillo", x - 30 + i * 22, top + 4 + (t + i * 5) % 9)
            Care.PARTY -> {
                for (i in 0..13) { paint.color = CONFETTI[i % CONFETTI.size]; val px = (i * 37 + 11) % w; val py = (t * (2 + i % 3) + i * 23) % h; c.drawRect(px.toFloat(), py.toFloat(), px + 2f, py + 2f, paint) }
                if (pet.months > 0) art.thing(c, "torta", x + side * 28 - 8, h - 22)
            }
            else -> Unit
        }
        show?.find?.let { if (care == Care.WALK && t >= 40 || care == Care.PLAY && (t > 45 || actor == null)) art.thing(c, it.id, x + 24, h - 24 - abs(4 - t % 8)) }
        if (show == null && !pet.asleep && pet.months > 0) art.thing(c, "torta", x - side * 28 - 8, h - 22)
        if (show == null && pet.trait == Trait.CUDDLY && loving(t) && (pet.mood == Mood.FINE || pet.mood == Mood.HAPPY)) art.thing(c, "corazon", x + 8, top - 4 - t % 16 / 2)
        if (pet.asleep && (care == null || t > 16)) art.thing(c, "zzz", x + 12 + t / 6 % 2 * 2, (if (fish) h - 62 else top + 10) - t / 6 % 3 * 2)
    }

    /** What it would like, in a bubble. */
    private fun wish(c: Canvas, w: Int, h: Int, pet: Pet, x: Int, top: Int, t: Int) {
        if (pet.asleep) return
        val wish = pet.wish ?: return
        val still = w / 2 + shift(w) == x && h < 100
        val right = x < w - 42
        val bx = if (still) minOf(x + 22, w - 23) else if (right) x + 17 else x - 39
        // In the widget, the text takes the top of the picture.
        val by = maxOf(if (still) 15 else 1, top - 6 + t / 8 % 2)
        Art.block(c, bx, by, 22, 21, Art.OUTLINE)
        Art.block(c, bx + 1, by + 1, 20, 19, 0xFFFFFFFF.toInt())
        art.thing(c, art.icon(wish, pet), bx + 3, by + 2)
        val s = if (right || still) 1 else -1
        val tail = if (right || still) bx + 2 else bx + 19
        for (i in 0..2) { paint.color = Art.OUTLINE; c.drawRect((tail - s * i - 1).toFloat(), by + 19f + i, (tail - s * i + 3).toFloat(), by + 20f + i, paint) }
        paint.color = 0xFFFFFFFF.toInt(); c.drawRect(tail.toFloat(), by + 19f, tail + 2f, by + 21f, paint)
    }

    private var pixels = IntArray(0)

    /** Four shades of grey-green, mixed in a checkerboard. */
    private fun toLcd(b: Bitmap, w: Int, h: Int) {
        if (pixels.size < w * h) pixels = IntArray(w * h)
        b.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in 0 until w * h) {
            val p = pixels[i]
            val light = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8
            val mix = if ((i % w + i / w) % 2 == 0) 14 else -14
            pixels[i] = LCD[((light + mix) / 64).coerceIn(0, 3)]
        }
        b.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    companion object {
        private const val IDLE = "0101010121"
        private val FOAM = listOf(-14 to 30, 12 to 32, -2 to 36, -12 to 2, 10 to 0, 0 to -4)
        private val CONFETTI = intArrayOf(0xFFF0506E.toInt(), 0xFFFFE27A.toInt(), 0xFF4FA8E8.toInt(), 0xFF5DB54A.toInt(), 0xFFF79AD0.toInt())
        private val LCD = intArrayOf(0xFF2C3528.toInt(), 0xFF5F6E50.toInt(), 0xFF98A880.toInt(), 0xFFC6D3A9.toInt())

        /** In a wide widget the pet sits to the right, clear of the text. */
        fun shift(w: Int) = if (w >= 110) w / 9 else 0

        /** Top left corner of each one. */
        fun poop(i: Int, w: Int, h: Int, pet: Pet): Pair<Int, Int> =
            if (pet.species == Species.CAT) w / 2 + 40 + i * 9 to h - 34 - i % 2
            else listOf(w / 2 - 46 to h - 18, w / 2 + 30 to h - 19, w / 2 - 38 to h - 31)[i]
    }
}
