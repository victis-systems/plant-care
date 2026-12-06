package systems.victis.plantcare

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.widget.TextView
import java.text.NumberFormat

/**
 * Light meter: the phone's own light sensor, read on the phone, no permission needed.
 * With a plant chosen, it says whether the spot suits that plant.
 */
class LightActivity : Activity(), SensorEventListener {
    private lateinit var ui: Ui
    private var sensors: SensorManager? = null
    private var sensor: Sensor? = null
    private val smooth = LightCheck.Smoother()
    private lateinit var lux: TextView
    private lateinit var meaning: TextView
    private var verdict: TextView? = null
    private var need: Light? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        val plant = Store.plant(this, intent.getStringExtra("id"))
        need = plant?.species?.light
        val col = ui.screen(if (plant != null) "Light for ${plant.name}" else "Light meter")
        sensors = getSystemService(SensorManager::class.java)
        sensor = sensors?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (sensor == null) {
            ui.label(col, "This phone has no light sensor, so it can't measure light.")
            return
        }
        ui.muted(col, "Hold the phone where the leaves are, screen facing the window. Measure in daytime.")
        lux = ui.label(col, "…", 48f, top = 20).apply { contentDescription = "Light level" }
        meaning = ui.label(col, "Measuring…", 20f)
        val n = need
        if (plant != null && n != null) {
            val c = ui.card(col, 16, highlight = true)
            ui.label(c, "${plant.name} wants: ${n.label.lowercase()}", 19f)
            verdict = ui.label(c, "", 21f)
        } else if (plant != null) {
            ui.muted(col, "This plant isn't from the guide, so there's no light need to compare with.")
        }
        ui.heading(col, "What the numbers mean", 20f)
        ui.muted(col, "Under 250 lux: too dark for plants\n250 to 2,500: low light\n2,500 to 10,000: medium light\n10,000 to 20,000: bright, little direct sun\nOver 20,000: direct sun", 17f)
    }

    override fun onResume() {
        super.onResume()
        sensor?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensors?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = smooth.add(event.values.firstOrNull() ?: return, android.os.SystemClock.elapsedRealtime())
        // Only touch the screen when something shown changes: redrawing on every sensor event keeps
        // the screen busy, which wastes battery and stops screen readers from settling.
        set(lux, NumberFormat.getIntegerInstance().format(v.toLong()) + " lux")
        set(meaning, LightCheck.describe(v))
        val n = need ?: return
        val vt = verdict ?: return
        set(vt, LightCheck.advice(v, n))
        val colour = if (LightCheck.verdict(v, n) == LightCheck.Verdict.GOOD) ui.accent else ui.warn
        if (vt.currentTextColor != colour) vt.setTextColor(colour)
    }

    private fun set(t: TextView, s: String) { if (t.text.toString() != s) t.text = s }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
