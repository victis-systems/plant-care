package systems.victis.plantcare

// Plain data and rules. Nothing in this file touches Android, so the unit tests run it on any computer.

/** The kinds of care the app reminds about. [key] is what the backup file stores. */
enum class Care(val key: String, val label: String, val done: String) {
    WATER("water", "Water", "Watered"),
    FEED("feed", "Feed", "Fed"),
    MIST("mist", "Mist", "Misted"),
    ROTATE("rotate", "Turn the pot", "Turned"),
    CLEAN("clean", "Wipe the leaves", "Wiped"),
    PRUNE("prune", "Trim", "Trimmed"),
    REPOT("repot", "Check if it needs a bigger pot", "Checked");

    companion object {
        fun of(key: String): Care? = values().firstOrNull { it.key == key }
    }
}

/** How much light a plant wants, with the light-meter range (lux) that fits it. */
enum class Light(val key: String, val label: String, val minLux: Int, val tooBrightLux: Int) {
    LOW("low", "Low light is fine", 250, 20_000),
    MEDIUM("medium", "Medium light", 2_500, 20_000),
    BRIGHT("bright", "Bright light, little direct sun", 10_000, 40_000),
    SUN("sun", "Direct sun", 20_000, Int.MAX_VALUE);

    companion object {
        fun of(key: String?): Light? = values().firstOrNull { it.key == key }
    }
}

enum class EventKind(val key: String) {
    DONE("done"), STILL_WET("wet"), SKIPPED("skip");

    companion object {
        fun of(key: String): EventKind? = values().firstOrNull { it.key == key }
    }
}

data class CareEvent(val day: Long, val care: Care, val kind: EventKind)

/**
 * One plant. Days are counted as java.time epoch days (days since 1970-01-01), so there are no time
 * zones to get wrong. [waterSummer] and [waterWinter] are "water every N days" in the warm and the cool
 * part of the year; the app moves smoothly between them with the seasons.
 */
data class Plant(
    val id: String,
    val name: String,
    val room: String,
    val speciesId: String? = null,
    val waterSummer: Int = 7,
    val waterWinter: Int = 10,
    /** Every N days for each care other than water. Missing or 0 means no reminder for it. */
    val every: Map<Care, Int> = emptyMap(),
    /** The day each care was last done (or skipped). */
    val last: Map<Care, Long> = emptyMap(),
    /** "Remind me again on" day, set by "Still wet". */
    val snooze: Map<Care, Long> = emptyMap(),
    val log: List<CareEvent> = emptyList(),
    val note: String = "",
    val photo: String? = null,
    val created: Long = 0,
    /** Watering gaps before this day no longer count towards a suggestion (set when one is answered). */
    val learnFrom: Long = 0,
) {
    val species: Species? get() = speciesId?.let { Guide.byId(it) }

    fun withEvent(e: CareEvent): Plant = copy(log = (log + e).takeLast(MAX_LOG))

    companion object {
        const val MAX_LOG = 300
        const val MAX_DAYS = 365
    }
}

enum class Hemisphere { NORTH, SOUTH }

data class Settings(
    val hemisphere: Hemisphere = Hemisphere.NORTH,
    val pauseFeedInWinter: Boolean = true,
    /** Hour of the day (0-23) the daily reminder comes. */
    val remindHour: Int = 9,
    val remindMinute: Int = 0,
    val tripFrom: Long? = null,
    val tripTo: Long? = null,
    val quietOnTrip: Boolean = true,
)
