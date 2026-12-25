package app.mascota.widget

import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class PetTest {
    private val zone = TimeZone.getTimeZone("America/Argentina/Buenos_Aires")
    private val noon = 1_767_193_200_000L // 31/12/2025 12:00 in Buenos Aires
    private fun pet(s: Species = Species.DOG) = Pet(s, 0, "Pancho", noon)

    @Test fun clock() {
        assertEquals(DayTime.DAY, Pet.dayTime(noon, zone)); assertEquals(DayTime.EVENING, Pet.dayTime(noon + 7 * Pet.HOUR, zone))
        assertEquals(DayTime.NIGHT, Pet.dayTime(noon + 10 * Pet.HOUR, zone)); assertEquals(DayTime.DAY, Pet.dayTime(noon + 20 * Pet.HOUR, zone))
    }

    @Test fun sleepsAtNightAndWakesRested() = Species.entries.forEach { s ->
        val p = pet(s)
        p.advance(noon + 11 * Pet.HOUR, zone); assertTrue(p.asleep)
        p.advance(noon + 21 * Pet.HOUR, zone); assertFalse(p.asleep); assertTrue(p[Need.ENERGY] > 85)
        assertFalse("one day alone doesn't make it ill", p.sick)
    }

    @Test fun oneBigStepEqualsManySmallOnes() {
        val a = pet(); val b = pet()
        a.advance(noon + 30 * Pet.HOUR, zone)
        for (i in 1..30 * 60 * 2) b.advance(noon + i * 30_000L, zone)
        for (n in a.species.needs) assertEquals(n.name, a[n], b[n], 1.5)
        assertEquals(a.asleep, b.asleep)
    }

    @Test fun neglectMakesItIllButNeverWorse() = Species.entries.forEach { s ->
        val p = pet(s)
        p.advance(noon + 3 * Pet.DAY, zone); assertTrue("$s", p.sick)
        p.advance(noon + 400 * Pet.DAY, zone); assertTrue(p.sick)
        val now = noon + 400 * Pet.DAY
        assertFalse(p.care(Care.PLAY, now, zone).done)
        assertTrue(p.cares.contains(Care.CURE)); assertTrue(p.care(Care.CURE, now, zone).done)
        assertFalse(p.sick); assertTrue(s.needs.all { p[it] >= 35 })
        p.advance(now + Pet.HOUR, zone); assertFalse(p.sick)
    }

    /** A person who looks in three times a day. */
    @Test fun ordinaryCareKeepsItWell() = Species.entries.forEach { s ->
        val p = pet(s); var low = 100.0
        for (day in 0 until 10) for (h in listOf(0, 7, 21)) {
            val now = noon + day * Pet.DAY + h * Pet.HOUR
            p.advance(now, zone); low = minOf(low, s.needs.minOf { p[it] })
            for (c in s.cares - Care.SLEEP) repeat(2) { p.care(c, now, zone) }
        }
        assertFalse(p.sick); assertTrue("$s never got under $low", low > 5); assertTrue("bond ${p.bond}", p.bond > 20)
    }

    @Test fun refusals() {
        val p = pet(); p[Need.FOOD] = 95.0; p[Need.CLEAN] = 100.0
        assertFalse(p.care(Care.FEED, noon, zone).done); assertFalse(p.care(Care.CLEAN, noon, zone).done); assertFalse(p.care(Care.CURE, noon, zone).done)
        p[Need.ENERGY] = 99.0; assertFalse(p.care(Care.SLEEP, noon, zone).done); assertFalse(p.asleep)
    }

    @Test fun poopsAfterMealsAndTheWalkSavesIt() {
        val p = pet(); p[Need.FOOD] = 20.0; assertTrue(p.care(Care.FEED, noon, zone).done)
        p.advance(noon + 4 * Pet.HOUR, zone); assertEquals(1, p.poops); p.pickUpPoop(); assertEquals(0, p.poops)
        p.care(Care.FEED, noon + 4 * Pet.HOUR, zone); p.care(Care.WALK, noon + 5 * Pet.HOUR, zone); p.advance(noon + 9 * Pet.HOUR, zone); assertEquals(0, p.poops)
    }

    @Test fun nightVisit() {
        val p = pet(); val night = noon + 13 * Pet.HOUR
        p.advance(night, zone); assertTrue(p.asleep)
        assertTrue(p.care(Care.SLEEP, night, zone).done); assertFalse(p.asleep)
        p.advance(night + 5 * Pet.MINUTE, zone); assertFalse(p.asleep)
        p.advance(night + 25 * Pet.MINUTE, zone); assertTrue(p.asleep)
        assertTrue(p.care(Care.FEED, night + 30 * Pet.MINUTE, zone).done); assertFalse(p.asleep)
        assertTrue(p.care(Care.SLEEP, night + 31 * Pet.MINUTE, zone).done); assertTrue(p.asleep)
        p.advance(night + 32 * Pet.MINUTE, zone); assertTrue(p.asleep)
    }

    @Test fun clockGoingBack() {
        val p = pet(); p.advance(noon + 5 * Pet.HOUR, zone); val food = p[Need.FOOD]
        p.advance(noon, zone); assertEquals(food, p[Need.FOOD], .001); p.advance(noon + Pet.HOUR, zone); assertTrue(p[Need.FOOD] < food)
    }

    @Test fun alarmsAreFewAndNeverStop() {
        val p = pet(); var now = noon; var count = 0
        while (now < noon + Pet.DAY) { val next = p.nextChange(now, zone); assertTrue(next >= now + 20 * Pet.MINUTE && next <= now + 6 * Pet.HOUR + Pet.HOUR); now = next; p.advance(now, zone); count++ }
        println("alarms a day: $count"); assertTrue(count < 60)
    }

    /** The app and the drawings must agree, and what was saved with 0.1 must look the same. */
    @Test fun looksMatchTheDrawings() {
        val drawn = java.io.File("src/main/assets/arte/razas.txt").readLines().filter { it.isNotBlank() }
        assertEquals(drawn, Species.entries.flatMap { s -> s.looks.map { "${s.id}|${it.breed}|${it.color}" } })
        assertEquals(listOf("Caramelo", "Manchado", "Negro"), Species.DOG.looks.take(3).map { it.color })
        assertEquals(listOf("Naranja", "Gris", "Negro"), Species.CAT.looks.take(3).map { it.color })
    }

    // ---------------------------------------------------------------- growing up

    /** Three visits a day, with the given things each time. */
    private fun raise(p: Pet, days: Int, vararg cares: Care, from: Long = noon) {
        for (day in 0 until days) for (h in listOf(0, 7, 21)) { val t = from + day * Pet.DAY + h * Pet.HOUR; for (c in cares) p.care(c, t, zone, kotlin.random.Random(day)) }
        p.advance(from + days * Pet.DAY, zone)
    }

    @Test fun growsUp() = Species.entries.forEach { s ->
        val p = pet(s); val all = (s.cares - Care.SLEEP).toTypedArray()
        raise(p, 2, *all); assertEquals(Stage.BABY, p.stage)
        raise(p, 2, *all, from = noon + 2 * Pet.DAY); assertEquals("$s ${p.growth}", Stage.YOUNG, p.stage)
        raise(p, 9, *all, from = noon + 4 * Pet.DAY); assertEquals("$s ${p.growth}", Stage.ADULT, p.stage)
        assertEquals(2, p.album.count { it.event == Event.GREW }); assertNotNull(p.trait)
        val t = p.trait; raise(p, 5, Care.FEED, Care.CUDDLE, from = noon + 13 * Pet.DAY); assertEquals("grown up, it doesn't change", t, p.trait)
    }

    @Test fun neglectSlowsGrowthButNeverUndoesIt() {
        val p = pet(); p.advance(noon + 5 * Pet.DAY, zone); assertEquals(Stage.BABY, p.stage); assertTrue(p.growth > .5)
        val g = p.growth; p.advance(noon + 50 * Pet.DAY, zone); assertTrue(p.growth >= g); assertEquals(Stage.BABY, p.stage)
    }

    @Test fun characterComesFromTheUpbringing() {
        val a = pet(); raise(a, 9, Care.FEED, Care.CLEAN, Care.PLAY, Care.WALK); assertEquals(Trait.PLAYFUL, a.trait)
        val b = pet(); raise(b, 9, Care.FEED, Care.CLEAN, Care.CUDDLE, Care.CUDDLE, Care.CUDDLE); assertEquals(Trait.CUDDLY, b.trait)
        val c = pet(); for (d in 0 until 9) { c.care(Care.FEED, noon + d * Pet.DAY, zone); c.care(Care.FEED, noon + d * Pet.DAY + 7 * Pet.HOUR, zone); c.care(Care.CLEAN, noon + d * Pet.DAY, zone) }; assertEquals(Trait.CALM, c.trait)
    }

    @Test fun tricks() = Species.entries.forEach { s ->
        val p = pet(s); assertEquals(4, p.tricks.size); val (first, second, third, last) = p.tricks
        assertFalse(p.trick(third, noon, zone).done); assertFalse(p.trick(last, noon, zone).done)
        repeat(4) { assertTrue(p.trick(first, noon, zone).done) }; assertFalse(p.knows(first)); assertNull(p.showsOff(noon))
        assertTrue(p.trick(first, noon, zone).text.startsWith("¡Aprendió")); assertTrue(p.knows(first)); assertEquals(1, p.album.count { it.event == Event.TRICK })
        assertTrue(p.trick(second, noon, zone).done); assertFalse("six a day", p.trick(second, noon, zone).done); assertTrue("but it can show off", p.trick(first, noon, zone).done)
        p.growth = 10.0; p.advance(noon + 19 * Pet.HOUR, zone); p.sick = false; p[Need.FOOD] = 80.0; p[Need.ENERGY] = 80.0; assertTrue(p.trick(last, noon + 19 * Pet.HOUR, zone).done)
        p.sick = true; assertFalse(p.trick(first, noon + 19 * Pet.HOUR, zone).done)
    }

    @Test fun walksTurnThingsUp() {
        val p = pet(); val r = kotlin.random.Random(7); var walks = 0
        while (p.finds.size < Find.entries.size) { p[Need.WALK] = 0.0; p[Need.ENERGY] = 90.0; assertNotNull(p.care(Care.WALK, noon, zone, r).find); walks++ }
        println("walks to find everything: $walks"); assertTrue(walks in 12..60); assertEquals(walks, p.finds.values.sum()); assertEquals(1, p.album.count { it.event == Event.FIND })
        val c = pet(Species.CAT); var found = 0; repeat(40) { c[Need.FUN] = 0.0; c[Need.ENERGY] = 90.0; if (c.care(Care.PLAY, noon, zone, r).find != null) found++ }; assertTrue(found in 8..32)
        val d = pet(); assertNull(d.care(Care.PLAY, noon, zone, r).find)
    }

    @Test fun everythingInTheHomeCanBeEarned() {
        for (s in Species.entries) for (d in Decor.entries.filter { it.fits(s) }) assertTrue(d.needs == null || d.needs in Find.entries)
        assertEquals(Decor.entries.count { it.needs != null }, Decor.entries.mapNotNull { it.needs }.toSet().size)
        for (d in Decor.entries) assertTrue(d.id, java.io.File("src/main/assets/arte/" + if (Place.WALL in d.places) "fondo_gato_${d.id}_noche.png" else "deco_${d.id}.png").exists())
    }

    @Test fun anniversaries() {
        fun at(y: Int, m: Int, d: Int) = java.util.Calendar.getInstance(zone).apply { set(y, m - 1, d, 12, 0, 0) }.timeInMillis
        val born = at(2026, 1, 31)
        assertEquals(0, Moment.anniversary(born, born, zone)); assertEquals(1, Moment.anniversary(born, at(2026, 2, 28), zone)); assertEquals(0, Moment.anniversary(born, at(2026, 3, 30), zone))
        assertEquals(2, Moment.anniversary(born, at(2026, 3, 31), zone)); assertEquals(12, Moment.anniversary(born, at(2027, 1, 31), zone)); assertEquals("1 año", Moment.months(12)); assertEquals("13 meses", Moment.months(13))
        val p = Pet(Species.DOG, 0, "Pancho", at(2026, 1, 15)); p.time = at(2026, 2, 14)
        p.advance(at(2026, 2, 15), zone); assertEquals(1, p.months); p.advance(at(2026, 2, 15) + Pet.HOUR, zone); p.advance(at(2026, 2, 16), zone); assertEquals(0, p.months); assertEquals(1, p.album.count { it.event == Event.MONTHS })
    }

    @Test fun everyDrawingHasItsAges() {
        val anchors = java.io.File("src/main/assets/arte/anclas.txt").readLines().filter { it.isNotBlank() }.map { it.split(" ").let { l -> "${l[0]} ${l[1]}" } }.toSet()
        for (s in Species.entries) for (i in s.looks.indices) for (g in Stage.entries) { assertTrue(java.io.File("src/main/assets/arte/${s.id}$i${g.letter}.png").exists()); for (f in Art.FRAMES) assertTrue("${s.id}$i${g.letter} $f" in anchors) }
    }

    @Test fun xmasHat() { assertTrue(Hat.XMAS.inSeason(noon, zone)); assertFalse(Hat.XMAS.inSeason(noon + 30 * Pet.DAY, zone)) }
}
