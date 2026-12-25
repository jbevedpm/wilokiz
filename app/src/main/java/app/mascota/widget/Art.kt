package app.mascota.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Typeface

/** The drawings, all made by tools/arte.py. */
class Art private constructor(context: Context) {
    private val assets = context.assets
    private val sheets = object : LinkedHashMap<String, Bitmap>(8, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Bitmap>) = size > 6
    }
    private val backgrounds = object : LinkedHashMap<String, Bitmap>(8, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Bitmap>) = size > 5
    }
    private val things = load("cosas")
    private val thingIndex = lines("cosas").withIndex().associate { it.value to it.index }
    private val anchors = lines("anclas").associate { l -> l.split(" ").let { "${it[0]} ${it[1]}" to Point(it[2].toInt(), it[3].toInt()) } }
    val font: Typeface = Typeface.createFromAsset(assets, "Jersey10-Regular.ttf")
    private val src = Rect()
    private val dst = Rect()

    private fun load(name: String): Bitmap = assets.open("arte/$name.png").use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!
    }

    private fun lines(name: String) = assets.open("arte/$name.txt").bufferedReader().readLines().filter { it.isNotBlank() }

    private val decors = HashMap<String, Bitmap>()
    fun decor(name: String): Bitmap = decors.getOrPut(name) { load("deco_$name") }

    fun background(name: String): Bitmap = backgrounds.getOrPut(name) { load("fondo_$name") }

    /** Draws a frame of the pet. x and y are the top left corner. */
    fun pet(c: Canvas, pet: Pet, frame: String, x: Int, y: Int, flip: Boolean) {
        val key = "${pet.species.id}${pet.color}${pet.stage.letter}"
        val sheet = sheets.getOrPut(key) { load(key) }
        val i = FRAMES.indexOf(frame)
        src.set(i % 10 * PET, i / 10 * PET, i % 10 * PET + PET, i / 10 * PET + PET)
        c.save()
        if (flip) { c.translate((2 * x + PET).toFloat(), 0f); c.scale(-1f, 1f) }
        dst.set(x, y, x + PET, y + PET)
        c.drawBitmap(sheet, src, dst, null)
        val hat = pet.hat
        if (hat != null && !frame.startsWith("sleep")) anchors["$key $frame"]?.let { thing(c, hat.id, x + it.x - 7, y + it.y - 14) }
        c.restore()
    }

    /** Where a hat goes, from the top left corner of the frame. */
    fun head(pet: Pet, frame: String): Point = anchors.getValue("${pet.species.id}${pet.color}${pet.stage.letter} $frame")

    fun thing(c: Canvas, name: String, x: Int, y: Int, paint: Paint? = null) {
        val i = thingIndex.getValue(name)
        src.set(i % 8 * 16, i / 8 * 16, i % 8 * 16 + 16, i / 8 * 16 + 16)
        dst.set(x, y, x + 16, y + 16)
        c.drawBitmap(things, src, dst, paint)
    }

    fun icon(care: Care, pet: Pet) = when (care) {
        Care.FEED -> when (pet.species) { Species.FISH -> "frasco"; Species.CAPYBARA -> "pasto"; Species.PONY -> "manzana"; Species.CLOUD -> "pila"; else -> "comer" }
        Care.PLAY -> when (pet.species) { Species.CAT -> "ovillo"; Species.FISH -> "burbujas"; else -> "jugar" }
        Care.CLEAN -> when (pet.species) { Species.CAT -> "limpiar"; Species.FISH -> "agua"; else -> "banar" }
        Care.WALK -> "pasear"
        Care.CUDDLE -> "mimos"
        Care.SLEEP -> if (pet.asleep) "despertar" else "dormir"
        Care.CURE -> "curar"
        Care.TRICK -> "estrella"
        Care.PARTY -> "torta"
    }

    /** A button in low resolution: the icon, and under it how the pet is doing with that need. */
    fun button(pet: Pet, care: Care, w: Int, h: Int, pressed: Boolean): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val wanted = pet.wish == care
        val face = if (wanted) 0xFFFFE9A8.toInt() else 0xFFF6F1E7.toInt()
        val push = if (pressed) 1 else 0
        block(c, 0, 0, w, h, OUTLINE)
        block(c, 1, 1, w - 2, h - 2, if (pressed) face else shade(face, .72f))
        block(c, 1, 1, w - 2, h - 4, face)
        thing(c, icon(care, pet), (w - 16) / 2, (h - 9 - 16) / 2 + 1 + push)
        val need = care.need
        if (need != null) bar(c, 4, h - 8 + push, w - 8, pet[need])
        return b
    }

    private fun bar(c: Canvas, x: Int, y: Int, w: Int, level: Double) {
        fill.color = OUTLINE; c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), y + 4f, fill)
        fill.color = 0xFF8A7F92.toInt(); c.drawRect(x + 1f, y + 1f, x + w - 1f, y + 3f, fill)
        fill.color = when { level >= 60 -> 0xFF4CC35A.toInt(); level >= Pet.LOW -> 0xFFF5B62E.toInt(); else -> 0xFFE8483F.toInt() }
        val full = Math.ceil((w - 2) * level / 100).toFloat()
        c.drawRect(x + 1f, y + 1f, x + 1 + full, y + 3f, fill)
    }

    companion object {
        const val PET = 48
        val FRAMES = listOf("idle0", "idle1", "idle2", "happy0", "happy1", "sad0", "sad1", "eat0", "eat1", "sleep0", "sleep1",
            "sick0", "sick1", "no0", "no1", "yawn", "walk0", "walk1", "walk2", "walk3", "paw0", "paw1")
        val OUTLINE = 0xFF32243A.toInt()
        private val fill = Paint()
        private var instance: Art? = null

        fun get(context: Context) = instance ?: Art(context.applicationContext).also { instance = it }

        /** A rectangle with its corners missing. */
        fun block(c: Canvas, x: Int, y: Int, w: Int, h: Int, color: Int) {
            fill.color = color
            c.drawRect(x + 1f, y.toFloat(), x + w - 1f, (y + h).toFloat(), fill)
            c.drawRect(x.toFloat(), y + 1f, (x + w).toFloat(), y + h - 1f, fill)
        }

        fun shade(color: Int, by: Float) = Color.rgb((Color.red(color) * by).toInt(), (Color.green(color) * by).toInt(), (Color.blue(color) * by).toInt())

        /** The plastic around the screen. */
        fun shell(species: Species) = when (species) {
            Species.DOG -> 0xFFE8705A.toInt()
            Species.CAT -> 0xFF8676CF.toInt()
            Species.FISH -> 0xFF3A97D8.toInt()
            Species.CAPYBARA -> 0xFF67A750.toInt()
            Species.PONY -> 0xFFD0843E.toInt()
            Species.CLOUD -> 0xFF2F9C98.toInt()
        }
    }
}
