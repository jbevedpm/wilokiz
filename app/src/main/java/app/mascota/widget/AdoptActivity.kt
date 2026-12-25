package app.mascota.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Choosing an animal, its breed, its colour and its name. Also changes the looks of the one at home. */
class AdoptActivity : Activity() {
    private lateinit var art: Art
    private lateinit var scene: SceneView
    private lateinit var species: TextView
    private lateinit var breedRow: LinearLayout
    private lateinit var breed: TextView
    private lateinit var colors: LinearLayout
    private lateinit var root: ScrollView
    private lateinit var field: EditText
    private val restyling by lazy { intent.getBooleanExtra(RESTYLE, false) }
    /** To choose, it's shown grown up; to change its looks, as it is now. */
    private var age = Stage.ADULT.days
    private var pet = sample(Species.DOG, 0)
    private val density by lazy { resources.displayMetrics.density }

    private fun dp(v: Int) = (v * density).toInt()
    private fun sample(species: Species, color: Int) = Pet(species, color, "", System.currentTimeMillis()).also { it.awakeUntil = Long.MAX_VALUE / 2; it.growth = age }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        art = Art.get(this)
        val mine = Home.get(this).pet()
        if (restyling && mine != null) age = mine.growth
        if (state != null) pet = sample(Species.of(state.getString("especie", "perro")), state.getInt("color"))
        if (restyling && mine == null) return finish()
        if (state == null && restyling) pet = sample(mine!!.species, mine.color)
        scene = SceneView(this, { pet }, null)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(16), dp(20), dp(16), dp(20)) }
        column.addView(text(34f).apply { text = if (restyling) "¿Cómo es ${mine!!.name}?" else "¿Quién te va a acompañar?"; gravity = Gravity.CENTER })
        val screen = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(Art.OUTLINE); cornerRadius = 20 * density }
            setPadding(dp(9), dp(9), dp(9), dp(9)); addView(scene, FrameLayout.LayoutParams(-1, dp(235)))
        }
        column.addView(screen, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14); bottomMargin = dp(12) })
        val chooser = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        species = text(32f).apply { gravity = Gravity.CENTER }
        chooser.addView(key("◄", "Anterior") { turn(-1) }, LinearLayout.LayoutParams(dp(60), dp(52)))
        chooser.addView(species, LinearLayout.LayoutParams(0, -2, 1f))
        chooser.addView(key("►", "Siguiente") { turn(1) }, LinearLayout.LayoutParams(dp(60), dp(52)))
        if (!restyling) column.addView(chooser)
        breedRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        breed = text(28f).apply { gravity = Gravity.CENTER }
        breedRow.addView(key("◄", "Raza anterior") { turnBreed(-1) }, LinearLayout.LayoutParams(dp(60), dp(48)))
        breedRow.addView(breed, LinearLayout.LayoutParams(0, -2, 1f))
        breedRow.addView(key("►", "Raza siguiente") { turnBreed(1) }, LinearLayout.LayoutParams(dp(60), dp(48)))
        column.addView(breedRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        colors = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(colors, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        field = nameField(this).apply {
            hint = "Ponele un nombre"; gravity = Gravity.CENTER; typeface = art.font; textSize = 28f
            background = GradientDrawable().apply { setColor(0xFFF6F1E7.toInt()); cornerRadius = 10 * density; setStroke(dp(3), Art.OUTLINE) }
            setTextColor(Art.OUTLINE); setHintTextColor(0xFF8A7F92.toInt()); setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnEditorActionListener { _, _, _ -> adopt(); true }
        }
        if (!restyling) column.addView(field, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        if (!restyling) column.addView(text(20f).apply { text = "Llega chiquita y va creciendo con vos"; gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        column.addView(key(if (restyling) "Listo" else "¡Adoptar!", if (restyling) "Listo" else "Adoptar") { if (restyling) restyle() else adopt() }.apply { textSize = 30f; setTextColor(Art.OUTLINE); (background as GradientDrawable).setColor(0xFFFFE27A.toInt()) },
            LinearLayout.LayoutParams(-1, dp(60)).apply { topMargin = dp(14) })
        root = ScrollView(this).apply { isFillViewport = true; addView(column) }
        setContentView(root)
        paint()
    }

    private fun text(size: Float) = TextView(this).apply {
        typeface = art.font; textSize = size; setTextColor(0xFFFFFFFF.toInt()); setShadowLayer(1f, 0f, 1.5f * density, 0x80000000.toInt())
    }

    private fun key(label: String, description: String, action: () -> Unit) = TextView(this).apply {
        text = label; contentDescription = description; gravity = Gravity.CENTER; typeface = art.font; textSize = 24f; setTextColor(0xFFFFFFFF.toInt())
        background = GradientDrawable().apply { setColor(0x40000000); cornerRadius = 12 * density }
        setOnClickListener { action() }
    }

    private fun turn(by: Int) {
        val all = Species.entries
        pet = sample(all[Math.floorMod(pet.species.ordinal + by, all.size)], 0)
        if (Home.get(this).sound) Sounds.hello(pet.species)
        paint()
    }

    private fun paint() {
        val shell = Art.shell(pet.species)
        root.setBackgroundColor(shell)
        window.statusBarColor = Art.shade(shell, .72f); window.navigationBarColor = Art.shade(shell, .72f)
        species.text = pet.species.label
        colors.removeAllViews()
        breedRow.visibility = if (pet.species.breeds.size > 1) View.VISIBLE else View.GONE
        breed.text = pet.look.breed
        val same = pet.species.looks.withIndex().filter { it.value.breed == pet.look.breed }
        for (group in same.chunked(3)) {
            val row = LinearLayout(this)
            for ((i, look) in group) row.addView(key(look.color, look.color) { pet = sample(pet.species, i); paint() }.apply {
                textSize = 21f; maxLines = 1
                isSelected = i == pet.color
                if (isSelected) { setTextColor(Art.OUTLINE); (background as GradientDrawable).setColor(0xFFF6F1E7.toInt()) }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(4), 0, dp(4), dp(6)) })
            colors.addView(row)
        }
    }

    private fun turnBreed(by: Int) {
        val breeds = pet.species.breeds
        val next = breeds[Math.floorMod(breeds.indexOf(pet.look.breed) + by, breeds.size)]
        pet = sample(pet.species, pet.species.looks.indexOfFirst { it.breed == next })
        paint()
    }

    private fun restyle() {
        val home = Home.get(this)
        home.pet()?.let { it.color = pet.color; if (home.sound) Sounds.hello(it.species) }
        home.save()
        finish()
    }

    private fun adopt() {
        val name = field.text.toString().trim()
        if (name.isEmpty()) { field.error = "Le falta el nombre"; field.requestFocus(); return }
        val now = System.currentTimeMillis()
        // It arrives a little hungry and wanting to play, so that there's something to do.
        val new = Pet(pet.species, pet.color, name, now).apply { this[Need.FOOD] = 45.0; this[Need.FUN] = 55.0; this[Need.ENERGY] = 90.0; remember(Event.ADOPTED); seen = 1 }
        val home = Home.get(this)
        home.adopt(new)
        if (home.sound) Sounds.care(Care.CURE, new.species)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    override fun onResume() { super.onResume(); scene.start() }
    override fun onPause() { super.onPause(); scene.stop() }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("especie", pet.species.id); out.putInt("color", pet.color) }

    companion object {
        private const val RESTYLE = "cambiar"

        fun restyle(context: Context) = context.startActivity(Intent(context, AdoptActivity::class.java).putExtra(RESTYLE, true))

        fun nameField(context: Context) = EditText(context).apply {
            id = android.R.id.edit
            filters = arrayOf(InputFilter.LengthFilter(12)); setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; imeOptions = EditorInfo.IME_ACTION_DONE
        }
    }
}
