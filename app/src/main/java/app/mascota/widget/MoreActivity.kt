package app.mascota.widget

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What goes with the pet at home: its tricks, what it has found, its album and its place. */
class MoreActivity : Activity() {
    enum class Page(val label: String) { TRICKS("Trucos"), FINDS("Hallazgos"), ALBUM("Álbum"), HOME("Casa") }

    private lateinit var home: Home
    private lateinit var art: Art
    private lateinit var pet: Pet
    private lateinit var column: LinearLayout
    private lateinit var tabs: LinearLayout
    private var scene: SceneView? = null
    private var page = Page.TRICKS
    private var resumed = false
    private val density by lazy { resources.displayMetrics.density }
    private val shell get() = Art.shell(pet.species)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        home = Home.get(this)
        art = Art.get(this)
        pet = home.pet() ?: return finish()
        page = Page.entries[state?.getInt(PAGE) ?: intent.getIntExtra(PAGE, 0)]
        window.statusBarColor = Art.shade(shell, .72f); window.navigationBarColor = Art.shade(shell, .72f)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(shell); setPadding(dp(12), dp(12), dp(12), 0) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(key("◄", "Volver") { finish() }, LinearLayout.LayoutParams(dp(56), dp(48)))
        top.addView(text(32f).apply { text = pet.name; gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(View(this), LinearLayout.LayoutParams(dp(56), 1))
        root.addView(top)
        tabs = LinearLayout(this)
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(20)) }
        root.addView(ScrollView(this).apply { addView(column) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        paint()
    }

    private fun dp(v: Int) = (v * density).toInt()

    private fun text(size: Float, color: Int = 0xFFFFFFFF.toInt()) = TextView(this).apply {
        typeface = art.font; textSize = size; setTextColor(color); includeFontPadding = false
        if (color == 0xFFFFFFFF.toInt()) setShadowLayer(1f, 0f, 1.5f * density, 0x80000000.toInt())
    }

    private fun key(label: String, description: String = label, selected: Boolean = false, action: () -> Unit) = TextView(this).apply {
        text = label; contentDescription = description; gravity = Gravity.CENTER; typeface = art.font; textSize = 21f; maxLines = 1; isSelected = selected
        setTextColor(if (selected) Art.OUTLINE else 0xFFFFFFFF.toInt())
        background = GradientDrawable().apply { setColor(if (selected) PAPER else 0x40000000); cornerRadius = 12 * density }
        setOnClickListener { action() }
    }

    private fun card() = LinearLayout(this).apply {
        background = GradientDrawable().apply { setColor(PAPER); cornerRadius = 12 * density; setStroke(dp(3), Art.OUTLINE) }
        setPadding(dp(12), dp(10), dp(12), dp(10)); gravity = Gravity.CENTER_VERTICAL
    }

    private fun note(what: String) = column.addView(text(21f).apply { text = what; gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(10) })

    private fun image(b: Bitmap, sizeDp: Int): ImageView {
        val times = maxOf(1, dp(sizeDp) / b.width)
        return ImageView(this).apply { setImageBitmap(Bitmap.createScaledBitmap(b, b.width * times, b.height * times, false)) }
    }

    private fun paint() {
        scene?.stop(); scene = null
        tabs.removeAllViews()
        for (p in Page.entries) tabs.addView(key(p.label, selected = p == page) { page = p; paint() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        column.removeAllViews()
        when (page) { Page.TRICKS -> tricks(); Page.FINDS -> finds(); Page.ALBUM -> album(); Page.HOME -> decorate() }
    }

    // ---------------------------------------------------------------- pages

    private fun tricks() {
        note(when {
            pet.trait != null -> "${pet.trait!!.label}, ${pet.trait!!.why}"
            pet.stage == Stage.BABY -> "Su carácter depende de su crianza"
            else -> "Su carácter se está formando"
        })
        for (trick in pet.tricks) {
            val times = minOf(Trick.TIMES, pet.practice[trick] ?: 0)
            val age = Trick.age(pet.species, trick)
            val ready = age <= pet.stage
            val row = card()
            val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            words.addView(text(28f, Art.OUTLINE).apply { text = trick.label })
            words.addView(text(20f, FADED).apply {
                text = when { !ready -> if (age == Stage.YOUNG) "Cuando sea joven" else "Cuando sea grande"; times >= Trick.TIMES -> "¡Ya le sale!"; else -> "Practicó $times de ${Trick.TIMES} veces" }
            })
            val bar = LinearLayout(this).apply { setPadding(0, dp(6), 0, 0) }
            for (i in 0 until Trick.TIMES) bar.addView(View(this).apply { background = GradientDrawable().apply { setColor(if (i < times) 0xFF4CC35A.toInt() else 0xFFD8D0C4.toInt()); setStroke(dp(2), Art.OUTLINE) } },
                LinearLayout.LayoutParams(dp(22), dp(12)).apply { marginEnd = dp(3) })
            words.addView(bar)
            row.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
            if (ready) row.addView(key(if (times >= Trick.TIMES) "¡Dale!" else "Practicar", "${if (times >= Trick.TIMES) "Hacer" else "Practicar"} ${trick.label}") {
                val answer = home.trick(trick)
                if (answer != null && home.sound) when { !answer.done -> Sounds.refuse(); times + 1 == Trick.TIMES -> Sounds.care(Care.CURE, pet.species); else -> Sounds.care(Care.TRICK, pet.species) }
                // To see it, back to the toy.
                finish()
            }.apply { (background as GradientDrawable).setColor(Art.shade(shell, .8f)) }, LinearLayout.LayoutParams(dp(112), dp(50)))
            else row.addView(image(thing("candado"), 40))
            column.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
    }

    private fun thing(id: String, paint: Paint? = null) = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).also { art.thing(Canvas(it), id, 0, 0, paint) }

    private fun finds() {
        note("${pet.finds.size} de ${Find.entries.size}. " + if (Care.WALK in pet.species.cares) "Sacá a pasear a ${pet.name} para encontrar más" else "Jugá con ${pet.name} para que encuentre más")
        val shadow = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, 176f, 0f, 0f, 0f, 0f, 166f, 0f, 0f, 0f, 0f, 156f, 0f, 0f, 0f, 1f, 0f))) }
        for (group in Find.entries.chunked(3)) {
            val row = LinearLayout(this)
            for (f in group) {
                val count = pet.finds[f] ?: 0
                val gives = Decor.entries.firstOrNull { it.needs == f && it.fits(pet.species) }
                row.addView(card().apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(4), dp(10), dp(4), dp(8))
                    addView(image(thing(f.id, if (count > 0) null else shadow), 64))
                    addView(text(21f, Art.OUTLINE).apply { text = if (count > 0) f.label else "???"; gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(6), 0, 0) })
                    addView(text(17f, FADED).apply { text = when { count == 0 -> if (f.often == 1) "Muy raro" else " "; count == 1 -> "1 vez"; else -> "$count veces" }; gravity = Gravity.CENTER })
                    if (count > 0 && gives != null) { isClickable = true; setOnClickListener { Toast.makeText(context, "Con esto ganó algo para la casa: ${gives.label.lowercase()}", Toast.LENGTH_SHORT).show() } }
                }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            }
            column.addView(row, LinearLayout.LayoutParams(-1, dp(138)).apply { bottomMargin = dp(8) })
        }
    }

    private fun album() {
        column.addView(key("Sacarle una foto ahora") {
            if (pet.album.count { it.event == Event.PHOTO } >= MOST_PHOTOS) Toast.makeText(this, "El álbum está lleno. Tocá una foto para sacarla", Toast.LENGTH_LONG).show()
            else {
                home.pet(); pet.remember(Event.PHOTO); pet.seen = pet.album.size; home.save()
                if (home.sound) Sounds.tap()
                paint()
            }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(12) })
        val date = SimpleDateFormat("d/M/yyyy", Locale.ROOT)
        for (group in pet.album.sortedByDescending { it.time }.chunked(2)) {
            val row = LinearLayout(this)
            for (m in group) row.addView(card().apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(10), dp(10), dp(8))
                addView(ImageView(context).apply { setImageBitmap(picture(m)); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_XY }, LinearLayout.LayoutParams(-1, -2))
                addView(text(21f, Art.OUTLINE).apply { text = m.title(pet.species); gravity = Gravity.CENTER; maxLines = 2; setPadding(0, dp(8), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
                addView(text(17f, FADED).apply { text = date.format(Date(m.time)); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
                contentDescription = "${m.title(pet.species)}, ${date.format(Date(m.time))}"
                if (m.event == Event.PHOTO) setOnClickListener {
                    AlertDialog.Builder(context).setTitle("¿Sacar esta foto del álbum?").setNegativeButton("No", null).setPositiveButton("Sacarla") { _, _ -> pet.album.remove(m); pet.seen = pet.album.size; home.save(); paint() }.show()
                }
            }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            if (group.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            column.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
    }

    /** Draws a moment again, as it was. */
    private fun picture(m: Moment): Bitmap {
        val then = Pet(pet.species, m.color, pet.name, pet.born)
        then.growth = m.stage.days; then.hat = m.hat; then.time = m.time; then.decor.putAll(m.decor); then.finds.putAll(pet.finds)
        for (n in Need.entries) then[n] = 90.0
        val show = when (m.event) {
            Event.TRICK -> Home.Show(Care.TRICK, false, "", m.time, Trick.entries.firstOrNull { it.name == m.detail })
            Event.GREW, Event.MONTHS -> { if (m.event == Event.MONTHS) then.months = 1; Home.Show(Care.PARTY, false, "", m.time) }
            Event.BOND -> Home.Show(Care.CUDDLE, false, "", m.time)
            else -> null
        }
        val t = when (m.event) { Event.TRICK -> if (show?.trick == Trick.SPIN) 2 else 21; Event.BOND -> 6; else -> 4 }
        val small = Scene(art).draw(76, 66, then, show?.takeIf { it.care != Care.TRICK || it.trick != null }, t, m.time, home.lcd, Actor(38f))
        if (m.event == Event.FIND) art.thing(Canvas(small), m.detail, 57, 46)
        return Bitmap.createScaledBitmap(small, small.width * 5, small.height * 5, false)
    }

    private fun decorate() {
        val view = SceneView(this, { pet }, home).apply { still = true }
        column.addView(FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(Art.OUTLINE); cornerRadius = 20 * density }
            setPadding(dp(9), dp(9), dp(9), dp(9)); addView(view, FrameLayout.LayoutParams(-1, dp(270)))
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        scene = view
        if (resumed) view.start()
        for (place in Decor.places(pet.species)) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            column.addView(box)
            choices(box, place)
        }
        note("Los candados se abren con lo que ${pet.name} va encontrando")
    }

    private fun choices(box: LinearLayout, place: Place) {
        box.removeAllViews()
        box.addView(text(25f).apply { text = place.label; setPadding(dp(4), dp(6), 0, dp(4)) })
        val options = listOf<Decor?>(null) + Decor.entries.filter { place in it.places }
        for (group in options.chunked(4)) {
            val row = LinearLayout(this)
            for (d in group) {
                val open = d?.needs == null || d.needs in pet.finds
                row.addView(key(d?.label ?: if (place == Place.RUG || place == Place.WALL) "Como era" else "Nada", (d?.label ?: "Nada") + if (open) "" else ", con candado", pet.decor[place] == d) {
                    if (!open) Toast.makeText(this, "Para esto tiene que encontrar ${d!!.needs!!.found}", Toast.LENGTH_SHORT).show()
                    else { if (d == null) pet.decor.remove(place) else pet.decor[place] = d; if (home.sound) Sounds.tap(); home.save(); choices(box, place) }
                }.apply { textSize = 19f; if (!open) { alpha = .55f; text = "🔒 ${d!!.label}" ; textSize = 15f } }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(3), 0, dp(3), dp(6)) })
            }
            repeat(4 - group.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
            box.addView(row)
        }
    }

    override fun onResume() { super.onResume(); resumed = true; scene?.start() }
    override fun onPause() { super.onPause(); resumed = false; scene?.stop(); home.save(); Widgets.refresh(this) }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt(PAGE, page.ordinal) }

    companion object {
        private const val PAGE = "pagina"
        private const val MOST_PHOTOS = 24
        private const val PAPER = 0xFFF6F1E7.toInt()
        private const val FADED = 0xFF6F6478.toInt()

        fun open(context: Context, page: Page) = context.startActivity(Intent(context, MoreActivity::class.java).putExtra(PAGE, page.ordinal))
    }
}
