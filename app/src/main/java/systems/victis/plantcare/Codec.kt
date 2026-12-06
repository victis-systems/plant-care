package systems.victis.plantcare

import org.json.JSONArray
import org.json.JSONObject

/**
 * Turns plants into JSON and back: the app's own save file and the backup file the person keeps.
 * Reading is forgiving: an unknown or broken field is skipped, never a crash.
 */
object Codec {
    const val FORMAT = "plant-care"
    const val VERSION = 1

    fun encode(plants: List<Plant>, withPhotos: Boolean = true): String {
        val arr = JSONArray()
        plants.forEach { arr.put(plant(it, withPhotos)) }
        return JSONObject().put("format", FORMAT).put("version", VERSION).put("plants", arr).toString(1)
    }

    private fun plant(p: Plant, withPhotos: Boolean): JSONObject {
        val o = JSONObject()
            .put("id", p.id).put("name", p.name).put("room", p.room)
            .put("waterSummer", p.waterSummer).put("waterWinter", p.waterWinter)
            .put("note", p.note).put("created", p.created).put("learnFrom", p.learnFrom)
        p.speciesId?.let { o.put("species", it) }
        if (withPhotos) p.photo?.let { o.put("photo", it) }
        o.put("every", JSONObject().also { j -> p.every.forEach { (c, n) -> if (n > 0) j.put(c.key, n) } })
        o.put("last", JSONObject().also { j -> p.last.forEach { (c, d) -> j.put(c.key, d) } })
        o.put("snooze", JSONObject().also { j -> p.snooze.forEach { (c, d) -> j.put(c.key, d) } })
        val log = JSONArray()
        p.log.forEach { e -> log.put(JSONArray().put(e.day).put(e.care.key).put(e.kind.key)) }
        o.put("log", log)
        return o
    }

    class BadFile(msg: String) : Exception(msg)

    /** Reads a save or backup file. Throws [BadFile] if it isn't one of ours at all. */
    fun decode(text: String): List<Plant> {
        val root = try { JSONObject(text) } catch (e: Exception) { throw BadFile("This file isn't a plant backup.") }
        if (root.optString("format") != FORMAT) throw BadFile("This file isn't a plant backup.")
        if (root.optInt("version", 0) > VERSION) throw BadFile("This backup comes from a newer version of the app. Update the app first.")
        val arr = root.optJSONArray("plants") ?: return emptyList()
        val out = ArrayList<Plant>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val p = try { plant(o) } catch (e: Exception) { null } ?: continue
            if (seen.add(p.id)) out += p
        }
        return out
    }

    private fun days(n: Int) = n.coerceIn(1, Plant.MAX_DAYS)

    private fun careMap(o: JSONObject?): Map<Care, Long> {
        if (o == null) return emptyMap()
        val m = LinkedHashMap<Care, Long>()
        for (k in o.keys()) { val c = Care.of(k) ?: continue; val v = o.optLong(k, Long.MIN_VALUE); if (v != Long.MIN_VALUE) m[c] = v }
        return m
    }

    private fun plant(o: JSONObject): Plant? {
        val id = o.optString("id").takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
        val name = o.optString("name").trim().take(80).ifBlank { return null }
        val every = careMap(o.optJSONObject("every")).mapValues { it.value.toInt().coerceIn(0, Plant.MAX_DAYS) }
            .filter { it.key != Care.WATER && it.value > 0 }
        val log = ArrayList<CareEvent>()
        o.optJSONArray("log")?.let { a ->
            for (i in 0 until a.length()) {
                val e = a.optJSONArray(i) ?: continue
                val c = Care.of(e.optString(1)) ?: continue
                val k = EventKind.of(e.optString(2)) ?: continue
                log += CareEvent(e.optLong(0), c, k)
            }
        }
        val photo = o.optString("photo").takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,64}\\.jpg")) }
        return Plant(
            id = id,
            name = name,
            room = o.optString("room").trim().take(40),
            speciesId = o.optString("species").takeIf { it.isNotBlank() && Guide.byId(it) != null },
            waterSummer = days(o.optInt("waterSummer", 7)),
            waterWinter = days(o.optInt("waterWinter", 10)),
            every = every,
            last = careMap(o.optJSONObject("last")),
            snooze = careMap(o.optJSONObject("snooze")),
            log = log.takeLast(Plant.MAX_LOG),
            note = o.optString("note").take(500),
            photo = photo,
            created = o.optLong("created", 0),
            learnFrom = o.optLong("learnFrom", 0),
        )
    }
}
