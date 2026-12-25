package app.mascota.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.EnumMap

/**
 * Where the pets live. One is at home; the others are on holiday, with their time stopped, so that
 * choosing another one never means neglecting the first. Only used from the main thread.
 */
class Home(context: Context) {
    private val prefs = context.getSharedPreferences("mascotas", Context.MODE_PRIVATE)
    val pets = ArrayList<Pet>()
    private var current = 0

    /** The last thing that was done, while it is being shown. */
    var show: Show? = null

    var lcd: Boolean
        get() = prefs.getBoolean("lcd", false)
        set(v) = prefs.edit().putBoolean("lcd", v).apply()
    var sound: Boolean
        get() = prefs.getBoolean("sonido", true)
        set(v) = prefs.edit().putBoolean("sonido", v).apply()
    var reminders: Boolean
        get() = prefs.getBoolean("avisos", false)
        set(v) = prefs.edit().putBoolean("avisos", v).apply()
    var lastReminder: Long
        get() = prefs.getLong("ultimo_aviso", 0)
        set(v) = prefs.edit().putLong("ultimo_aviso", v).apply()

    init {
        val list = JSONArray(prefs.getString("mascotas", "[]"))
        for (i in 0 until list.length()) pets += read(list.getJSONObject(i))
        current = prefs.getInt("en_casa", 0).coerceIn(0, maxOf(0, pets.size - 1))
    }

    /** The pet at home, up to date. Null before adopting the first one. */
    fun pet(now: Long = System.currentTimeMillis()): Pet? = pets.getOrNull(current)?.also { it.advance(now) }

    fun adopt(pet: Pet) {
        pet()
        pets += pet
        current = pets.size - 1
        show = null
        save()
    }

    fun bringHome(pet: Pet, now: Long = System.currentTimeMillis()) {
        if (pets.getOrNull(current) === pet) return
        pet()
        // Its holidays don't count: it wakes up as it was left.
        pet.awakeUntil += now - pet.time
        pet.time = now
        current = pets.indexOf(pet)
        show = null
        save()
    }

    fun care(care: Care, now: Long = System.currentTimeMillis()): Pet.Answer? {
        val answer = pet(now)?.care(care, now) ?: return null
        show = Show(care, !answer.done, answer.text, now, find = answer.find)
        save()
        return answer
    }

    fun trick(trick: Trick, now: Long = System.currentTimeMillis()): Pet.Answer? {
        val pet = pet(now) ?: return null
        val answer = pet.trick(trick, now)
        show = Show(Care.TRICK, !answer.done, answer.text, now, trick, clumsy = (pet.practice[trick] ?: 0) < 3)
        save()
        return answer
    }

    /** If it grew up or has a birthday and that hasn't been celebrated yet, does it now. */
    fun celebrate(now: Long = System.currentTimeMillis()): Boolean {
        val pet = pet(now) ?: return false
        if (pet.seen >= pet.album.size || pet.asleep || show?.over(now) == false) return false
        val news = pet.album.drop(pet.seen).lastOrNull { it.event == Event.GREW || it.event == Event.MONTHS && pet.months > 0 }
        pet.seen = pet.album.size
        save()
        if (news == null) return false
        show = Show(Care.PARTY, false, if (news.event == Event.GREW) "¡${pet.name} creció!" else pet.status, now)
        return true
    }

    fun save() {
        val list = JSONArray()
        for (p in pets) list.put(write(p))
        prefs.edit().putString("mascotas", list.toString()).putInt("en_casa", current).apply()
    }

    private fun write(p: Pet) = JSONObject().apply {
        put("especie", p.species.id); put("color", p.color); put("nombre", p.name); put("nacio", p.born)
        put("hora", p.time); put("duerme", p.asleep); put("enferma", p.sick); put("despierta_hasta", p.awakeUntil)
        put("cacas", p.poops); put("digestion", p.digestion); put("descuido", p.neglect); put("carino", p.bond)
        put("dia_mimos", p.cuddleDay); put("mimos", p.cuddles); p.hat?.let { put("sombrero", it.id) }
        put("crecimiento", p.growth); put("preguntar_edad", p.askAge); put("habitos", JSONArray(p.habits.toList())); p.trait?.let { put("caracter", it.name) }
        put("trucos", JSONObject().apply { for ((k, v) in p.practice) put(k.name, v) }); put("dia_trucos", p.practiceDay); put("trucos_hoy", p.practiceToday)
        put("hallazgos", JSONObject().apply { for ((k, v) in p.finds) put(k.id, v) }); put("adornos", write(p.decor)); put("vistos", p.seen)
        put("album", JSONArray().apply {
            for (m in p.album) put(JSONObject().apply {
                put("que", m.event.name); put("hora", m.time); put("edad", m.stage.name); put("color", m.color); put("detalle", m.detail)
                m.hat?.let { put("sombrero", it.id) }; put("adornos", write(m.decor))
            })
        })
        put("necesidades", JSONObject().apply { for (n in Need.entries) put(n.name, p[n]) })
    }

    private fun write(decor: Map<Place, Decor>) = JSONObject().apply { for ((k, v) in decor) put(k.id, v.id) }

    private fun decor(o: JSONObject?) = EnumMap<Place, Decor>(Place::class.java).also { for (k in Place.entries) Decor.of(o?.optString(k.id) ?: "")?.let { d -> it[k] = d } }

    private fun read(o: JSONObject): Pet {
        val species = Species.of(o.getString("especie"))
        val p = Pet(species, o.optInt("color").coerceIn(species.looks.indices), o.getString("nombre"), o.getLong("nacio"))
        p.time = o.getLong("hora"); p.asleep = o.optBoolean("duerme"); p.sick = o.optBoolean("enferma")
        p.awakeUntil = o.optLong("despierta_hasta"); p.poops = o.optInt("cacas"); p.digestion = o.optDouble("digestion", 0.0)
        p.neglect = o.optDouble("descuido", 0.0); p.bond = o.optInt("carino")
        p.cuddleDay = o.optLong("dia_mimos"); p.cuddles = o.optInt("mimos"); p.hat = Hat.of(o.optString("sombrero"))
        if (o.has("crecimiento")) p.growth = o.getDouble("crecimiento")
        else {
            // From before pets grew up. It stays as it was, unless its owner says otherwise.
            p.growth = Stage.ADULT.days; p.askAge = true
            p.remember(Event.ADOPTED, at = p.born)
        }
        p.askAge = o.optBoolean("preguntar_edad", p.askAge)
        o.optJSONArray("habitos")?.let { l -> for (t in Trait.entries) p.habits[t.ordinal] = l.optDouble(t.ordinal, 0.0) }
        p.trait = Trait.entries.firstOrNull { it.name == o.optString("caracter") }
        o.optJSONObject("trucos")?.let { l -> for (t in Trick.entries) if (l.has(t.name)) p.practice[t] = l.getInt(t.name) }
        p.practiceDay = o.optLong("dia_trucos"); p.practiceToday = o.optInt("trucos_hoy")
        o.optJSONObject("hallazgos")?.let { l -> for (f in Find.entries) if (l.has(f.id)) p.finds[f] = l.getInt(f.id) }
        p.decor.putAll(decor(o.optJSONObject("adornos")))
        o.optJSONArray("album")?.let { l ->
            for (i in 0 until l.length()) l.getJSONObject(i).let { m ->
                val event = Event.entries.firstOrNull { it.name == m.optString("que") } ?: return@let
                p.album += Moment(event, m.optLong("hora"), Stage.entries.firstOrNull { it.name == m.optString("edad") } ?: Stage.ADULT,
                    m.optInt("color").coerceIn(species.looks.indices), Hat.of(m.optString("sombrero")), m.optString("detalle"), decor(m.optJSONObject("adornos")))
            }
        }
        p.seen = o.optInt("vistos", p.album.size)
        o.optJSONObject("necesidades")?.let { l -> for (n in Need.entries) p[n] = l.optDouble(n.name, 80.0) }
        return p
    }

    /** Something being done, or refused. */
    class Show(val care: Care, val refused: Boolean, val text: String, val start: Long, val trick: Trick? = null, val clumsy: Boolean = false, val find: Find? = null) {
        val length = when { refused -> 2200L; care == Care.WALK -> 9000L; care == Care.PLAY -> 8000L; care == Care.CUDDLE -> 1800L; care == Care.TRICK || care == Care.PARTY -> 5000L; else -> 3600L }
        val news get() = find?.let { "¡Encontró ${it.found}!" }
        /** What to say: the find is kept for the end. */
        fun textAt(now: Long) = if (now - start > 4000) news ?: text else text
        fun over(now: Long) = now - start !in 0 until length
    }

    companion object {
        private var instance: Home? = null
        fun get(context: Context) = instance ?: Home(context.applicationContext).also { instance = it }
    }
}
