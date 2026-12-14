package systems.victis.plantcare

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.Toast

/** Step 2 of adding a plant, and "Change schedule" for an existing one. */
class EditActivity : Activity() {
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        val existing = Store.plant(this, intent.getStringExtra("id"))
        val sp = existing?.species ?: intent.getStringExtra("species")?.let { Guide.byId(it) }
        val today = Store.today()

        var summer = existing?.waterSummer ?: sp?.summer ?: 7
        var winter = existing?.waterWinter ?: sp?.winter ?: 10
        val every = (existing?.every ?: mapOf(Care.FEED to (sp?.feed ?: 30))).toMutableMap()
        var lastWatered: Long? = null

        val col = ui.screen(if (existing == null) "New plant" else "Change ${existing.name}")
        if (sp != null) {
            val c = ui.card(col)
            ui.label(c, sp.name, 20f)
            ui.muted(c, sp.light.label + ". " + Guide.petsLine(sp.pets) + ".")
            ui.muted(c, sp.tip)
        }

        ui.label(col, "Name", 19f, top = 16)
        val name = ui.field(col, "For example: Kitchen pothos", existing?.name ?: sp?.name ?: "")
        ui.label(col, "Room", 19f, top = 16)
        val room = ui.field(col, "For example: Living room", existing?.room ?: "")
        val rooms = (Store.rooms(this) + listOf("Living room", "Kitchen", "Bedroom", "Bathroom", "Office"))
            .distinctBy { it.lowercase() }.take(6)
        rooms.chunked(2).forEach { pair ->
            ui.rowButtons(col, *pair.map { r -> r to { room.setText(r); room.setSelection(r.length) } }.toTypedArray(), primaryFirst = false)
        }

        ui.stepper(col, "Water every (spring and summer)", summer, 1, Plant.MAX_DAYS, 1, ::days) { summer = it }
        ui.stepper(col, "Water every (autumn and winter)", winter, 1, Plant.MAX_DAYS, 1, ::days) { winter = it }
        if (sp == null && existing == null) ui.muted(col, "Not sure? Most leafy plants like water when the top inch of soil feels dry, about once a week.")

        fun careStepper(parent: android.view.ViewGroup, care: Care, title: String, step: Int, max: Int) {
            ui.stepper(parent, title, every[care] ?: 0, 0, max, step, { if (it == 0) "Off" else days(it) }) { every[care] = it }
        }
        careStepper(col, Care.FEED, "Feed every (rests in winter)", 7, 180)
        // The jobs most plants do without are folded away, so Save is not a long scroll down. They open by themselves when one is in use.
        val extras = listOf(Care.MIST, Care.ROTATE, Care.CLEAN, Care.PRUNE, Care.REPOT)
        val more = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        var open = sp?.humid == true || extras.any { (every[it] ?: 0) > 0 }
        lateinit var moreBtn: Button
        fun showMore() {
            more.visibility = if (open) android.view.View.VISIBLE else android.view.View.GONE
            moreBtn.text = if (open) "Hide the extra care jobs" else "More care jobs (misting, trimming and others)"
        }
        moreBtn = ui.quiet(col, "") { open = !open; showMore() }
        col.addView(more)
        careStepper(more, Care.MIST, "Mist every" + if (sp?.humid == true) " (it likes humid air)" else "", 1, 30)
        careStepper(more, Care.ROTATE, "Turn the pot every", 7, 90)
        careStepper(more, Care.CLEAN, "Wipe the leaves every", 7, 180)
        careStepper(more, Care.PRUNE, "Trim every", 30, 365)
        careStepper(more, Care.REPOT, "Check pot size every", 30, 730)
        showMore()

        if (existing == null) {
            ui.label(col, "When did you last water it?", 19f, top = 18)
            val choices = listOf("Today" to 0L, "A few days ago" to 3L, "About a week ago" to 7L, "Not sure" to -1L)
            val buttons = mutableListOf<Button>()
            fun mark(sel: Int) = buttons.forEachIndexed { i, b -> b.text = (if (i == sel) "✓ " else "") + choices[i].first; b.isSelected = i == sel }
            choices.chunked(2).forEachIndexed { row, pair ->
                buttons += ui.rowButtons(col, *pair.mapIndexed { k, (label, ago) ->
                    label to { lastWatered = if (ago < 0) null else today - ago; mark(row * 2 + k) }
                }.toTypedArray(), primaryFirst = false)
            }
            mark(3)
        }

        ui.label(col, "Notes", 19f, top = 16)
        val note = ui.field(col, "Anything a plant sitter should know", existing?.note ?: "", multi = true)

        ui.button(col, if (existing == null) "Save plant" else "Save changes") {
            val n = name.text.toString().trim().take(80)
            if (n.isEmpty()) { Toast.makeText(this, "Give the plant a name first.", Toast.LENGTH_SHORT).show(); return@button }
            val clean = every.filter { it.value > 0 && it.key != Care.WATER }
            val p = existing?.copy(
                name = n, room = room.text.toString().trim().take(40), waterSummer = summer, waterWinter = winter,
                every = clean, note = note.text.toString().trim().take(500),
            ) ?: Plant(
                id = Store.newId(), name = n, room = room.text.toString().trim().take(40), speciesId = sp?.id,
                waterSummer = summer, waterWinter = winter, every = clean, note = note.text.toString().trim().take(500),
                created = today,
                last = lastWatered?.let { mapOf(Care.WATER to it) } ?: emptyMap(),
            )
            Store.put(this, p)
            finish()
        }
        ui.quiet(col, "Cancel") { finish() }
    }
}
