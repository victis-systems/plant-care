package systems.victis.plantcare

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Keeps the plants in one file on the phone (files/plants.json) and the settings in shared preferences. */
object Store {
    private var cache: List<Plant>? = null

    private fun file(ctx: Context) = AtomicFile(File(ctx.filesDir, "plants.json"))

    fun today(): Long = LocalDate.now().toEpochDay()

    fun newId(): String = "p" + UUID.randomUUID().toString().replace("-", "").take(16)

    @Synchronized
    fun plants(ctx: Context): List<Plant> {
        cache?.let { return it }
        val f = file(ctx)
        val loaded = try {
            if (f.baseFile.exists()) Codec.decode(String(f.readFully(), Charsets.UTF_8)) else emptyList()
        } catch (e: Exception) {
            // A damaged save file is kept aside, never thrown away.
            try { f.baseFile.copyTo(File(ctx.filesDir, "plants-damaged-${System.currentTimeMillis()}.json")) } catch (_: Exception) { }
            emptyList()
        }
        cache = loaded
        return loaded
    }

    @Synchronized
    fun save(ctx: Context, plants: List<Plant>) {
        val f = file(ctx)
        val out = f.startWrite()
        try {
            out.write(Codec.encode(plants).toByteArray(Charsets.UTF_8))
            f.finishWrite(out)
            cache = plants
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    fun plant(ctx: Context, id: String?): Plant? = plants(ctx).firstOrNull { it.id == id }

    fun put(ctx: Context, p: Plant) {
        val list = plants(ctx)
        save(ctx, if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p)
    }

    fun update(ctx: Context, id: String, f: (Plant) -> Plant) {
        plant(ctx, id)?.let { put(ctx, f(it)) }
    }

    fun delete(ctx: Context, id: String) {
        plant(ctx, id)?.photo?.let { Photos.delete(ctx, it) }
        save(ctx, plants(ctx).filterNot { it.id == id })
    }

    fun rooms(ctx: Context): List<String> =
        plants(ctx).map { it.room.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    /** Forget the in-memory copy, so the next read comes from the file (used after a restore). */
    fun reload() { cache = null }

    // ---- Settings ----

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun settings(ctx: Context): Settings {
        val p = prefs(ctx)
        return Settings(
            hemisphere = if (p.getString("hemisphere", null) == "south") Hemisphere.SOUTH
            else if (p.getString("hemisphere", null) == "north") Hemisphere.NORTH else guessHemisphere(),
            pauseFeedInWinter = p.getBoolean("pauseFeed", true),
            remindHour = p.getInt("hour", 9).coerceIn(0, 23),
            remindMinute = p.getInt("minute", 0).coerceIn(0, 59),
            tripFrom = if (p.contains("tripFrom")) p.getLong("tripFrom", 0) else null,
            tripTo = if (p.contains("tripTo")) p.getLong("tripTo", 0) else null,
            quietOnTrip = p.getBoolean("quietOnTrip", true),
        )
    }

    fun saveSettings(ctx: Context, s: Settings) {
        prefs(ctx).edit()
            .putString("hemisphere", if (s.hemisphere == Hemisphere.SOUTH) "south" else "north")
            .putBoolean("pauseFeed", s.pauseFeedInWinter)
            .putInt("hour", s.remindHour).putInt("minute", s.remindMinute)
            .putBoolean("quietOnTrip", s.quietOnTrip)
            .apply {
                if (s.tripFrom != null) putLong("tripFrom", s.tripFrom) else remove("tripFrom")
                if (s.tripTo != null) putLong("tripTo", s.tripTo) else remove("tripTo")
            }
            .apply()
    }

    fun flag(ctx: Context, name: String): Boolean = prefs(ctx).getBoolean(name, false)
    fun setFlag(ctx: Context, name: String, v: Boolean = true) { prefs(ctx).edit().putBoolean(name, v).apply() }
    fun long(ctx: Context, name: String): Long = prefs(ctx).getLong(name, Long.MIN_VALUE)
    fun setLong(ctx: Context, name: String, v: Long) { prefs(ctx).edit().putLong(name, v).apply() }

    /** First guess from the phone's region; the person can change it in Settings. */
    private fun guessHemisphere(): Hemisphere {
        val south = setOf("AU", "NZ", "ZA", "AR", "CL", "UY", "PY", "BO", "PE", "BR", "NA", "BW", "ZW", "MZ", "MG", "LS", "SZ", "FJ")
        return if (java.util.Locale.getDefault().country.uppercase() in south) Hemisphere.SOUTH else Hemisphere.NORTH
    }
}
