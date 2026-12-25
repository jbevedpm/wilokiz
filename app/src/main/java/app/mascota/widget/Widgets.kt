package app.mascota.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import kotlin.math.sqrt

/** The pet with all its buttons. */
class BigWidget : PetWidget()

/** The pet with the buttons of what it needs most. */
class SmallWidget : PetWidget()

/** Android calls these when a widget is added or resized, and also after the phone starts. */
abstract class PetWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.refresh(context)
}

/** A button of the widget, the alarm, or the phone starting. */
class Events : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val care = intent.getStringExtra(CARE)?.let { name -> Care.entries.firstOrNull { it.name == name } }
        if (intent.action == ACTION_CARE && care != null) Home.get(context).care(care)
        else Reminders.check(context)
        Widgets.refresh(context)
    }

    companion object {
        const val ACTION_CARE = "app.mascota.widget.CARE"
        const val CARE = "care"
    }
}

/**
 * Keeps the widgets up to date without spending battery.
 *
 * The movement is a handful of pictures that the home screen itself turns over, only while they can
 * be seen; the app isn't running. It wakes up just when the pet's looks are due to change, with an
 * alarm that waits for the phone to be in use.
 */
object Widgets {
    private val main = Handler(Looper.getMainLooper())
    private var after: Runnable? = null

    fun refresh(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val home = Home.get(app)
        val pet = home.pet(now)
        home.celebrate(now)
        val manager = AppWidgetManager.getInstance(app) ?: return
        val ids = ids(app, manager)
        val show = home.show?.takeUnless { it.over(now) }
        for (id in ids) manager.updateAppWidget(id, if (pet == null) empty(app) else views(app, pet, show, manager.getAppWidgetOptions(id), now))
        after?.let(main::removeCallbacks)
        after = null
        if (show != null && ids.isNotEmpty()) {
            // What it was doing comes to an end. If Android puts the app to sleep first, the alarm does it.
            val back = Runnable { home.show = null; refresh(app) }
            after = back
            main.postDelayed(back, minOf(show.start + show.length - now, 6000L))
        }
        schedule(app, pet, ids.isNotEmpty() || home.reminders, show != null && ids.isNotEmpty(), now)
        home.save()
    }

    private fun ids(app: Context, manager: AppWidgetManager) =
        listOf(BigWidget::class.java, SmallWidget::class.java).flatMap { manager.getAppWidgetIds(ComponentName(app, it)).asList() }

    private fun schedule(app: Context, pet: Pet?, needed: Boolean, showing: Boolean, now: Long) {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(app, 0, Intent(app, Events::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (pet == null || !needed) return alarms.cancel(intent)
        val wait = if (showing) 15_000L else pet.nextChange(now) - now
        // Not one of the kinds that wake the phone up: with the screen off nobody is looking.
        alarms.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + wait, intent)
    }

    fun pin(context: Context, type: Class<out PetWidget>): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(context, type), null, null)
    }

    // ---------------------------------------------------------------- the picture

    private fun open(app: Context) = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun empty(app: Context) = RemoteViews(app.packageName, R.layout.widget).apply {
        setViewVisibility(R.id.hint, View.VISIBLE)
        setViewVisibility(R.id.buttons, View.GONE)
        removeAllViews(R.id.stage)
        setOnClickPendingIntent(R.id.root, open(app))
    }

    fun views(app: Context, pet: Pet, show: Home.Show?, options: Bundle, now: Long): RemoteViews {
        val metrics = app.resources.displayMetrics
        // Held upright, a widget is as wide as its minimum and as tall as its maximum.
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 180
        val views = RemoteViews(app.packageName, R.layout.widget)
        views.setInt(R.id.root, "setBackgroundResource", when (pet.species) {
            Species.DOG -> R.drawable.shell_perro
            Species.CAT -> R.drawable.shell_gato
            Species.FISH -> R.drawable.shell_pez
            Species.CAPYBARA -> R.drawable.shell_carpincho
            Species.PONY -> R.drawable.shell_pony
            Species.CLOUD -> R.drawable.shell_nubarron
        })
        views.setViewVisibility(R.id.hint, View.GONE)
        views.setOnClickPendingIntent(R.id.root, open(app))

        // A widget of a single row is too short for both the pet and the buttons.
        val withButtons = heightDp >= 110
        val art = Art.get(app)
        val stageW = (widthDp - 2 * PADDING) * metrics.density
        val stageH = (heightDp - 2 * PADDING - if (withButtons) BUTTONS else 0) * metrics.density
        val busy = show != null
        // In between, it shows one of the tricks it knows.
        val off = if (show == null) pet.showsOff(now)?.let { Home.Show(Care.TRICK, false, "", now, it) } else null
        val times = when {
            show?.care == Care.WALK && !show.refused -> List(10) { it * 2 + 36 }
            show?.care == Care.CURE && !show.refused -> List(6) { it * 5 }
            show?.care == Care.SLEEP && !show.refused -> listOf(0, 8, 18, 24)
            show?.care == Care.FEED && !show.refused -> listOf(0, 2, 8, 10, 16, 18, 26, 30)
            show?.care == Care.TRICK && !show.refused -> List(8) { it * 3 }
            show != null -> List(6) { it * 3 }
            pet.asleep || pet.sick || pet.verySad -> listOf(0, 6, 12)
            else -> listOf(0, 4, 8, 12, 32, 52)
        }
        // How tall the scene is, in pixels of the drawing; the more room, the bigger the pet.
        val unit = maxOf(1f, minOf(stageH / 62f, stageW / 84f), stageH / 176f)
        val w = (stageW / unit).toInt().coerceIn(40, 400)
        val h = (stageH / unit).toInt().coerceIn(30, 176)
        // Android limits how much memory the pictures of a widget take: one and a half screens.
        val budget = metrics.widthPixels.toLong() * metrics.heightPixels * 4 * .6
        val steps = times.map { it to show } + if (off != null) List(5) { it * 4 + 1 to off } else emptyList()
        val scale = minOf(unit.toInt(), sqrt(budget / (steps.size * w * h * 4.0)).toInt()).coerceAtLeast(1)

        val flipper = RemoteViews(app.packageName, if (busy) R.layout.flipper_fast else R.layout.flipper_slow)
        flipper.removeAllViews(R.id.flipper)
        val scene = Scene(art)
        val lcd = Home.get(app).lcd
        for ((t, what) in steps) {
            val small = scene.draw(w, h, pet, what, t, now, lcd)
            val frame = RemoteViews(app.packageName, R.layout.frame)
            frame.setImageViewBitmap(R.id.frame, finish(small, scale, if (busy) show!!.news ?: show.text else pet.status, art))
            flipper.addView(R.id.flipper, frame)
        }
        views.removeAllViews(R.id.stage)
        views.addView(R.id.stage, flipper)
        views.setContentDescription(R.id.stage, (show?.news ?: show?.text ?: pet.status) + ". " + pet.cares.filter { it.need != null }.joinToString { "${MainActivity.careLabel(pet, it)} ${pet[it.need!!].toInt()} %" })

        views.setViewVisibility(R.id.buttons, if (withButtons) View.VISIBLE else View.GONE)
        views.removeAllViews(R.id.buttons)
        if (withButtons) {
            val room = (widthDp - 2 * PADDING) / 48
            val cares = if (pet.cares.size <= room) pet.cares else pet.cares.sortedBy { if (it == pet.wish || it.need == null) -1.0 else pet[it.need] }.take(maxOf(1, room))
            val u = maxOf(1, (metrics.density * 1.6f).toInt())
            val bw = ((widthDp - 2 * PADDING - 4 * cares.size) * metrics.density / cares.size / u).toInt().coerceIn(20, 60)
            val bh = ((BUTTONS - 6) * metrics.density / u).toInt().coerceIn(24, 40)
            for (care in cares) {
                val button = RemoteViews(app.packageName, R.layout.button)
                button.setImageViewBitmap(R.id.button, Bitmap.createScaledBitmap(art.button(pet, care, bw, bh, false), bw * u, bh * u, false))
                button.setContentDescription(R.id.button, MainActivity.careLabel(pet, care))
                button.setOnClickPendingIntent(R.id.button, PendingIntent.getBroadcast(app, care.ordinal + 1,
                    Intent(app, Events::class.java).setAction(Events.ACTION_CARE).putExtra(Events.CARE, care.name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                views.addView(R.id.buttons, button)
            }
        }
        return views
    }

    /** Enlarges the scene without blurring it, rounds its corners and writes how the pet is. */
    private fun finish(small: Bitmap, scale: Int, text: String, art: Art): Bitmap {
        for ((x, y) in CORNER) for ((cx, cy) in listOf(x to y, small.width - 1 - x to y, x to small.height - 1 - y, small.width - 1 - x to small.height - 1 - y)) small.setPixel(cx, cy, 0)
        val b = Bitmap.createBitmap(small.width * scale, small.height * scale, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawBitmap(small, null, Rect(0, 0, b.width, b.height), null)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = art.font; textSize = 11f * scale }
        val most = b.width - 12f * scale
        if (paint.measureText(text) > most) paint.textSize *= most / paint.measureText(text)
        val w = paint.measureText(text)
        paint.color = 0xA6201628.toInt()
        c.drawRoundRect(3f * scale, 2f * scale, 3f * scale + w + 6 * scale, 13f * scale, 3f * scale, 3f * scale, paint)
        paint.color = 0xFFFFFFFF.toInt()
        c.drawText(text, 6f * scale, 7.5f * scale + paint.textSize * .28f, paint)
        return b
    }

    private val CORNER = listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 0 to 2, 1 to 1)
    private const val PADDING = 7
    private const val BUTTONS = 54
}
