package app.mascota.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.*
import java.io.File
import java.time.Duration

/** Pictures of the app and the widgets in every state, to look at. Set SHOTS to a folder to keep them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h860dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val out = System.getenv("SHOTS")
    private val now get() = System.currentTimeMillis()
    private val noon get() = now / Pet.DAY * Pet.DAY + 15 * Pet.HOUR

    @Before fun reset() { Home::class.java.getDeclaredField("instance").let { it.isAccessible = true; it.set(null, null) } }

    private fun save(b: Bitmap, n: String) { if (out != null) File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun shot(v: View, n: String) { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(b, n) }
    private fun pet(s: Species, color: Int = 0, name: String = "Pancho") = Pet(s, color, name, now - 5 * Pet.DAY).also { it.time = now; it.awakeUntil = now + Pet.HOUR; it.growth = 10.0 }

    private fun widget(p: Pet, show: Home.Show?, w: Int, h: Int, n: String, frame: Int = 0, at: Long = now): View {
        val opts = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h) }
        val d = app.resources.displayMetrics.density; val box = FrameLayout(app)
        val v = Widgets.views(app, p, show, opts, at).apply(app, box); box.addView(v, FrameLayout.LayoutParams(-1, -1))
        val f = v.findViewById<ViewFlipper>(R.id.flipper); f.displayedChild = frame
        var bytes = 0L; for (i in 0 until f.childCount) bytes += ((f.getChildAt(i) as ImageView).drawable as android.graphics.drawable.BitmapDrawable).bitmap.allocationByteCount
        assertTrue("$n $bytes", bytes < 1080L * 2100 * 4)
        box.measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY))
        box.layout(0, 0, (w * d).toInt(), (h * d).toInt()); shot(box, n); return v
    }

    @Test fun widgets() {
        val dog = pet(Species.DOG); widget(dog, null, 350, 200, "w_perro", at = noon); widget(dog, null, 165, 200, "w_perro_chico", at = noon)
        widget(pet(Species.CAPYBARA, 0, "Carpi"), null, 350, 200, "w_carpincho_dia", at = noon); widget(pet(Species.CAT), Home.Show(Care.CLEAN, false, "¡Piedritas limpias!", noon), 350, 200, "w_gato_limpia", 5, noon)
        dog[Need.WALK] = 12.0; dog.hat = Hat.XMAS; widget(dog, null, 350, 200, "w_perro_salir"); widget(dog, null, 165, 200, "w_chico"); widget(dog, null, 350, 85, "w_fila"); widget(dog, null, 350, 420, "w_gigante")
        widget(dog, Home.Show(Care.WALK, false, "¡De paseo!", now), 350, 200, "w_paseo", 4)
        val cat = pet(Species.CAT, 2, "Michi"); cat.asleep = true; widget(cat, null, 350, 200, "w_gato_duerme"); cat.asleep = false; cat.poops = 2; widget(cat, null, 350, 200, "w_gato_sucio")
        val fish = pet(Species.FISH, 0, "Pipo"); fish[Need.CLEAN] = 10.0; widget(fish, null, 350, 200, "w_pez_sucio"); fish[Need.CLEAN] = 100.0; widget(fish, Home.Show(Care.FEED, false, "¡Qué rico!", now), 350, 200, "w_pez_come", 2)
        val capy = pet(Species.CAPYBARA, 0, "Carpi"); capy.hat = Hat.ORANGE; for (n in Need.entries) capy[n] = 90.0; widget(capy, null, 350, 200, "w_carpincho", 1)
        capy.sick = true; widget(capy, null, 350, 200, "w_carpincho_enfermo"); widget(capy, Home.Show(Care.CLEAN, false, "¡Al agua!", now), 350, 200, "w_carpincho_bano", 5)
        val pony = pet(Species.PONY, 0, "Pampa"); widget(pony, null, 350, 200, "w_pony", 1, noon); widget(pony, Home.Show(Care.FEED, false, "¡Qué rico!", noon), 350, 200, "w_pony_come", 2, noon)
        val cloud = pet(Species.CLOUD, 0, "Trueno"); widget(cloud, null, 350, 200, "w_nube", 1, noon); cloud.hat = Hat.PARTY; cloud[Need.FOOD] = 12.0; widget(cloud, null, 350, 200, "w_nube_hambre", 0, noon); cloud.asleep = true; widget(cloud, null, 350, 200, "w_nube_duerme")
        val poodle = pet(Species.DOG, 10, "Lola"); poodle.hat = Hat.CROWN; widget(poodle, null, 350, 200, "w_caniche", 0, noon); widget(pet(Species.DOG, 17, "Zeus"), Home.Show(Care.WALK, false, "¡De paseo!", noon), 350, 200, "w_husky", 1, noon)
        Home.get(app).lcd = true; widget(dog, null, 350, 200, "w_perro_lcd")
    }

    private fun idle(ms: Long = 300) = ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
    private fun seek(v: View, d: String): View? = if (v.contentDescription?.toString() == d) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { seek(g.getChildAt(it), d) } }

    /** Every trick at every age, straight from the scene. */
    @Test fun trickShots() {
        val art = Art.get(app)
        for (g in Stage.entries) {
            val sheet = Bitmap.createBitmap(100 * 8, 90 * 6 * 4, Bitmap.Config.ARGB_8888); val c = Canvas(sheet)
            for (s in Species.entries) for ((j, trick) in Trick.of(s).withIndex()) for (i in 0 until 8) {
                val p = pet(s); p.growth = g.days; if (j == 0) p.hat = Hat.CROWN
                val b = Scene(art).draw(98, 88, p, Home.Show(Care.TRICK, false, "", noon, trick), i * 5 + 1, noon, false, Actor(49f))
                c.drawBitmap(b, i * 100f, (s.ordinal * 4 + j) * 90f, null)
            }
            save(sheet, "t_trucos_${g.name}")
        }
    }

    @Test fun babiesInWidgets() {
        for (s in Species.entries) { val p = pet(s); p.growth = 0.0; p[Need.FOOD] = 20.0; widget(p, null, 350, 200, "b_${s.id}", at = noon); p[Need.FOOD] = 90.0; p.sick = true; widget(p, null, 165, 200, "b_${s.id}_enfermo", at = noon) }
        val p = pet(Species.DOG, 15); p.growth = 3.0; p.practice[Trick.PAW] = 5; p.practice[Trick.SPIN] = 5
        val h = (0L..2L).first { p.showsOff(noon + it * Pet.HOUR) == Trick.PAW }
        widget(p, null, 350, 200, "w_truco", 8, noon + h * Pet.HOUR)
        widget(p, Home.Show(Care.WALK, false, "¡De paseo!", noon, find = Find.FEATHER), 350, 200, "w_hallazgo", 5, noon)
        p.decor[Place.GARLAND] = Decor.FLAGS; p.decor[Place.LEFT] = Decor.HOUSE; p.decor[Place.RIGHT] = Decor.TREE; p.decor[Place.RUG] = Decor.STRIPES; p.decor[Place.WALL] = Decor.BLUE
        widget(p, null, 350, 200, "w_casa", 0, noon); widget(p, null, 165, 200, "w_casa_chico", 0, noon); p.asleep = true; widget(p, null, 350, 420, "w_casa_noche", 0, noon + 10 * Pet.HOUR)
        p.asleep = false; p.months = 1; widget(p, null, 350, 200, "w_cumple", 0, noon)
    }

    @Test fun morePages() {
        for (s in listOf(Species.DOG, Species.FISH)) {
            reset(); app.getSharedPreferences("mascotas", 0).edit().clear().commit(); val home = Home.get(app)
            val p = pet(s, 0, if (s == Species.DOG) "Pancho" else "Pipo"); p.growth = 4.0; p[Need.ENERGY] = 90.0; home.adopt(p)
            p.remember(Event.ADOPTED, at = p.born); p.remember(Event.GREW); for (f in Find.entries.take(7)) p.finds[f] = f.often; p.finds[Find.BONE] = 1; p.remember(Event.FIND, "flor")
            p.practice[p.tricks[0]] = 5; p.practice[p.tricks[1]] = 2; for (t in p.tricks) p.remember(Event.TRICK, t.name); p.remember(Event.BOND, "Ya confía en vos"); p.remember(Event.MONTHS, "1"); p.trait = Trait.PLAYFUL
            val a = Robolectric.buildActivity(MoreActivity::class.java).setup(); val v = a.get().findViewById<View>(android.R.id.content)
            idle(); shot(v, "p_${s.id}_trucos")
            seek(v, "Hallazgos")!!.performClick(); idle(); shot(v, "p_${s.id}_hallazgos")
            seek(v, "Casa")!!.performClick(); idle(); seek(v, "Maceta")!!.performClick(); assertEquals(Decor.POT, p.decor[Place.LEFT]); seek(v, "Lámpara, con candado")!!.performClick(); assertEquals(Decor.POT, p.decor[Place.LEFT])
            p.decor[Place.RIGHT] = Decor.SHELF; idle(); shot(v, "p_${s.id}_casa")
            val n = p.album.size; seek(v, "Álbum")!!.performClick(); seek(v, "Sacarle una foto ahora")!!.performClick(); assertEquals(n + 1, p.album.size); idle(); shot(v, "p_${s.id}_album")
            fun lastIsSeen() { idle(); val all = p.album.minByOrNull { it.time }!!; val date = java.text.SimpleDateFormat("d/M/yyyy", java.util.Locale.ROOT).format(java.util.Date(all.time)); assertTrue("${p.album.size}", seek(v, "${all.title(s)}, $date")!!.height > 200) }
            lastIsSeen(); seek(v, "Sacarle una foto ahora")!!.performClick(); lastIsSeen()
            seek(v, "Trucos")!!.performClick(); seek(v, "Practicar ${p.tricks[1].label}")!!.performClick(); assertTrue(a.get().isFinishing); assertEquals(3, p.practice[p.tricks[1]]); assertEquals(Care.TRICK, home.show!!.care)
            a.pause()
            reset(); val q = Home.get(app).pet()!!; assertEquals(p.album.map { it.title(s) }, q.album.map { it.title(s) }); assertEquals(p.finds, q.finds); assertEquals(p.decor, q.decor); assertEquals(p.practice, q.practice)
            assertEquals(Trait.PLAYFUL, q.trait); assertEquals(p.growth, q.growth, .01); assertFalse(q.askAge)
            reset()
        }
    }

    /** What 0.2 saved. */
    @Test fun oldPetsAreAskedOnce() {
        val old = """[{"especie":"perro","color":15,"nombre":"Pancho","nacio":${now - Pet.DAY},"hora":${now - Pet.HOUR},"duerme":false,"enferma":false,"despierta_hasta":0,"cacas":1,"digestion":0,"descuido":0,"carino":12,"dia_mimos":0,"mimos":0,"sombrero":"mandarina","necesidades":{"FOOD":70,"FUN":66,"CLEAN":80,"WALK":72,"LOVE":80,"ENERGY":75}}]"""
        fun load() { reset(); app.getSharedPreferences("mascotas", 0).edit().putString("mascotas", old).putInt("en_casa", 0).commit() }
        for (baby in listOf(true, false)) {
            load(); val p = Home.get(app).pet()!!; assertTrue(p.askAge); assertEquals(Stage.ADULT, p.stage); assertEquals(12, p.bond)
            val a = Robolectric.buildActivity(MainActivity::class.java).setup(); val d = ShadowAlertDialog.getLatestDialog() as android.app.AlertDialog
            d.getButton(if (baby) android.app.AlertDialog.BUTTON_POSITIVE else android.app.AlertDialog.BUTTON_NEGATIVE).performClick(); idle()
            assertFalse(p.askAge); assertEquals(if (baby) Stage.BABY else Stage.ADULT, p.stage); assertEquals("Pancho", p.name); assertEquals(Hat.ORANGE, p.hat); assertEquals(p.stage, p.album[0].stage)
            shot(a.get().findViewById(android.R.id.content), if (baby) "s_cachorro" else "s_grande"); a.pause(); reset(); assertFalse(Home.get(app).pet()!!.askAge)
        }
    }

    @Test fun celebratesOnce() {
        val home = Home.get(app); val p = pet(Species.DOG); p.growth = 2.9999; p.awakeUntil = now + Pet.DAY; p.time = now - 10 * Pet.MINUTE; home.adopt(p)
        p.seen = p.album.size; p.growth = 2.9999; p.time = now - 10 * Pet.MINUTE; assertTrue(home.celebrate()); assertEquals(Care.PARTY, home.show!!.care); home.show = null; assertFalse(home.celebrate())
    }

    @Test fun adoptAndCare() {
        val first = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(AdoptActivity::class.java.name, Shadows.shadowOf(first.get()).nextStartedActivity.component!!.className)
        val a = Robolectric.buildActivity(AdoptActivity::class.java).setup(); val root = a.get().findViewById<View>(android.R.id.content)
        shot(root, "a_adoptar")
        fun find(v: View, d: String): View? = if (v.contentDescription?.toString() == d) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), d) } }
        find(root, "Raza siguiente")!!.performClick(); find(root, "Raza siguiente")!!.performClick(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); shot(root, "a_perro_raza")
        find(root, "Siguiente")!!.performClick(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); shot(root, "a_gato"); find(root, "Gris")!!.performClick(); find(root, "Adoptar")!!.performClick(); assertTrue(Home.get(app).pets.isEmpty())
        root.findViewById<EditText>(android.R.id.edit).setText("Ñata"); find(root, "Adoptar")!!.performClick()
        val p = Home.get(app).pet()!!; assertEquals(Species.CAT, p.species); assertEquals(1, p.color); assertEquals("Ñata", p.name)
        p[Need.ENERGY] = 90.0; Home.get(app).save()
        val r = Robolectric.buildActivity(AdoptActivity::class.java, android.content.Intent().putExtra("cambiar", true)).setup(); val again = r.get().findViewById<View>(android.R.id.content)
        repeat(1) { find(again, "Raza siguiente")!!.performClick() }; find(again, "Azul")!!.performClick(); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); shot(again, "a_cambiar"); find(again, "Listo")!!.performClick()
        assertEquals("Siamés", p.look.breed); assertEquals("Azul", p.look.color); assertEquals("Ñata", p.name); assertEquals(1, Home.get(app).pets.size)
        reset(); val q = Home.get(app).pet()!!; assertEquals("Ñata", q.name); assertEquals(p[Need.FOOD], q[Need.FOOD], .5)
    }

    @Test fun screens() {
        val home = Home.get(app)
        for (s in Species.entries) home.adopt(pet(s, if (s == Species.CAT) 1 else 0, listOf("Pancho", "Michi", "Pipo", "Carpi", "Pampa", "Trueno")[s.ordinal]))
        for (p in home.pets.toList()) {
            home.bringHome(p); p.awakeUntil = now + Pet.DAY; p[Need.FOOD] = 25.0; p.poops = if (p.species.poops) 1 else 0
            val a = Robolectric.buildActivity(MainActivity::class.java).setup(); val v = a.get().findViewById<View>(android.R.id.content)
            ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); shot(v, "s_${p.species.id}")
            home.care(Care.PLAY); repeat(12) { ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS) }; shot(v, "s_${p.species.id}_juega")
            if (p.species == Species.DOG) { home.show = null; home.lcd = true; ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS); shot(v, "s_perro_lcd"); home.lcd = false }
            a.pause()
        }
    }

    @Test fun widgetButtonsWork() {
        val home = Home.get(app); val p = pet(Species.DOG); p[Need.FOOD] = 20.0; home.adopt(p)
        val sm = Shadows.shadowOf(AppWidgetManager.getInstance(app)); val id = sm.createWidget(BigWidget::class.java, R.layout.widget)
        Widgets.refresh(app)
        val feed = sm.getViewFor(id).findViewById<LinearLayout>(R.id.buttons).getChildAt(0); assertEquals("Comer", feed.contentDescription)
        feed.performClick(); ShadowLooper.idleMainLooper()
        assertEquals(60.0, p[Need.FOOD], 1.0); assertEquals(Care.FEED, home.show!!.care)
        ShadowLooper.idleMainLooper(7, java.util.concurrent.TimeUnit.SECONDS); assertNull(home.show)
        assertNotNull(Shadows.shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).nextScheduledAlarm)
    }

    @Test fun remindersOnlyWhenAsked() {
        val home = Home.get(app); val p = pet(Species.DOG); p[Need.FOOD] = 10.0; home.adopt(p)
        val sent = Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        Reminders.check(app); assertEquals(0, sent.size())
        home.reminders = true
        Reminders.check(app)
        // At night it keeps quiet, whenever this test runs.
        assertEquals(if (Pet.dayTime(now) == DayTime.NIGHT) 0 else 1, sent.size())
        val before = home.lastReminder; Reminders.check(app); assertEquals(before, home.lastReminder)
        home.reminders = false
    }
}
