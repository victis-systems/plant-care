package systems.victis.plantcare

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.format.DateFormat
import android.widget.Toast
import systems.victis.deleteguard.DeleteGuard
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Reminder time, seasons, backup and restore, and what the app does and doesn't do. */
class SettingsActivity : Activity() {
    private lateinit var ui: Ui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        Deletes.setUp(this)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun save(f: (Settings) -> Settings) {
        Store.saveSettings(this, f(Store.settings(this)))
        Reminders.schedule(this)
        build()
    }

    private fun build() {
        val s = Store.settings(this)
        val col = ui.screen("Settings")

        ui.heading(col, "Reminder")
        val time = LocalTime.of(s.remindHour, s.remindMinute).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        ui.muted(col, "One reminder a day, only on days a plant needs something.")
        ui.button(col, "Remind me at $time") {
            TimePickerDialog(this, { _, h, m -> save { it.copy(remindHour = h, remindMinute = m) } },
                s.remindHour, s.remindMinute, DateFormat.is24HourFormat(this)).show()
        }
        if (!Reminders.allowed(this)) {
            ui.label(col, "Notifications are off for this app, so reminders can't show.", 19f, ui.warn)
            ui.quiet(col, "Turn on notifications") {
                startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        ui.quiet(col, "Send a test reminder now") {
            val said = Reminders.notifyNow(this, test = true)
            Toast.makeText(this, if (said == null) "Notifications are off for this app." else "Sent: $said", Toast.LENGTH_SHORT).show()
        }

        ui.heading(col, "Seasons")
        ui.muted(col, "Plants drink less in winter, so watering stretches out from late autumn and feeding rests.")
        ui.quiet(col, if (s.hemisphere == Hemisphere.NORTH) "I live in the northern half of the world" else "I live in the southern half of the world") {
            save { it.copy(hemisphere = if (it.hemisphere == Hemisphere.NORTH) Hemisphere.SOUTH else Hemisphere.NORTH) }
        }.contentDescription = "Hemisphere: " + (if (s.hemisphere == Hemisphere.NORTH) "northern" else "southern") + ". Tap to change."
        ui.quiet(col, if (s.pauseFeedInWinter) "✓ Rest feeding in winter" else "Rest feeding in winter") {
            save { it.copy(pauseFeedInWinter = !it.pauseFeedInWinter) }
        }

        ui.heading(col, "Backup")
        ui.muted(col, "Save your plants to a file you keep, for a new phone or just in case. Photos stay on this phone.")
        ui.button(col, "Save a backup file") {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "plant-care-life-backup-${LocalDate.now()}.json")
            launch(i, SAVE)
        }
        ui.quiet(col, "Restore from a backup file") {
            launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN)
        }

        ui.heading(col, "About")
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        ui.muted(col, "Plant Care Life $version. Free and open source (Apache-2.0).")
        ui.muted(col, "No accounts, no ads, no tracking. Your plants stay on this phone.")
        ui.muted(col, "The internet permission is optional and is only ever used to send a bug report you write. Nothing else in the app goes online, and your data stays on your phone. Questions about privacy: victis.systems@gmail.com")
        ui.muted(col, "Report a bug sends your words, the app version and the Android version to the Victis bug intake (bugs.victis.systems), only when you tap Send.")
        ui.quiet(col, "Report a bug") { systems.victis.reportbug.BugReport.open(this) }
        ui.muted(col, "Delete protection: an optional PIN before anything is deleted, and Recently deleted keeps what you delete for 30 days, on this phone only.")
        val kept = DeleteGuard.list(this).size
        ui.muted(col, (if (DeleteGuard.hasPin(this)) "Delete PIN is on." else "Delete PIN is off.") + " " +
            (if (kept > 0) "$kept ${if (kept == 1) "thing" else "things"} in Recently deleted." else "Nothing in Recently deleted."), 15f)
        ui.quiet(col, "Delete protection") { DeleteGuard.openSettings(this) }
        ui.quiet(col, "Recently deleted") { DeleteGuard.openTrash(this) { build() } }
        ui.muted(col, "The plant guide gives general starting points, not expert advice. Check the soil before you water, and check with a vet if a pet chews a plant.")
    }

    private fun launch(i: Intent, code: Int) {
        try { startActivityForResult(i, code) } catch (e: Exception) {
            Toast.makeText(this, "This phone has no file picker.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            SAVE -> try {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Codec.encode(Store.plants(this), withPhotos = false).toByteArray()) }
                Toast.makeText(this, "Backup saved.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't save the backup there.", Toast.LENGTH_LONG).show()
            }
            OPEN -> {
                val incoming = try {
                    val bytes = contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(MAX_BACKUP + 1) }
                    if (bytes.size > MAX_BACKUP) throw Codec.BadFile("That file is too big to be a plant backup.")
                    Codec.decode(String(bytes, Charsets.UTF_8))
                } catch (e: Codec.BadFile) {
                    Toast.makeText(this, e.message, Toast.LENGTH_LONG).show(); return
                } catch (e: Exception) {
                    Toast.makeText(this, "Couldn't read that file.", Toast.LENGTH_LONG).show(); return
                }
                val now = Store.plants(this).size
                AlertDialog.Builder(this)
                    .setTitle("Restore ${incoming.size} plants?")
                    .setMessage(if (now == 0) "They'll be added to this phone." else "This replaces the $now plants on this phone. Their photos will be removed.")
                    .setPositiveButton("Restore") { _, _ ->
                        val put = {
                            // The photos of the plants replaced are kept for Recently deleted, not deleted.
                            Store.plants(this).forEach { p -> p.photo?.let { Deletes.binPhoto(this, it) } }
                            Store.save(this, incoming.map { it.copy(photo = null) })
                            Reminders.schedule(this)
                            Toast.makeText(this, "Restored ${incoming.size} plants.", Toast.LENGTH_SHORT).show()
                        }
                        val before = Store.plants(this)
                        if (before.isEmpty()) put() // an empty phone has nothing to lose
                        else Deletes.guard(this, "the ${before.size} plants on this phone and restore the backup", "everything",
                            "Everything before a restore (${before.size} ${if (before.size == 1) "plant" else "plants"})", Codec.encode(before)) { put() }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val SAVE = 1
        private const val OPEN = 2
        private const val MAX_BACKUP = 5 * 1024 * 1024
    }
}
