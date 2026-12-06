package systems.victis.plantcare

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** One thing to do: [care] for [plant], due on [due]. */
data class Job(val plant: Plant, val care: Care, val due: Long) {
    fun lateBy(today: Long): Long = today - due
}

object Schedule {

    /**
     * How far into the cool season a day is: 0 = full growing season, 1 = full winter rest.
     * North: December to February are winter, November and March halfway. South is six months on.
     */
    fun winterWeight(day: Long, hemisphere: Hemisphere): Double {
        var month = LocalDate.ofEpochDay(day).monthValue
        if (hemisphere == Hemisphere.SOUTH) month = (month + 5) % 12 + 1
        return when (month) {
            12, 1, 2 -> 1.0
            11, 3 -> 0.5
            else -> 0.0
        }
    }

    /** "Water every N days" for [plant] on [day], moved between its summer and winter numbers. */
    fun waterEvery(plant: Plant, day: Long, s: Settings): Int {
        val w = winterWeight(day, s.hemisphere)
        val n = plant.waterSummer + (plant.waterWinter - plant.waterSummer) * w
        return n.roundToInt().coerceIn(1, Plant.MAX_DAYS)
    }

    fun every(plant: Plant, care: Care, day: Long, s: Settings): Int =
        if (care == Care.WATER) waterEvery(plant, day, s) else (plant.every[care] ?: 0)

    /** True when feeding is paused for the winter rest. */
    fun feedResting(day: Long, s: Settings): Boolean =
        s.pauseFeedInWinter && winterWeight(day, s.hemisphere) >= 0.5

    /** The day [care] is next due for [plant], or null if there is no reminder for it. */
    fun due(plant: Plant, care: Care, today: Long, s: Settings): Long? {
        val n = every(plant, care, today, s)
        if (n <= 0) return null
        if (care == Care.FEED && feedResting(today, s)) return null
        val last = plant.last[care]
        // Never done: due from the day the plant was added (water), or one cycle later (other care).
        val base = when {
            last != null -> last + n
            care == Care.WATER -> plant.created
            else -> plant.created + n
        }
        val snooze = plant.snooze[care] ?: Long.MIN_VALUE
        return max(base, snooze)
    }

    fun jobs(plants: List<Plant>, today: Long, s: Settings): List<Job> =
        plants.flatMap { p -> Care.values().mapNotNull { c -> due(p, c, today, s)?.let { Job(p, c, it) } } }

    /** Everything due today or earlier, water first, then by room and name. */
    fun dueNow(plants: List<Plant>, today: Long, s: Settings): List<Job> =
        jobs(plants, today, s).filter { it.due <= today }
            .sortedWith(compareBy({ it.plant.room.lowercase() }, { it.care.ordinal }, { it.plant.name.lowercase() }))

    /** Everything due in the next [days] days (not today). */
    fun comingUp(plants: List<Plant>, today: Long, s: Settings, days: Int = 7): List<Job> =
        jobs(plants, today, s).filter { it.due in (today + 1)..(today + days) }
            .sortedWith(compareBy({ it.due }, { it.plant.name.lowercase() }))

    // ---- Answers to a reminder ----

    fun done(p: Plant, care: Care, today: Long): Plant =
        p.copy(last = p.last + (care to today), snooze = p.snooze - care).withEvent(CareEvent(today, care, EventKind.DONE))

    fun skip(p: Plant, care: Care, today: Long): Plant =
        p.copy(last = p.last + (care to today), snooze = p.snooze - care).withEvent(CareEvent(today, care, EventKind.SKIPPED))

    /** Soil still wet: ask again in 2 days (1 day for plants watered every 3 days or less). */
    fun stillWet(p: Plant, today: Long, s: Settings): Plant {
        val wait = if (waterEvery(p, today, s) <= 3) 1 else 2
        return p.copy(snooze = p.snooze + (Care.WATER to today + wait)).withEvent(CareEvent(today, Care.WATER, EventKind.STILL_WET))
    }

    fun undoLast(p: Plant): Plant {
        val e = p.log.lastOrNull() ?: return p
        val rest = p.log.dropLast(1)
        val prev = rest.lastOrNull { it.care == e.care && it.kind != EventKind.STILL_WET }?.day
        val last = if (e.kind == EventKind.STILL_WET) p.last else if (prev == null) p.last - e.care else p.last + (e.care to prev)
        val snooze = if (e.kind == EventKind.STILL_WET) p.snooze - e.care else p.snooze
        return p.copy(log = rest, last = last, snooze = snooze)
    }

    // ---- Learning ----

    /**
     * When the person keeps watering on a different rhythm from the schedule (for example the soil is
     * still wet at every reminder), suggest a new number. Needs 3 or more watering gaps since [Plant.learnFrom].
     * Returns the suggested "every N days" for today, or null when the schedule already fits.
     */
    fun suggestWater(p: Plant, today: Long, s: Settings): Suggestion? {
        val days = p.log.filter { it.care == Care.WATER && it.kind == EventKind.DONE && it.day >= p.learnFrom }
            .map { it.day }.distinct().sorted()
        if (days.size < 4) return null
        val ratios = days.zipWithNext().mapNotNull { (a, b) ->
            val expected = waterEvery(p, a, s).toDouble()
            val r = (b - a) / expected
            // A gap three times too long is a holiday or a forgotten week, not the plant's rhythm.
            if (b - a <= 0 || r > 3.0) null else r
        }.takeLast(6)
        if (ratios.size < 3) return null
        val r = ratios.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
        val now = waterEvery(p, today, s)
        val proposed = (now * r).roundToInt().coerceIn(1, Plant.MAX_DAYS)
        if (abs(proposed - now) < 2 || abs(r - 1.0) < 0.25) return null
        return Suggestion(now, proposed, r)
    }

    /** Accept a suggestion: both season numbers move by the same factor. */
    fun applySuggestion(p: Plant, sug: Suggestion, today: Long): Plant = p.copy(
        waterSummer = (p.waterSummer * sug.ratio).roundToInt().coerceIn(1, Plant.MAX_DAYS),
        waterWinter = (p.waterWinter * sug.ratio).roundToInt().coerceIn(1, Plant.MAX_DAYS),
        learnFrom = today,
    )

    fun dismissSuggestion(p: Plant, today: Long): Plant = p.copy(learnFrom = today)
}

data class Suggestion(val now: Int, val proposed: Int, val ratio: Double)
