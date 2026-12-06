package systems.victis.plantcare

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout

/** Step 1 of adding a plant: find it in the built-in guide, or start from a blank schedule. */
class AddActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var results: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        val col = ui.screen("Add a plant")
        ui.muted(col, "Type its name, or pick from the list.")
        val search = ui.field(col, "Search, for example pothos")
        search.contentDescription = "Search the plant guide"
        ui.quiet(col, "My plant isn't in the list") { pick(null) }
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(results)
        show("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { show(e?.toString() ?: "") }
        })
    }

    private fun show(q: String) {
        results.removeAllViews()
        val hits = Guide.search(q)
        if (hits.isEmpty()) ui.muted(results, "Not in the guide. Use \"My plant isn't in the list\" and set its schedule yourself.")
        for (sp in hits) {
            ui.quiet(results, "${sp.name}\n${sp.also}") { pick(sp.id) }.apply {
                gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                contentDescription = "${sp.name}, also called ${sp.also}"
            }
        }
    }

    private fun pick(speciesId: String?) {
        startActivity(Intent(this, EditActivity::class.java).apply { if (speciesId != null) putExtra("species", speciesId) })
        finish()
    }
}
