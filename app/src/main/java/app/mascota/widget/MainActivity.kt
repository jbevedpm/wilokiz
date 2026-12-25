package app.mascota.widget

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var home: Home
    private lateinit var art: Art
    private lateinit var scene: SceneView
    private lateinit var name: TextView
    private lateinit var about: TextView
    private lateinit var message: TextView
    private lateinit var rows: List<LinearLayout>
    private var buttons = emptyList<CareButton>()
    private var built: Species? = null
    private var shown = ""
    private var resumed = false
    private val density by lazy { resources.displayMetrics.density }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        home = Home.get(this)
        art = Art.get(this)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        val pet = home.pet()
        if (pet == null) { startActivity(Intent(this, AdoptActivity::class.java)); finish(); return }
        if (built != pet.species) build(pet.species)
        shown = ""
        update()
        scene.start()
        Reminders.clear(this)
        if (pet.askAge) askAge(pet)
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        if (built != null) scene.stop()
        home.save()
        Widgets.refresh(this)
    }

    // ---------------------------------------------------------------- the toy

    private fun dp(v: Int) = (v * density).toInt()

    private fun label(size: Float, color: Int = 0xFFFFFFFF.toInt()) = TextView(this).apply {
        typeface = art.font; textSize = size; setTextColor(color); includeFontPadding = false
        if (color == 0xFFFFFFFF.toInt()) setShadowLayer(1f, 0f, 1.5f * density, 0x80000000.toInt())
    }

    private fun build(species: Species) {
        if (built != null) scene.stop()
        built = species
        val shell = Art.shell(species)
        window.statusBarColor = Art.shade(shell, .72f)
        window.navigationBarColor = Art.shade(shell, .72f)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(lighten(shell), shell, Art.shade(shell, .78f)))
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        name = label(38f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        about = label(18f)
        titles.addView(name); titles.addView(about)
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(iconButton("menu", "Menú") { menu() }, LinearLayout.LayoutParams(dp(52), dp(52)))
        root.addView(header)

        scene = SceneView(this, { home.pet() }, home)
        scene.contentDescription = "Tu mascota. Tocala para hacerle mimos"
        scene.onStroke = { care(Care.CUDDLE) }
        scene.onPoop = { home.pet()?.pickUpPoop(); home.save(); if (home.sound) Sounds.tap(); update() }
        scene.onTick = { update() }
        val screen = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(Art.OUTLINE); cornerRadius = 20 * density; setStroke(dp(2), Art.shade(shell, .6f)) }
            setPadding(dp(9), dp(9), dp(9), dp(9))
            addView(scene, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        }
        root.addView(screen, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })

        message = label(24f, 0xFF2B3326.toInt()).apply {
            gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            background = GradientDrawable().apply { setColor(0xFFC6D3A9.toInt()); cornerRadius = 8 * density; setStroke(dp(3), Art.OUTLINE) }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(message, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(10) })

        val links = LinearLayout(this)
        for (page in MoreActivity.Page.entries) links.addView(link(page), LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        root.addView(links, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        rows = List(2) { LinearLayout(this).also { row -> root.addView(row, LinearLayout.LayoutParams(-1, dp(92)).apply { topMargin = dp(4) }) } }
        val count = species.cares.size + 1
        buttons = List(count) { i ->
            CareButton(this).also { rows[if (i < 3) 0 else 1].addView(it, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(5), 0, dp(5), 0) }) }
        }
        setContentView(root)
    }

    private fun link(page: MoreActivity.Page) = label(21f).apply {
        text = page.label; gravity = Gravity.CENTER; maxLines = 1
        background = GradientDrawable().apply { setColor(0x40000000); cornerRadius = 12 * density }
        setOnClickListener { MoreActivity.open(this@MainActivity, page) }
    }

    /** For the pets that were adopted when they didn't grow up yet. */
    private fun askAge(pet: Pet) {
        AlertDialog.Builder(this).setTitle("¡Ahora las mascotas crecen!")
            .setMessage("¿${pet.name} vuelve a ser ${pet.species.let { Stage.BABY.label(it).lowercase() }} y crece con vos, o ya es grande?\n\nEn los dos casos conserva el nombre, el cariño y sus cosas.")
            .setCancelable(false)
            .setPositiveButton("Que crezca conmigo") { _, _ -> pet.growth = 0.0; grown(pet) }
            .setNegativeButton("Ya es grande") { _, _ -> grown(pet) }.show()
    }

    private fun grown(pet: Pet) {
        pet.askAge = false
        // The picture of the first day has to agree with the answer.
        pet.album.firstOrNull { it.event == Event.ADOPTED }?.let { pet.album[pet.album.indexOf(it)] = Moment(it.event, it.time, pet.stage, it.color, it.hat) }
        home.save(); shown = ""; update()
    }

    private fun lighten(c: Int) = android.graphics.Color.rgb(
        android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) / 4,
        android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) / 4,
        android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) / 4)

    private fun iconButton(icon: String, label: String, action: () -> Unit) = ImageView(this).apply {
        val b = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        Art.block(c, 0, 0, 20, 20, 0x4D000000)
        art.thing(c, icon, 2, 2)
        val unit = maxOf(1, (52 * density / 20).toInt())
        setImageBitmap(Bitmap.createScaledBitmap(b, 20 * unit, 20 * unit, false))
        contentDescription = label
        setOnClickListener { action() }
    }

    /** Called often; only touches the views when something changed. */
    private fun update() {
        val now = System.currentTimeMillis()
        val pet = home.pet(now) ?: return
        if (resumed && home.celebrate(now) && home.sound) Sounds.care(Care.PARTY, pet.species)
        val show = home.show?.takeUnless { it.over(now) }
        val text = show?.textAt(now) ?: pet.status
        val key = "$text ${pet.stage} ${pet.name} ${pet.bond} ${pet.asleep} ${pet.sick} ${pet.wish} ${pet.species.needs.map { pet[it].toInt() }}"
        if (key == shown) return
        shown = key
        if (name.text.toString() != pet.name) name.text = pet.name
        about.text = "${pet.stage.label(pet.species)} · ${pet.ageText(now)} · ${pet.bondText}"
        if (message.text.toString() != text) message.text = text
        pet.cares.forEachIndexed { i, care ->
            buttons[i].set(careLabel(pet, care), care.need?.let { "${pet[it].toInt()} por ciento" } ?: "") { w, h, down -> art.button(pet, care, w, h, down) }
            buttons[i].setOnClickListener { care(care) }
        }
        buttons.last().set("Vestir", "") { w, h, down ->
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            Art.block(c, 0, 0, w, h, Art.OUTLINE); Art.block(c, 1, 1, w - 2, h - 2, 0xFFB1AEA6.toInt()); Art.block(c, 1, 1, w - 2, h - 4, 0xFFF6F1E7.toInt())
            art.thing(c, (pet.hat ?: Hat.BOW).id, (w - 16) / 2, (h - 16) / 2 - 1 + (if (down) 1 else 0)); b
        }
        buttons.last().setOnClickListener { dress() }
    }

    private fun care(care: Care) {
        // Let the walk and the game finish, but anything else can follow at once.
        val now = System.currentTimeMillis()
        val pet = home.pet(now) ?: return
        val showing = home.show?.takeUnless { it.over(now) || it.refused }
        if (showing != null && showing.care == care && care != Care.SLEEP) return
        val answer = home.care(care, now) ?: return
        if (home.sound) if (answer.done) Sounds.care(care, pet.species) else Sounds.refuse()
        update()
    }

    // ---------------------------------------------------------------- menus

    private fun dress() {
        val pet = home.pet() ?: return
        val now = System.currentTimeMillis()
        val hats = Hat.entries.filter { it.inSeason(now) || pet.hat == it }
        val labels = listOf("Nada") + hats.map { if (pet.bond >= it.bond) it.label else "${it.label} (cuando te quiera más)" }
        AlertDialog.Builder(this).setTitle("¿Qué se pone ${pet.name}?")
            .setSingleChoiceItems(labels.toTypedArray(), hats.indexOf(pet.hat) + 1) { d, i ->
                val hat = hats.getOrNull(i - 1)
                if (hat != null && pet.bond < hat.bond) Toast.makeText(this, "Se gana con cuidados y mimos", Toast.LENGTH_SHORT).show()
                else { pet.hat = hat; home.save(); if (home.sound) Sounds.hello(pet.species) }
                d.dismiss()
            }.setNegativeButton("Cerrar", null).show()
    }

    private fun menu() {
        val pet = home.pet() ?: return
        val items = listOf<Pair<String, () -> Unit>>(
            "Poner el widget en la pantalla" to ::pin,
            "Mis mascotas" to ::family,
            "Cambiarle el nombre a ${pet.name}" to ::rename,
            "Cambiarle ${if (pet.species.breeds.size > 1) "la raza o el color" else "el color"}" to { AdoptActivity.restyle(this) },
            (if (home.lcd) "Pantalla a color" else "Pantalla gris, como las de antes") to { home.lcd = !home.lcd; Widgets.refresh(this) },
            (if (home.sound) "Apagar el sonido" else "Prender el sonido") to { home.sound = !home.sound },
            (if (home.reminders) "No avisarme más" else "Avisarme cuando necesite algo") to ::toggleReminders,
            "Cómo se juega" to ::help,
        )
        AlertDialog.Builder(this).setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun pin() {
        val options = arrayOf("Grande, con todos los botones", "Chico")
        AlertDialog.Builder(this).setTitle("¿Cuál widget?").setItems(options) { _, i ->
            if (!Widgets.pin(this, if (i == 0) BigWidget::class.java else SmallWidget::class.java))
                Toast.makeText(this, "Mantené apretada la pantalla de inicio y buscá Widgets", Toast.LENGTH_LONG).show()
        }.show()
    }

    private fun family() {
        val pets = home.pets
        val here = home.pet()
        val labels = pets.map { "${it.name} (${it.species.label.lowercase()})" + if (it === here) ", en casa" else ", de vacaciones" } + "Adoptar otra mascota"
        AlertDialog.Builder(this).setTitle("Mis mascotas").setItems(labels.toTypedArray()) { _, i ->
            if (i == pets.size) startActivity(Intent(this, AdoptActivity::class.java))
            else { home.bringHome(pets[i]); build(pets[i].species); shown = ""; update(); scene.start(); if (pets[i].askAge) askAge(pets[i]) }
        }.setNegativeButton("Cerrar", null).show()
    }

    private fun rename() {
        val pet = home.pet() ?: return
        val field = AdoptActivity.nameField(this).apply { setText(pet.name); setSelection(text.length) }
        val box = FrameLayout(this).apply { setPadding(dp(22), dp(8), dp(22), 0); addView(field, ViewGroup.LayoutParams(-1, -2)) }
        AlertDialog.Builder(this).setTitle("¿Cómo se llama?").setView(box).setNegativeButton("Cancelar", null).setPositiveButton("Listo") { _, _ ->
            val text = field.text.toString().trim()
            if (text.isNotEmpty()) { pet.name = text; home.save(); update() }
        }.show()
    }

    private fun help() {
        AlertDialog.Builder(this).setTitle("Cómo se juega").setMessage(
            "La barrita de cada botón muestra cómo está. Si se pone roja, hace falta.\n\n" +
                "Tocá a tu mascota para hacerle mimos, el piso para que vaya ahí, y mientras juega tocá adonde querés tirar.\n\n" +
                "Sigue viviendo con la app cerrada. De noche duerme, de 22 a 8.\n\n" +
                "No se muere nunca. Si pasa mucho tiempo sin cuidados se pone triste y después se enferma, pero con el remedio se recupera.\n\n" +
                "Con los cuidados te va queriendo más, y así gana cosas para ponerse.\n\n" +
                "Nace chiquita, a los 3 días es joven y a los 10 ya es grande. Si la pasa mal crece más despacio, pero nunca vuelve atrás. Su carácter sale de cómo la criás.\n\n" +
                "Cada truco se aprende practicando 5 veces. Los que ya sabe también los hace en el widget.\n\n" +
                "Lo que encuentra ${if (home.pet()?.let { Care.WALK in it.species.cares } != false) "paseando" else "jugando"} sirve para decorar la casa.\n\n" +
                "Si adoptás otra, la que no está en casa queda de vacaciones y no necesita nada."
        ).setPositiveButton("Dale", null).show()
    }

    private fun toggleReminders() {
        if (!home.reminders && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        home.reminders = !home.reminders
        Widgets.refresh(this)
        Toast.makeText(this, if (home.reminders) "Te va a avisar cada tanto, nunca mientras duerme" else "Listo, sin avisos", Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) toggleReminders()
        else Toast.makeText(this, "Sin ese permiso no puede avisarte", Toast.LENGTH_SHORT).show()
    }

    companion object {
        fun careLabel(pet: Pet, care: Care) = when (care) {
            Care.FEED -> "Comer"
            Care.PLAY -> "Jugar"
            Care.CLEAN -> when (pet.species) { Species.CAT -> "Piedritas"; Species.FISH -> "Agua"; else -> "Bañar" }
            Care.WALK -> "Pasear"
            Care.CUDDLE -> "Mimos"
            Care.SLEEP -> if (pet.asleep) "Despertar" else "Dormir"
            Care.CURE -> "Remedio"
            Care.TRICK, Care.PARTY -> ""
        }
    }
}
