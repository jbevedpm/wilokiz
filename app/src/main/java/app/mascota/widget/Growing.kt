package app.mascota.widget

import java.util.Calendar
import java.util.TimeZone

/** The ages. [letter] ends the name of its drawings, and [drop] is how much lower its head is. */
enum class Stage(val letter: String, val days: Double, val drop: Int) {
    BABY("b", 0.0, 11), YOUNG("j", 3.0, 5), ADULT("", 10.0, 0);

    fun label(species: Species) = when (this) {
        BABY -> if (species == Species.DOG) "Cachorro" else "Bebé"
        YOUNG -> "Joven"
        ADULT -> "Grande"
    }

    companion object { fun of(growth: Double) = entries.last { growth >= it.days } }
}

/** Its character, which comes out of how it is brought up. The labels avoid adjectives with gender. */
enum class Trait(val label: String, val why: String) {
    PLAYFUL("Pura travesura", "por tanto jugar, pasear y practicar trucos"),
    CUDDLY("Puro mimo", "por tantos mimos"),
    CALM("Pura calma", "por dormir tan bien")
}

/** Tricks, in the order in which each animal learns them. */
enum class Trick(val label: String, val learned: String) {
    PAW("Saludar", "saludar"), SPIN("Girar", "girar"), ROLL("Rodar", "rodar"), HOOP("Saltar el aro", "saltar el aro"), SING("Cantar", "cantar"),
    BUBBLES("Hacer burbujas", "hacer burbujas"), BALANCE("Hacer equilibrio", "hacer equilibrio"), RAIN("Hacer llover", "hacer llover");

    companion object {
        /** Times it has to practise to learn one. */
        const val TIMES = 5
        const val A_DAY = 6

        fun of(species: Species) = when (species) {
            Species.DOG -> listOf(PAW, SPIN, ROLL, HOOP)
            Species.CAT -> listOf(PAW, SPIN, SING, HOOP)
            Species.FISH -> listOf(BUBBLES, SPIN, ROLL, HOOP)
            Species.CAPYBARA -> listOf(PAW, SPIN, ROLL, BALANCE)
            Species.PONY -> listOf(PAW, SPIN, SING, HOOP)
            Species.CLOUD -> listOf(RAIN, SPIN, SING, HOOP)
        }

        /** The first two are for any age; the third has to wait until it's young and the last until it's grown up. */
        fun age(species: Species, trick: Trick) = when (of(species).indexOf(trick)) { 0, 1 -> Stage.BABY; 2 -> Stage.YOUNG; else -> Stage.ADULT }
    }
}

/** What it may find. The higher [often], the easier. */
enum class Find(val id: String, val label: String, val found: String, val often: Int) {
    STICK("palito", "Palito", "un palito", 5), FLOWER("flor", "Flor", "una flor", 5), STONE("piedrita", "Piedrita", "una piedrita", 5), LEAF("hoja", "Hoja", "una hoja", 5),
    FEATHER("pluma", "Pluma", "una pluma", 3), BUTTON("boton", "Botón", "un botón", 3), SNAIL("caracol", "Caracol", "un caracol", 3), MARBLE("bolita", "Bolita", "una bolita", 3),
    BONE("huesito", "Hueso raro", "un hueso raro", 1), CLOVER("trebol", "Trébol", "un trébol de cuatro hojas", 1), KEY("llave", "Llave", "una llave", 1), STAR("estrella", "Estrella", "una estrella", 1);

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } }
}

enum class Place(val id: String, val label: String) { RUG("alfombra", "Alfombra"), WALL("pared", "Pared"), GARLAND("guirnalda", "Guirnalda"), LEFT("izquierda", "A la izquierda"), RIGHT("derecha", "A la derecha") }

/** Things for the home. Each one comes with something found, or from the start. */
enum class Decor(val id: String, val label: String, val needs: Find?, vararg val places: Place) {
    STRIPES("rayas", "Rayas", null, Place.RUG), HEARTS("corazones", "Corazones", Find.FLOWER, Place.RUG), SKY("cielo", "Cielo", Find.STAR, Place.RUG), LEAVES("hojas", "Hojas", Find.LEAF, Place.RUG),
    BLUE("celeste", "Celeste", null, Place.WALL), PINK("rosa", "Rosa", null, Place.WALL), GREEN("verde", "Verde", Find.CLOVER, Place.WALL),
    FLAGS("banderines", "Banderines", Find.BUTTON, Place.GARLAND), LIGHTS("luces", "Luces", Find.MARBLE, Place.GARLAND), STARS("estrellas", "Estrellas", Find.FEATHER, Place.GARLAND),
    POT("maceta", "Maceta", null, Place.LEFT, Place.RIGHT), HOUSE("casita", "Casita", Find.BONE, Place.LEFT, Place.RIGHT), LAMP("lampara", "Lámpara", Find.KEY, Place.LEFT, Place.RIGHT),
    TREE("arbolito", "Arbolito", Find.STICK, Place.LEFT, Place.RIGHT), SHELF("repisa", "Repisa", Find.SNAIL, Place.LEFT, Place.RIGHT), MILL("molinillo", "Molinillo", Find.STONE, Place.LEFT, Place.RIGHT);

    fun fits(species: Species) = places.any { it in places(species) }

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
        /** Only the dog and the cat have walls, and there's no point in a rug under water. */
        fun places(species: Species) = Place.entries.filter { (it != Place.WALL || species == Species.DOG || species == Species.CAT) && (it != Place.RUG || species != Species.FISH) }
    }
}

enum class Event { ADOPTED, GREW, TRICK, FIND, BOND, MONTHS, CURED, PHOTO }

/** A picture of the album: what happened and what everything looked like. It's drawn again each time. */
class Moment(val event: Event, val time: Long, val stage: Stage, val color: Int, val hat: Hat?, val detail: String = "", val decor: Map<Place, Decor> = emptyMap()) {
    fun title(species: Species): String = when (event) {
        Event.ADOPTED -> "El primer día"
        Event.GREW -> if (stage == Stage.YOUNG) "Pegó el estirón" else "¡Ya es grande!"
        Event.TRICK -> "Aprendió a ${Trick.entries.firstOrNull { it.name == detail }?.learned}"
        Event.FIND -> "Su primer hallazgo"
        Event.BOND -> detail
        Event.MONTHS -> months(detail.toIntOrNull() ?: 1).replaceFirstChar { it.uppercase() } + " con vos"
        Event.CURED -> "Se curó"
        Event.PHOTO -> "Foto"
    }

    companion object {
        fun months(n: Int) = when { n % 12 != 0 -> if (n == 1) "1 mes" else "$n meses"; n == 12 -> "1 año"; else -> "${n / 12} años" }

        /** How many months it completes today, or 0 if it's any other day. */
        fun anniversary(born: Long, now: Long, zone: TimeZone): Int {
            val a = Calendar.getInstance(zone).apply { timeInMillis = born }
            val b = Calendar.getInstance(zone).apply { timeInMillis = now }
            // Born on the 31st: in shorter months, the last day.
            if (b.get(Calendar.DAY_OF_MONTH) != minOf(a.get(Calendar.DAY_OF_MONTH), b.getActualMaximum(Calendar.DAY_OF_MONTH))) return 0
            return maxOf(0, (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + b.get(Calendar.MONTH) - a.get(Calendar.MONTH))
        }
    }
}
