package systems.victis.plantcare

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import systems.victis.credit.VictisCredit

/** Today: what needs care now, grouped by room, with one-tap answers. Then what's coming and every plant. */
class MainActivity : Activity() {
    private lateinit var ui: Ui
    /** The last answer given on this screen, so it can be undone. */
    private var undo: Pair<List<String>, String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        systems.victis.reportbug.BugReport.configure(this, "plant-care", "Plant Care Life")
        Deletes.setUp(this)
        Deletes.sweep(this)
        Reminders.channel(this)
        Reminders.schedule(this)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    /** True until the person has answered once: the card that explains reminders, shown before the phone's own question. */
    private fun shouldOfferReminders(): Boolean =
        Build.VERSION.SDK_INT >= 33 && !Store.flag(this, "askedNotify") &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    @Deprecated("Framework callback")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        build()
    }

    private fun open(cls: Class<*>, id: String? = null) {
        startActivity(Intent(this, cls).apply { if (id != null) putExtra("id", id) })
    }

    private fun answer(id: String, what: String, undoable: Boolean = true, f: (Plant) -> Plant) {
        Store.update(this, id, f)
        undo = if (undoable) listOf(id) to what else null
        if (Schedule.dueNow(Store.plants(this), Store.today(), Store.settings(this)).isEmpty()) Reminders.clear(this)
        val y = ui.scroll.scrollY
        build()
        ui.scroll.post { ui.scroll.scrollTo(0, y) }
    }

    private fun build() {
        val plants = Store.plants(this)
        val s = Store.settings(this)
        val today = Store.today()
        val col = ui.screen("Plants", back = false)

        if (plants.isEmpty()) {
            val c = ui.card(col, highlight = true)
            ui.label(c, "Add your first plant.", 22f)
            ui.muted(c, "Pick it from the built-in guide and its watering schedule fills itself in. Nothing leaves your phone.")
            ui.button(c, "Add a plant") { open(AddActivity::class.java) }
            ui.quiet(col, "Light meter") { open(LightActivity::class.java) }
            ui.quiet(col, "Settings and backup") { open(SettingsActivity::class.java) }
            credit(col)
            return
        }

        if (shouldOfferReminders()) {
            val c = ui.card(col, highlight = true)
            ui.label(c, "Get a reminder when plants need water?", 20f)
            ui.muted(c, "A notice shows on this phone on days when something is due. Next, your phone asks if that is allowed.")
            ui.rowButtons(c,
                "Allow notices" to { Store.setFlag(this, "askedNotify"); requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) },
                "Not now" to { Store.setFlag(this, "askedNotify"); build() },
            )
        }

        undo?.let { (ids, what) ->
            ui.quiet(col, "Undo: $what") {
                ids.forEach { id -> Store.update(this, id) { Schedule.undoLast(it) } }
                undo = null
                build()
            }
        }

        if (s.tripFrom != null && s.tripTo != null && today <= s.tripTo) {
            val c = ui.card(col)
            ui.label(c, "Away ${Trip.day(s.tripFrom)} to ${Trip.day(s.tripTo)}", 19f)
            if (s.quietOnTrip) ui.muted(c, "Reminders pause while you're away.")
            ui.quiet(c, "See the trip plan") { open(TripActivity::class.java) }
        }

        // Learning: the person keeps watering on a different rhythm.
        for (p in plants) {
            val sug = Schedule.suggestWater(p, today, s) ?: continue
            val c = ui.card(col, highlight = true)
            ui.label(c, "${p.name}: you've been watering about every ${days(sug.proposed)}, not ${sug.now}.", 19f)
            ui.muted(c, "Change its schedule to match?")
            ui.rowButtons(c,
                "Use ${days(sug.proposed)}" to { answer(p.id, "new schedule", undoable = false) { Schedule.applySuggestion(it, sug, today) } },
                "Keep ${sug.now}" to { answer(p.id, "kept schedule", undoable = false) { Schedule.dismissSuggestion(it, today) } },
            )
        }

        ui.heading(col, "Today")
        val due = Schedule.dueNow(plants, today, s)
        if (due.isEmpty()) ui.muted(col, "Nothing needs doing today.", 20f)
        for ((room, jobs) in due.groupBy { it.plant.room.ifBlank { "No room" } }) {
            ui.label(col, room, 21f, ui.accent, top = 14)
            val water = jobs.filter { it.care == Care.WATER }
            if (water.size >= 2) {
                ui.button(col, "Water all ${water.size} in $room") {
                    val ids = water.map { it.plant.id }.toSet()
                    Store.save(this, Store.plants(this).map { if (it.id in ids) Schedule.done(it, Care.WATER, today) else it })
                    undo = ids.toList() to "watered ${ids.size} in $room"
                    if (Schedule.dueNow(Store.plants(this), today, s).isEmpty()) Reminders.clear(this)
                    build()
                }
            }
            for (j in jobs) job(col, j, today, s)
        }

        val soon = Schedule.comingUp(plants, today, s)
        if (soon.isNotEmpty()) {
            ui.heading(col, "Coming up")
            for ((day, js) in soon.groupBy { it.due }) {
                ui.label(col, Trip.day(day) + ": " + js.joinToString(", ") { it.care.label.lowercase() + " " + it.plant.name }, 18f)
            }
        }

        ui.heading(col, "All plants (${plants.size})")
        for (p in plants.sortedWith(compareBy({ it.room.lowercase() }, { it.name.lowercase() }))) {
            val next = Schedule.due(p, Care.WATER, today, s)
            val when_ = when {
                next == null -> ""
                next <= today -> " · water today"
                next == today + 1 -> " · water tomorrow"
                else -> " · water ${Trip.day(next)}"
            }
            ui.quiet(col, p.name + (if (p.room.isNotBlank()) " · ${p.room}" else "") + when_) { open(PlantActivity::class.java, p.id) }
                .apply { gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL }
        }

        ui.gap(col, 8)
        ui.button(col, "Add a plant") { open(AddActivity::class.java) }
        ui.quiet(col, "Light meter") { open(LightActivity::class.java) }
        ui.quiet(col, "Going away") { open(TripActivity::class.java) }
        ui.quiet(col, "Settings and backup") { open(SettingsActivity::class.java) }
        credit(col)
    }

    /** "Created by Victis Systems", small and quiet at the very bottom of the screen; a tap opens victis.systems. */
    private fun credit(col: LinearLayout) {
        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        col.addView(VictisCredit.line(this, ui.muted), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ui.px(20) })
    }

    private fun job(col: LinearLayout, j: Job, today: Long, s: Settings) {
        val c = ui.card(col, 8)
        val p = j.plant
        val late = j.lateBy(today)
        ui.label(c, p.name, 21f).apply {
            minHeight = ui.px(48); gravity = android.view.Gravity.CENTER_VERTICAL
            contentDescription = "${p.name}. Tap to open."
            setOnClickListener { open(PlantActivity::class.java, p.id) }
        }
        ui.muted(c, j.care.label + when {
            late <= 0 -> " today"
            late == 1L -> " · 1 day late"
            else -> " · $late days late"
        })
        if (j.care == Care.WATER) {
            ui.rowButtons(c,
                "Watered" to { answer(p.id, "watered ${p.name}") { Schedule.done(it, Care.WATER, today) } },
                "Still wet" to { answer(p.id, "still wet, ${p.name}") { Schedule.stillWet(it, today, s) } },
            ).last().contentDescription = "Soil still wet, remind me in a couple of days"
        } else {
            ui.rowButtons(c,
                "Done" to { answer(p.id, "${j.care.done.lowercase()} ${p.name}") { Schedule.done(it, j.care, today) } },
                "Skip" to { answer(p.id, "skipped ${p.name}") { Schedule.skip(it, j.care, today) } },
            )
        }
    }
}
