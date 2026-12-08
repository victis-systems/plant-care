package systems.victis.plantcare

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One plant: its care, what the guide says about it, its photo and its history. */
class PlantActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var id: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        id = intent.getStringExtra("id") ?: run { finish(); return }
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        val p = Store.plant(this, id) ?: run { finish(); return }
        val s = Store.settings(this)
        val today = Store.today()
        val col = ui.screen(p.name)
        if (p.room.isNotBlank()) ui.muted(col, p.room, 20f)

        Photos.load(this, p.photo)?.let { bmp ->
            val iv = ImageView(this).apply {
                setImageBitmap(bmp); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Photo of ${p.name}"
                maxHeight = ui.px(360)
            }
            col.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(12) })
        }

        ui.heading(col, "Care")
        for (care in Care.values()) {
            val every = Schedule.every(p, care, today, s)
            if (every <= 0) continue
            val c = ui.card(col, 8)
            val text = when (care) {
                Care.WATER -> "Water every ${days(every)} now" + if (p.waterSummer != p.waterWinter) " (${p.waterSummer} in summer, ${p.waterWinter} in winter)" else ""
                else -> "${care.label} every ${days(every)}"
            }
            ui.label(c, text, 19f)
            val due = Schedule.due(p, care, today, s)
            ui.muted(c, when {
                due == null && care == Care.FEED -> "Resting for winter. Feeding starts again in spring."
                due == null -> ""
                due <= today -> "Due today"
                due == today + 1 -> "Next: tomorrow"
                else -> "Next: ${Trip.day(due)}"
            })
            ui.quiet(c, "${care.done} today") {
                Store.update(this, p.id) { Schedule.done(it, care, today) }
                build()
            }
        }

        p.species?.let { sp ->
            ui.heading(col, "About ${sp.name.lowercase(Locale.getDefault())}")
            val c = ui.card(col, 8)
            ui.label(c, sp.light.label, 19f)
            ui.label(c, Guide.petsLine(sp.pets), 19f, color = if (sp.pets == false) ui.warn else ui.ink)
            if (sp.humid) ui.label(c, "Likes humid air", 19f)
            ui.muted(c, sp.tip)
            ui.muted(c, "General guidance. Your home, pot and season matter more: check the soil before you water.", 16f)
        }
        if (p.note.isNotBlank()) {
            ui.heading(col, "Notes")
            ui.label(col, p.note)
        }

        ui.gap(col)
        ui.button(col, "Check the light here") {
            startActivity(Intent(this, LightActivity::class.java).putExtra("id", p.id))
        }
        ui.quiet(col, "Change schedule or name") {
            startActivity(Intent(this, EditActivity::class.java).putExtra("id", p.id))
        }
        ui.quiet(col, if (p.photo == null) "Add a photo" else "Change the photo") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            try { startActivityForResult(pick, PICK_PHOTO) } catch (e: Exception) {
                Toast.makeText(this, "This phone has no app for picking photos.", Toast.LENGTH_LONG).show()
            }
        }

        val events = p.log.takeLast(12).reversed()
        if (events.isNotEmpty()) {
            ui.heading(col, "History")
            val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
            for (e in events) {
                val what = when (e.kind) {
                    EventKind.DONE -> e.care.done
                    EventKind.SKIPPED -> "${e.care.label}: skipped"
                    EventKind.STILL_WET -> "Soil still wet"
                }
                ui.muted(col, LocalDate.ofEpochDay(e.day).format(fmt) + ": " + what, 18f, 4)
            }
        }

        ui.gap(col, 20)
        ui.quiet(col, "Delete this plant") {
            AlertDialog.Builder(this)
                .setTitle("Delete ${p.name}?")
                .setMessage("Its schedule, history and photo will be removed from this phone.")
                .setPositiveButton("Delete") { _, _ ->
                    Deletes.guard(this, p.name + ", its schedule, history and photo", "plant", "Plant: ${p.name}" + (if (p.room.isNotBlank()) " (${p.room})" else ""), Codec.encode(listOf(p))) {
                        p.photo?.let { Deletes.binPhoto(this, it) } // kept for Recently deleted, not deleted
                        Store.delete(this, p.id); finish()
                    }
                }
                .setNegativeButton("Keep it", null)
                .show()
        }.setTextColor(ui.warn)
    }

    @Deprecated("Framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val name = Photos.import(this, uri, id)
        if (name == null) { Toast.makeText(this, "Couldn't read that picture.", Toast.LENGTH_LONG).show(); return }
        val p = Store.plant(this, id) ?: return
        val old = p.photo
        if (old == null || Photos.file(this, old)?.exists() != true) { Store.update(this, id) { it.copy(photo = name) }; build(); return }
        // The old photo goes to Recently deleted; if the PIN isn't given, the picture just picked is dropped instead.
        Deletes.guard(this, "the old photo of ${p.name}", "photo", "Photo: ${p.name}", Deletes.photoJson(p, old), onNo = { Photos.delete(this, name) }) {
            Deletes.binPhoto(this, old)
            Store.update(this, id) { it.copy(photo = name) }
            build()
        }
    }

    companion object { private const val PICK_PHOTO = 7 }
}
