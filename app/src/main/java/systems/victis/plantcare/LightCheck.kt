package systems.victis.plantcare

/** Reads the phone's light sensor value (lux) against what a plant wants. */
object LightCheck {

    enum class Verdict { TOO_DARK, GOOD, TOO_BRIGHT }

    /** What a reading means on its own, for the light meter with no plant chosen. */
    fun describe(lux: Float): String = when {
        lux < 250 -> "Very dark. Too dark for almost any plant."
        lux < 2_500 -> "Low light. Fine for snake plants, ZZ plants, pothos and peace lilies."
        lux < 10_000 -> "Medium light. Good for most leafy houseplants."
        lux < 20_000 -> "Bright light, little direct sun. Good for monstera, figs and palms."
        else -> "Direct sun. Good for cacti, succulents and herbs; too strong for many leafy plants."
    }

    fun verdict(lux: Float, need: Light): Verdict = when {
        lux < need.minLux -> Verdict.TOO_DARK
        lux > need.tooBrightLux -> Verdict.TOO_BRIGHT
        else -> Verdict.GOOD
    }

    fun advice(lux: Float, need: Light): String = when (verdict(lux, need)) {
        Verdict.TOO_DARK -> "Too dark for this plant. Try a spot closer to a window."
        Verdict.TOO_BRIGHT -> "Strong direct sun here. This plant may scorch; try a spot a little back from the window or behind a sheer curtain."
        Verdict.GOOD -> "Good spot for this plant."
    }

    /**
     * Smooths the sensor's jumpy readings: the middle value of the readings from the last
     * [windowMs] milliseconds. Light sensors only report when the light changes, so a single
     * reading stands on its own until the next one comes.
     */
    class Smoother(private val windowMs: Long = 1_500) {
        private val values = ArrayDeque<Pair<Long, Float>>()
        fun add(v: Float, atMs: Long): Float {
            if (v.isNaN() || v < 0f) return value()
            values.addLast(atMs to v)
            while (values.size > 1 && values.first().first < atMs - windowMs) values.removeFirst()
            while (values.size > 50) values.removeFirst()
            return value()
        }
        fun value(): Float {
            if (values.isEmpty()) return 0f
            val sorted = values.map { it.second }.sorted()
            return if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        }
    }
}
