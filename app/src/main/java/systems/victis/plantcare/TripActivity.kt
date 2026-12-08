package systems.victis.plantcare

import android.app.Activity
import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import java.time.LocalDate

/** Going away: what to water before leaving, and a list for whoever looks after the plants. */
class TripActivity : Activity() {
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        build()
    }

    private fun pickDate(start: Long, onPick: (Long) -> Unit) {
        val d = LocalDate.ofEpochDay(start)
        DatePickerDialog(this, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth)
            .apply { datePicker.minDate = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
            .show()
    }

    private fun build() {
        val s = Store.settings(this)
        val today = Store.today()
        val col = ui.screen("Going away")
        val from = s.tripFrom
        val to = s.tripTo
        ui.muted(col, "Tell the app when you'll be away. It works out what to water before you go and what a plant sitter needs to do.")
        ui.rowButtons(col,
            (if (from == null) "First day away" else "From ${Trip.day(from)}") to {
                pickDate(from ?: today + 1) { d ->
                    val newTo = if (to == null || to < d) d + 6 else to
                    Store.saveSettings(this, Store.settings(this).copy(tripFrom = d, tripTo = newTo)); build()
                }
            },
            (if (to == null) "Last day away" else "To ${Trip.day(to)}") to {
                pickDate(to ?: from?.plus(6) ?: today + 7) { d ->
                    val newFrom = if (from == null || from > d) maxOf(today, d - 6) else from
                    Store.saveSettings(this, Store.settings(this).copy(tripFrom = newFrom, tripTo = d)); build()
                }
            },
            primaryFirst = false,
        )
        if (from == null || to == null) return

        val plants = Store.plants(this)
        val plan = Trip.plan(plants, from, to, today, s)
        val leaveDay = maxOf(today, from - 1)
        ui.heading(col, "Before you go")
        if (plan.waterBefore.isEmpty()) ui.muted(col, "Nothing needs water before you leave.")
        else {
            ui.label(col, "Water these on ${Trip.day(leaveDay)}:", 19f)
            plan.waterBefore.forEach { ui.muted(col, "• ${it.name}" + if (it.room.isNotBlank()) " (${it.room})" else "", 19f, 2) }
        }
        ui.heading(col, "While you're away")
        if (plan.sitter.isEmpty()) ui.label(col, "No plant needs water while you're away.", 19f)
        else plan.sitter.forEach { j ->
            ui.label(col, "${j.plant.name}: ${j.days.joinToString(", ") { Trip.day(it) }}", 19f)
        }
        if (plan.fine.isNotEmpty()) ui.muted(col, "Fine on their own: " + plan.fine.joinToString(", ") { it.name })

        ui.gap(col)
        if (plan.sitter.isNotEmpty()) {
            ui.button(col, "Send the list to a plant sitter") {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Plant care while I'm away")
                    .putExtra(Intent.EXTRA_TEXT, Trip.sitterText(plan, s))
                startActivity(Intent.createChooser(send, "Send the plant list"))
            }
        }
        ui.quiet(col, if (s.quietOnTrip) "✓ Pause reminders while I'm away" else "Pause reminders while I'm away") {
            Store.saveSettings(this, Store.settings(this).copy(quietOnTrip = !s.quietOnTrip)); build()
        }
        ui.quiet(col, "Clear the trip") {
            val t = Store.settings(this)
            val days = listOfNotNull(t.tripFrom, t.tripTo).joinToString(" to ") { Trip.day(it) }
            Deletes.guard(this, "the trip", "trip", "Trip" + (if (days.isNotEmpty()) ": $days" else ""), Deletes.tripJson(t.tripFrom, t.tripTo)) {
                Store.saveSettings(this, Store.settings(this).copy(tripFrom = null, tripTo = null)); build()
            }
        }
    }
}
