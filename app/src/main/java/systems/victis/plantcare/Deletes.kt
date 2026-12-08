package systems.victis.plantcare

import android.app.Activity
import android.content.Context
import android.widget.Toast
import org.json.JSONObject
import systems.victis.deleteguard.DeleteGuard
import java.io.File
import java.io.IOException

/**
 * Delete protection (Derek, 2026-12-08: "Add it to all apps"): an optional PIN before anything is deleted, and
 * Recently deleted keeps what you delete for 30 days, on this phone only. The kit is systems.victis.deleteguard.
 *
 * Every delete goes through [guard]: the app's own "are you sure", then the PIN (when one is set), then a copy in
 * Recently deleted, then the delete. If the copy can't be kept, nothing is deleted. Plants are kept in the app's
 * own save format. Photos aren't copied into Recently deleted: the picture file moves to files/photos-deleted and
 * moves back when it's brought back. A picture whose Recently deleted entry has gone (after 30 days, or Empty now)
 * is removed from there the next time the app opens.
 */
object Deletes {
    const val APP = "plant-care"

    private fun bin(ctx: Context) = File(ctx.filesDir, "photos-deleted").apply { mkdirs() }

    /** Called in every screen that deletes or shows Recently deleted. A screen Android brings back on its own still has the kit ready. */
    fun setUp(a: Activity) {
        DeleteGuard.configure(a, APP, typeface = a.resources.getFont(R.font.inter))
        val app = a.applicationContext
        DeleteGuard.setRestorer { item -> restore(app, item) }
    }

    /** PIN, then [json] kept in Recently deleted, then [delete]. On a wrong PIN, Cancel, or a copy that couldn't be kept, nothing is deleted and [onNo] runs. */
    fun guard(a: Activity, what: String, kind: String, label: String, json: String, onNo: () -> Unit = {}, delete: () -> Unit) {
        setUp(a)
        DeleteGuard.allow(a, what) { ok ->
            if (!ok) { onNo(); return@allow }
            val id = try { DeleteGuard.keep(a, kind, label, json) } catch (e: IOException) {
                Toast.makeText(a, e.message, Toast.LENGTH_LONG).show(); onNo(); return@allow
            }
            try { delete() } catch (e: Exception) {
                DeleteGuard.remove(a, id) // the delete didn't happen, so there's nothing to bring back
                Toast.makeText(a, "Couldn't delete that. Nothing was changed.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---- Photos ----

    /** Moves a photo out of the way instead of deleting it. */
    fun binPhoto(ctx: Context, name: String) {
        val f = Photos.file(ctx, name) ?: return
        if (!f.exists()) return
        val to = File(bin(ctx), f.name)
        if (!f.renameTo(to)) { f.copyTo(to, overwrite = true); f.delete() }
    }

    /** Puts a binned photo back. False if it isn't there any more. */
    private fun unbinPhoto(ctx: Context, name: String): Boolean {
        val f = Photos.file(ctx, name) ?: return false
        if (f.exists()) return true
        val from = File(bin(ctx), f.name)
        if (!from.exists()) return false
        return from.renameTo(f) || try { from.copyTo(f); from.delete(); true } catch (e: Exception) { false }
    }

    /** Removes binned photos that Recently deleted no longer holds (kept 30 days, or emptied). */
    fun sweep(ctx: Context) {
        val files = bin(ctx).listFiles() ?: return
        if (files.isEmpty()) return
        val held = DeleteGuard.list(ctx).joinToString("\n") { it.json }
        files.forEach { if (!held.contains(it.name)) it.delete() }
    }

    fun photoJson(plant: Plant, photo: String) = JSONObject().put("plant", plant.id).put("name", plant.name).put("photo", photo).toString()
    fun tripJson(from: Long?, to: Long?) = JSONObject().put("from", from ?: JSONObject.NULL).put("to", to ?: JSONObject.NULL).toString()

    // ---- Bringing back ----

    private fun restore(ctx: Context, item: DeleteGuard.Item): Boolean = try {
        when (item.kind) {
            "plant", "everything" -> {
                val now = Store.plants(ctx)
                val merged = mergeBack(now, Codec.decode(item.json), item.kind == "everything")
                // Only the photos that come back move back; one that's gone leaves the plant without a photo.
                val had = now.mapNotNull { it.photo }.toSet()
                Store.save(ctx, merged.map { p -> if (p.photo != null && p.photo !in had && !unbinPhoto(ctx, p.photo)) p.copy(photo = null) else p })
                Reminders.schedule(ctx)
                true
            }
            "photo" -> {
                val o = JSONObject(item.json)
                val p = Store.plant(ctx, o.getString("plant"))
                val photo = o.getString("photo")
                if (p == null || !unbinPhoto(ctx, photo)) false
                else {
                    // The newer photo isn't lost either: it takes the old one's place in Recently deleted.
                    val newer = p.photo
                    if (newer != null && newer != photo && Photos.file(ctx, newer)?.exists() == true) {
                        DeleteGuard.keep(ctx, "photo", "Photo: ${p.name}", photoJson(p, newer))
                        binPhoto(ctx, newer)
                    }
                    Store.update(ctx, p.id) { it.copy(photo = photo) }
                    true
                }
            }
            "trip" -> {
                val o = JSONObject(item.json)
                val s = Store.settings(ctx)
                if (s.tripFrom != null || s.tripTo != null) false // a newer trip is set: it isn't replaced
                else {
                    Store.saveSettings(ctx, s.copy(tripFrom = if (o.isNull("from")) null else o.getLong("from"), tripTo = if (o.isNull("to")) null else o.getLong("to")))
                    Reminders.schedule(ctx)
                    true
                }
            }
            else -> false
        }
    } catch (e: Exception) { false }

    /**
     * Puts kept plants back by id. A plant already there (brought back before, or the same plant from a backup) is
     * left as it is, except that it gets its photo back if it has none now (a backup file carries no photos). All
     * the plants a restore replaced come back whole when the phone has none now.
     */
    fun mergeBack(now: List<Plant>, kept: List<Plant>, whole: Boolean): List<Plant> {
        if (whole && now.isEmpty()) return kept
        val photos = kept.filter { it.photo != null }.associate { it.id to it.photo }
        return now.map { p -> if (p.photo == null && photos[p.id] != null) p.copy(photo = photos[p.id]) else p } +
            kept.filter { k -> now.none { it.id == k.id } }
    }
}
