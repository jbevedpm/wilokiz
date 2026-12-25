package app.mascota.widget

import java.util.TimeZone
import kotlin.random.Random

/** What a pet needs. Each one goes from 0 (urgent) to 100 (perfect). */
enum class Need(val hoursToEmpty: Double) { FOOD(14.0), FUN(12.0), CLEAN(40.0), WALK(22.0), LOVE(18.0), ENERGY(17.0) }

/** What you can do for it. */
enum class Care(val need: Need?) {
    FEED(Need.FOOD), PLAY(Need.FUN), CLEAN(Need.CLEAN), WALK(Need.WALK), CUDDLE(Need.LOVE), SLEEP(Need.ENERGY), CURE(null),
    /** Not buttons: showing a trick, and celebrating. */
    TRICK(null), PARTY(null)
}

/** A breed, empty for the animals that don't have any here, and a colour. */
class Look(val breed: String, val color: String)

/** The looks are saved by their position, the same as in tools/arte.py: new ones go at the end. */
enum class Species(val id: String, val label: String, val cares: List<Care>, val looks: List<Look>) {
    DOG("perro", "Perro", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.WALK, Care.SLEEP),
        listOf(Look("Mestizo", "Caramelo"), Look("Mestizo", "Manchado"), Look("Mestizo", "Negro"), Look("Labrador", "Dorado"),
        Look("Labrador", "Chocolate"), Look("Labrador", "Negro"), Look("Golden", "Dorado"), Look("Golden", "Claro"),
        Look("Ovejero alemán", "Negro y fuego"), Look("Ovejero alemán", "Negro"), Look("Caniche", "Blanco"), Look("Caniche", "Apricot"),
        Look("Caniche", "Negro"), Look("Salchicha", "Colorado"), Look("Salchicha", "Negro y fuego"),
        Look("Border collie", "Blanco y negro"), Look("Border collie", "Blanco y marrón"), Look("Husky", "Gris"), Look("Husky", "Negro"),
        Look("Husky", "Rojizo"), Look("Beagle", "Tricolor"), Look("Bulldog francés", "Crema"), Look("Bulldog francés", "Negro"),
        Look("Bulldog francés", "Atigrado"), Look("Chihuahua", "Canela"), Look("Chihuahua", "Negro y fuego"), Look("Boxer", "Dorado"))),
    CAT("gato", "Gato", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.CUDDLE, Care.SLEEP),
        listOf(Look("Común", "Naranja"), Look("Común", "Gris"), Look("Común", "Negro"), Look("Común", "Blanco"),
        Look("Común", "Blanco y negro"), Look("Común", "Tricolor"), Look("Común", "Carey"), Look("Siamés", "Clásico"),
        Look("Siamés", "Azul"), Look("Persa", "Blanco"), Look("Persa", "Gris"), Look("Persa", "Crema"),
        Look("Maine coon", "Marrón atigrado"), Look("Maine coon", "Plateado"), Look("Azul ruso", "Azul"), Look("Esfinge", "Rosado"))),
    FISH("pez", "Pez", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.SLEEP),
        listOf(Look("", "Naranja"), Look("", "Azul"), Look("", "Rosa"))),
    CAPYBARA("carpincho", "Carpincho", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.WALK, Care.SLEEP),
        listOf(Look("", "Canela"), Look("", "Chocolate"), Look("", "Dorado"))),
    PONY("pony", "Pony", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.WALK, Care.SLEEP),
        listOf(Look("", "Alazán"), Look("", "Zaino"), Look("", "Tordillo"), Look("", "Overo"), Look("", "Palomino"), Look("", "Negro"))),
    CLOUD("nubarron", "Nubarrón", listOf(Care.FEED, Care.PLAY, Care.CLEAN, Care.WALK, Care.SLEEP),
        listOf(Look("", "Tormenta"), Look("", "Atardecer"), Look("", "Menta")));

    val breeds: List<String> = looks.map { it.breed }.distinct()
    val outdoors get() = this == CAPYBARA || this == PONY || this == CLOUD
    val needs: List<Need> = cares.mapNotNull { it.need }
    val poops get() = this != FISH && this != CLOUD

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: DOG }
}

enum class Mood { SICK, ASLEEP, HUNGRY, BORED, DIRTY, RESTLESS, LONELY, TIRED, FINE, HAPPY }

enum class DayTime { DAY, EVENING, NIGHT }

/**
 * A pet and how its life goes on.
 *
 * Nothing runs while the app is closed: [advance] works out what happened since the last time from
 * the time that went by. It never dies. If nobody looks after it for long it gets sad and then ill,
 * and it stays that way, without getting worse, until someone comes back to give it its medicine.
 */
class Pet(val species: Species, var color: Int, var name: String, val born: Long) {
    private val levels = DoubleArray(Need.entries.size) { 80.0 }
    val look get() = species.looks[color]
    var time = born
    var asleep = false
    var sick = false
    /** Awake at least until this moment, even if it's night, because someone woke it up. */
    var awakeUntil = born + 10 * MINUTE
    var poops = 0
    /** Hours until the last meal comes out. 0 if there's nothing on the way. */
    var digestion = 0.0
    /** Hours without food or in the dirt. */
    var neglect = 0.0
    /** Affection. It only grows. */
    var bond = 0
    var hat: Hat? = null
    var cuddleDay = 0L
    var cuddles = 0
    /** Days it has grown. When it's having a bad time it grows more slowly, but it never goes back. */
    var growth = 0.0
    val stage get() = Stage.of(growth)
    /** How much there's been of each thing in its upbringing. */
    val habits = DoubleArray(Trait.entries.size)
    var trait: Trait? = null
    /** Times it has practised each trick. */
    val practice = java.util.EnumMap<Trick, Int>(Trick::class.java)
    var practiceDay = 0L
    var practiceToday = 0
    val finds = java.util.EnumMap<Find, Int>(Find::class.java)
    val decor = java.util.EnumMap<Place, Decor>(Place::class.java)
    val album = ArrayList<Moment>()
    /** How many of the album's pictures have already been celebrated. */
    var seen = 0
    /** The months it completes today. */
    var months = 0
    private var monthsDay = -1L
    /** It comes from before pets grew up: its owner has to choose. */
    var askAge = false

    operator fun get(need: Need) = levels[need.ordinal]
    operator fun set(need: Need, value: Double) { levels[need.ordinal] = value.coerceIn(0.0, 100.0) }

    fun advance(now: Long, zone: TimeZone = TimeZone.getDefault()) {
        // The clock went back: carry on from there.
        if (now < time) { awakeUntil -= time - now; time = now }
        // After a week alone nothing gets worse, so there's no need to work out more than that.
        if (now - time > WEEK) time = now - WEEK
        while (time < now) {
            val step = minOf(STEP, now - time)
            live(step / HOUR.toDouble(), dayTime(time, zone) == DayTime.NIGHT)
            time += step
        }
        val day = (now + zone.getOffset(now)) / DAY
        if (day != monthsDay) {
            monthsDay = day
            months = Moment.anniversary(born, now, zone)
            if (months > 0 && album.none { it.event == Event.MONTHS && it.detail == "$months" }) remember(Event.MONTHS, "$months")
        }
    }

    fun remember(event: Event, detail: String = "", at: Long = time) {
        album += Moment(event, at, stage, color, hat, detail, java.util.EnumMap<Place, Decor>(Place::class.java).also { it.putAll(decor) })
    }

    private fun live(hours: Double, night: Boolean) {
        val before = stage
        growth += hours / 24 * if (sick) 0.0 else if (species.needs.any { it != Need.ENERGY && this[it] < 3 }) .4 else 1.0
        if (stage != before) remember(Event.GREW)
        if (asleep) {
            habits[Trait.CALM.ordinal] += hours * .35
            if (!night && this[Need.ENERGY] >= 97) asleep = false
        } else if (time >= awakeUntil && (night || this[Need.ENERGY] < 8)) asleep = true

        val pace = (if (asleep) .35 else 1.0) * (if (sick) .5 else 1.0)
        for (need in species.needs) when (need) {
            Need.ENERGY -> this[need] += if (asleep) hours * 100 / 8 else -hours * 100 / need.hoursToEmpty
            Need.CLEAN -> this[need] -= hours * pace * (1 + poops) * 100 / need.hoursToEmpty
            else -> this[need] -= hours * pace * 100 / need.hoursToEmpty
        }
        if (digestion > 0 && !asleep) {
            digestion -= hours
            if (digestion <= 0) { digestion = 0.0; poops = minOf(MAX_POOPS, poops + 1) }
        }
        if (this[Need.FOOD] <= 0 || this[Need.CLEAN] <= 0) neglect += hours * pace else neglect = maxOf(0.0, neglect - hours * 2)
        if (neglect >= HOURS_TO_ILLNESS) sick = true
        // It shows from when it's young, and stays for good once it has grown up.
        if (stage != Stage.BABY && habits.sum() >= 12 && !(stage == Stage.ADULT && trait != null)) trait = Trait.entries.maxBy { habits[it.ordinal] }
    }

    // ---------------------------------------------------------------- care

    /** Does it if the pet feels like it. The answer says what happened. */
    fun care(care: Care, now: Long, zone: TimeZone = TimeZone.getDefault(), random: Random = Random.Default): Answer {
        advance(now, zone)
        val warmth = bondText
        refusal(care, dayTime(now, zone))?.let { return Answer(false, it) }
        val need = care.need
        val before = need?.let { this[it] } ?: 0.0
        if (care != Care.SLEEP) { asleep = false; awakeUntil = maxOf(awakeUntil, now + 10 * MINUTE) }
        var text = ""
        when (care) {
            Care.FEED -> {
                this[Need.FOOD] += 40.0
                if (species.poops && digestion <= 0) digestion = 3.0
                text = "¡Qué rico!"
            }
            Care.PLAY -> {
                this[Need.FUN] += 35.0; this[Need.ENERGY] -= 6.0; this[Need.FOOD] -= 4.0; this[Need.CLEAN] -= 3.0
                text = "¡A jugar!"
            }
            Care.CLEAN -> {
                poops = 0; this[Need.CLEAN] = 100.0
                text = when (species) { Species.CAT -> "¡Piedritas limpias!"; Species.FISH -> "¡Agua nueva!"; else -> "¡Bien limpito todo!" }
            }
            Care.WALK -> {
                this[Need.WALK] = 100.0; this[Need.FUN] += 20.0; this[Need.ENERGY] -= 10.0; this[Need.FOOD] -= 6.0; this[Need.CLEAN] -= 8.0
                digestion = 0.0
                text = "¡De paseo!"
            }
            Care.CUDDLE -> {
                this[Need.LOVE] += 34.0; this[Need.FUN] += 5.0
                text = if (species == Species.CAT) "Prrrrr…" else "Le encanta"
            }
            Care.SLEEP -> {
                asleep = !asleep
                if (asleep) awakeUntil = now else awakeUntil = now + 15 * MINUTE
                text = if (asleep) "Que descanses, $name" else "¡Arriba, $name!"
            }
            Care.CURE -> {
                sick = false; neglect = 0.0
                for (n in species.needs) this[n] = maxOf(this[n], 35.0)
                text = "¡$name ya se siente mejor!"
                remember(Event.CURED)
            }
            Care.TRICK, Care.PARTY -> Unit
        }
        when (care) {
            Care.PLAY, Care.WALK -> habits[Trait.PLAYFUL.ordinal] += 1.0
            Care.CUDDLE -> if (cuddles < 5 || (now + zone.getOffset(now)) / DAY != cuddleDay) habits[Trait.CUDDLY.ordinal] += 1.0
            else -> Unit
        }
        if (care == Care.CUDDLE) {
            val day = (now + zone.getOffset(now)) / DAY
            if (day != cuddleDay) { cuddleDay = day; cuddles = 0 }
            if (cuddles++ < 5) bond++
        } else if (care != Care.SLEEP && before < 70) bond++
        // The ones that don't go out come across things while they play.
        val find = if (care == Care.WALK || care == Care.PLAY && Care.WALK !in species.cares && random.nextInt(2) == 0) find(random) else null
        if (bondText != warmth) remember(Event.BOND, bondText)
        return Answer(true, text, find)
    }

    private fun find(random: Random): Find {
        // More often than not, something it doesn't have yet.
        val new = Find.entries.filter { it !in finds }
        val from = if (new.isNotEmpty() && random.nextInt(3) > 0) new else Find.entries
        var i = random.nextInt(from.sumOf { it.often })
        val find = from.first { i -= it.often; i < 0 }
        finds[find] = (finds[find] ?: 0) + 1
        if (finds.size == 1 && finds[find] == 1) remember(Event.FIND, find.id)
        return find
    }

    // ---------------------------------------------------------------- tricks

    val tricks get() = Trick.of(species)
    fun knows(trick: Trick) = (practice[trick] ?: 0) >= Trick.TIMES
    val known get() = tricks.filter(::knows)

    /** Practises a trick, or shows off one it already knows. */
    fun trick(trick: Trick, now: Long, zone: TimeZone = TimeZone.getDefault()): Answer {
        advance(now, zone)
        val day = (now + zone.getOffset(now)) / DAY
        if (day != practiceDay) { practiceDay = day; practiceToday = 0 }
        val no = when {
            sick -> "No tiene fuerzas. Dale el remedio"
            Trick.age(species, trick) > stage -> "Todavía le falta crecer"
            this[Need.ENERGY] < 12 -> "No puede más del sueño"
            this[Need.FOOD] < 10 -> "Con hambre no se concentra"
            !knows(trick) && practiceToday >= Trick.A_DAY -> "Por hoy ya practicó un montón"
            else -> null
        }
        if (no != null) return Answer(false, no)
        asleep = false; awakeUntil = maxOf(awakeUntil, now + 10 * MINUTE)
        if (knows(trick)) {
            this[Need.FUN] += 6.0; this[Need.ENERGY] -= 1.0
            return Answer(true, "¡Mirá qué bien le sale!")
        }
        this[Need.FUN] += 8.0; this[Need.ENERGY] -= 4.0; this[Need.FOOD] -= 2.0
        habits[Trait.PLAYFUL.ordinal] += .4
        practiceToday++; bond++
        val times = (practice[trick] ?: 0) + 1
        practice[trick] = times
        if (times < Trick.TIMES) return Answer(true, if (times < 3) "Casi, casi…" else "¡Cada vez mejor!")
        remember(Event.TRICK, trick.name)
        return Answer(true, "¡Aprendió a ${trick.learned}!")
    }

    /** In the widget it does one of its tricks every now and then: a different one each hour. */
    fun showsOff(now: Long): Trick? {
        if (mood != Mood.FINE && mood != Mood.HAPPY || months > 0) return null
        val all = known
        return all.getOrNull((now / HOUR % (all.size + 1)).toInt())
    }

    private fun refusal(care: Care, day: DayTime): String? = when {
        care == Care.CURE -> if (sick) null else "$name está bien de salud"
        sick && (care == Care.PLAY || care == Care.WALK) -> "No tiene fuerzas. Dale el remedio"
        care == Care.FEED && this[Need.FOOD] > 88 -> "No quiere más comida"
        care == Care.PLAY && this[Need.ENERGY] < 12 -> "No puede más del sueño"
        care == Care.PLAY && this[Need.FUN] > 95 -> "Ya jugó un montón"
        care == Care.WALK && this[Need.ENERGY] < 15 -> "No puede más del sueño"
        care == Care.WALK && this[Need.WALK] > 88 -> "Recién vuelve de pasear"
        care == Care.CLEAN && poops == 0 && this[Need.CLEAN] > 92 -> "Ya está todo limpio"
        care == Care.SLEEP && !asleep && day != DayTime.NIGHT && this[Need.ENERGY] > 85 -> "No tiene sueño"
        care == Care.CUDDLE && species == Species.CAT && this[Need.LOVE] > 97 -> "Basta de mimos por ahora"
        else -> null
    }

    fun pickUpPoop() { if (poops > 0) { poops--; this[Need.CLEAN] += 10.0 } }

    // ---------------------------------------------------------------- how it is

    /** The need that is worst off, if any is low. */
    val urgent: Need? get() = species.needs.filter { this[it] < LOW }.minByOrNull { this[it] }

    val verySad get() = species.needs.any { it != Need.ENERGY && this[it] < 12 }

    val mood: Mood get() = when {
        sick -> Mood.SICK
        asleep -> Mood.ASLEEP
        poops >= 2 && (urgent == null || this[urgent!!] > 15) -> Mood.DIRTY
        else -> when (urgent) {
            Need.FOOD -> Mood.HUNGRY
            Need.FUN -> Mood.BORED
            Need.CLEAN -> Mood.DIRTY
            Need.WALK -> Mood.RESTLESS
            Need.LOVE -> Mood.LONELY
            Need.ENERGY -> Mood.TIRED
            null -> if (species.needs.all { this[it] > 60 } && poops == 0) Mood.HAPPY else Mood.FINE
        }
    }

    /** The care that it is asking for. */
    val wish: Care? get() = when (mood) {
        Mood.SICK -> Care.CURE
        Mood.HUNGRY -> Care.FEED
        Mood.BORED -> Care.PLAY
        Mood.DIRTY -> Care.CLEAN
        Mood.RESTLESS -> Care.WALK
        Mood.LONELY -> Care.CUDDLE
        Mood.TIRED -> Care.SLEEP
        else -> null
    }

    /** The buttons to show: with the pet ill, the medicine takes the place of the toy. */
    val cares: List<Care> get() = species.cares.map { if (sick && it == Care.PLAY) Care.CURE else it }

    /** Without adjectives that need a gender, because the app doesn't ask. */
    val status: String get() = when (mood) {
        Mood.SICK -> "$name no se siente bien"
        Mood.ASLEEP -> "$name duerme"
        Mood.HUNGRY -> "$name tiene hambre"
        Mood.BORED -> "$name quiere jugar"
        Mood.DIRTY -> when (species) {
            Species.CAT -> "Piedritas sucias"
            Species.FISH -> "Quiere agua limpia"
            else -> if (poops > 0) "Hay que limpiar" else "$name necesita un baño"
        }
        Mood.RESTLESS -> "$name quiere salir"
        Mood.LONELY -> "$name quiere mimos"
        Mood.TIRED -> "$name tiene sueño"
        Mood.FINE, Mood.HAPPY -> when {
            months > 0 -> "¡$name cumple ${Moment.months(months)}!"
            // Now and then it lets its character show.
            trait != null && time / HOUR % 3 != 0L -> when (trait!!) {
                Trait.PLAYFUL -> if (time / HOUR % 3 == 1L) "$name trama algo…" else "¿Y si hacemos lío?"
                Trait.CUDDLY -> if (time / HOUR % 3 == 1L) "$name te estaba esperando" else "$name quiere upa"
                Trait.CALM -> if (time / HOUR % 3 == 1L) "$name mira pasar el día" else "Qué paz, ¿no?"
            }
            mood == Mood.HAPPY -> "¡$name está feliz!"
            else -> "$name está bien"
        }
    }

    val bondText get() = when {
        bond >= 120 -> "Son inseparables"
        bond >= 60 -> "Te quiere muchísimo"
        bond >= 20 -> "Ya confía en vos"
        else -> "Se están conociendo"
    }

    fun ageText(now: Long): String {
        val days = ((now - born) / DAY).toInt()
        return when { days <= 0 -> "Llegó hoy"; days == 1 -> "1 día con vos"; else -> "$days días con vos" }
    }

    /** Everything that can be seen from outside. If it doesn't change, neither does the widget. */
    private fun look(now: Long, zone: TimeZone) = listOf(mood, stage, months, poops, asleep, verySad, dayTime(now, zone), species.needs.map { (this[it] / 10).toInt() })

    /** When the widget will need a new picture. */
    fun nextChange(now: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val copy = copy(); copy.advance(now, zone)
        val before = copy.look(now, zone)
        var t = now
        while (t < now + 6 * HOUR) {
            t += 10 * MINUTE
            copy.advance(t, zone)
            if (copy.look(t, zone) != before) break
        }
        return maxOf(t, now + 20 * MINUTE)
    }

    fun copy() = Pet(species, color, name, born).also { p ->
        for (n in Need.entries) p[n] = this[n]
        p.time = time; p.asleep = asleep; p.sick = sick; p.awakeUntil = awakeUntil; p.poops = poops; p.digestion = digestion
        p.neglect = neglect; p.bond = bond; p.hat = hat; p.cuddleDay = cuddleDay; p.cuddles = cuddles
        p.growth = growth; habits.copyInto(p.habits); p.trait = trait; p.practice.putAll(practice); p.practiceDay = practiceDay; p.practiceToday = practiceToday
        p.finds.putAll(finds); p.decor.putAll(decor); p.album.addAll(album); p.seen = seen; p.askAge = askAge
    }

    class Answer(val done: Boolean, val text: String, val find: Find? = null)

    companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        const val WEEK = 7 * DAY
        const val LOW = 30.0
        const val MAX_POOPS = 3
        private const val STEP = 5 * MINUTE
        private const val HOURS_TO_ILLNESS = 10.0

        fun dayTime(now: Long, zone: TimeZone = TimeZone.getDefault()): DayTime {
            val minutes = Math.floorMod(now + zone.getOffset(now), DAY) / MINUTE
            return when {
                minutes < 8 * 60 || minutes >= 22 * 60 -> DayTime.NIGHT
                minutes >= 19 * 60 -> DayTime.EVENING
                else -> DayTime.DAY
            }
        }
    }
}

/** Things to wear. They are earned with affection; the Christmas hat only comes out in season. */
enum class Hat(val id: String, val label: String, val bond: Int) {
    ORANGE("mandarina", "Mandarina", 0), BOW("mono", "Moño", 20), PARTY("cumple", "Gorrito de fiesta", 60),
    CROWN("corona", "Corona", 120), XMAS("navidad", "Gorro navideño", 0);

    fun inSeason(now: Long, zone: TimeZone = TimeZone.getDefault()): Boolean {
        if (this != XMAS) return true
        val c = java.util.Calendar.getInstance(zone).apply { timeInMillis = now }
        val month = c.get(java.util.Calendar.MONTH); val day = c.get(java.util.Calendar.DAY_OF_MONTH)
        return month == java.util.Calendar.DECEMBER || month == java.util.Calendar.JANUARY && day <= 6
    }

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } }
}
