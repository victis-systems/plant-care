package systems.victis.plantcare

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Plans plant care around time away: what to water before leaving and what a plant sitter needs to do. */
object Trip {

    data class SitterJob(val plant: Plant, val days: List<Long>)

    data class Plan(
        val from: Long,
        val to: Long,
        /** Water these the day before leaving. */
        val waterBefore: List<Plant>,
        /** Still need water while away, even after watering before leaving. */
        val sitter: List<SitterJob>,
        /** Fine on their own for the whole trip. */
        val fine: List<Plant>,
    )

    /** [from] is the first day away and [to] the last. */
    fun plan(plants: List<Plant>, from: Long, to: Long, today: Long, s: Settings): Plan {
        val before = maxOf(today, from - 1)
        val waterBefore = mutableListOf<Plant>()
        val sitter = mutableListOf<SitterJob>()
        val fine = mutableListOf<Plant>()
        for (p in plants.sortedWith(compareBy({ it.room.lowercase() }, { it.name.lowercase() }))) {
            val due = Schedule.due(p, Care.WATER, today, s) ?: continue
            var last: Long = if (due <= to) {
                waterBefore += p
                before
            } else {
                fine += p
                continue
            }
            val days = mutableListOf<Long>()
            while (true) {
                val next = last + Schedule.waterEvery(p, last, s)
                if (next > to || days.size > 60) break
                days += next
                last = next
            }
            if (days.isNotEmpty()) sitter += SitterJob(p, days)
        }
        return Plan(from, to, waterBefore, sitter, fine)
    }

    private val dayFmt = DateTimeFormatter.ofPattern("EEE MMM d", Locale.getDefault())

    fun day(d: Long): String = LocalDate.ofEpochDay(d).format(dayFmt)

    /** Plain text a plant sitter can read in any messaging app. */
    fun sitterText(plan: Plan, s: Settings): String = buildString {
        append("Plant care while I'm away, ").append(day(plan.from)).append(" to ").append(day(plan.to)).append("\n")
        if (plan.sitter.isEmpty()) {
            append("\nNo watering needed. I'll water everything before I leave.\n")
        } else {
            for ((room, jobs) in plan.sitter.groupBy { it.plant.room.ifBlank { "Other" } }) {
                append("\n").append(room).append("\n")
                for (j in jobs) {
                    append("- ").append(j.plant.name).append(": water on ").append(j.days.joinToString(", ") { day(it) }).append(".")
                    val tip = j.plant.species?.tip
                    if (!tip.isNullOrBlank()) append(" ").append(tip)
                    if (j.plant.note.isNotBlank()) append(" Note: ").append(j.plant.note.trim())
                    append("\n")
                }
            }
        }
        val rest = plan.fine + plan.waterBefore.filter { w -> plan.sitter.none { it.plant.id == w.id } }
        if (rest.isNotEmpty()) {
            append("\nNo water needed while I'm away: ").append(rest.joinToString(", ") { it.name }).append(".\n")
        }
        append("\nIf the soil is still wet on the day, wait a day or two. Too much water harms more plants than too little.\n")
    }
}
