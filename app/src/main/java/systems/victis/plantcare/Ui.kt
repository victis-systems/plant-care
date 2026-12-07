package systems.victis.plantcare

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Builds screens in code: big buttons, big text, plain words. Colours come from res/values(-night),
 * so the app follows the phone's light or dark mode. Text is in Inter, shipped in the app and set in the theme.
 */
class Ui(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density
    fun px(v: Int): Int = (v * dp).toInt()
    private fun c(id: Int) = a.getColor(id)

    val ink get() = c(R.color.text)
    val muted get() = c(R.color.muted)
    val accent get() = c(R.color.accent)
    val onAccent get() = c(R.color.on_accent)
    val card get() = c(R.color.card)
    val warn get() = c(R.color.warn)

    lateinit var scroll: ScrollView
        private set

    /** A scrolling screen with a title and, when [back], a Back button above it. Returns the column to fill. */
    fun screen(title: String, back: Boolean = true): LinearLayout {
        scroll = ScrollView(a).apply { isFillViewport = true }
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(12), px(18), px(32))
        }
        scroll.addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Android 15 draws apps under the status and navigation bars: pad the content clear of them (and the keyboard).
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        if (back) quiet(col, "‹ Back") { a.finish() }.apply {
            contentDescription = "Back"
            (layoutParams as LinearLayout.LayoutParams).apply { width = ViewGroup.LayoutParams.WRAP_CONTENT; topMargin = 0 }
        }
        heading(col, title, 30f).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = px(8) }
        a.setContentView(scroll)
        return col
    }

    private fun lp(top: Int = 10): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(top) }

    fun heading(parent: ViewGroup, t: String, size: Float = 24f): TextView = TextView(a).apply {
        text = t; textSize = size; setTypeface(typeface, Typeface.BOLD); setTextColor(this@Ui.ink)
        isFocusable = false
        accessibilityHeading()
        parent.addView(this, lp(22))
    }

    private fun TextView.accessibilityHeading() { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }

    fun label(parent: ViewGroup, t: String, size: Float = 20f, color: Int = ink, top: Int = 8): TextView = TextView(a).apply {
        text = t; textSize = size; setTextColor(color); setLineSpacing(0f, 1.1f)
        parent.addView(this, lp(top))
    }

    fun muted(parent: ViewGroup, t: String, size: Float = 18f, top: Int = 6): TextView = label(parent, t, size, muted, top)

    private fun shape(fill: Int, radius: Int = 16, stroke: Int? = null) = GradientDrawable().apply {
        cornerRadius = px(radius).toFloat(); setColor(fill); if (stroke != null) setStroke(px(2), stroke)
    }

    private fun Button.style(fill: Int, fg: Int, stroke: Int? = null) {
        isAllCaps = false; textSize = 20f; setTextColor(fg); minHeight = px(56); minimumHeight = px(56)
        setPadding(px(16), px(10), px(16), px(10)); stateListAnimator = null
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape(fill, stroke = stroke), shape(0xFF000000.toInt()))
    }

    /** The main action on a screen or card. */
    fun button(parent: ViewGroup, t: String, onClick: () -> Unit): Button = Button(a).apply {
        text = t; style(accent, onAccent); setOnClickListener { onClick() }
        parent.addView(this, lp(12))
    }

    /** A second action: outlined, quieter. */
    fun quiet(parent: ViewGroup, t: String, onClick: () -> Unit): Button = Button(a).apply {
        text = t; style(card, ink, stroke = muted); setOnClickListener { onClick() }
        parent.addView(this, lp(12))
    }

    /** Buttons side by side, sharing the width. */
    fun row(parent: ViewGroup, top: Int = 10): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL
        parent.addView(this, lp(top))
    }

    fun inRow(row: LinearLayout, b: Button, gap: Boolean = true) {
        row.removeView(b)
        row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (gap && row.childCount > 0) marginStart = px(10) })
    }

    fun rowButtons(parent: ViewGroup, vararg items: Pair<String, () -> Unit>, primaryFirst: Boolean = true): List<Button> {
        val r = row(parent)
        return items.mapIndexed { i, (t, f) ->
            val b = if (i == 0 && primaryFirst) button(r, t, f) else quiet(r, t, f)
            inRow(r, b); b
        }
    }

    /** A rounded panel to group things. */
    fun card(parent: ViewGroup, top: Int = 12, highlight: Boolean = false): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(16), px(10), px(16), px(16))
        background = shape(card, 18, if (highlight) accent else null)
        parent.addView(this, lp(top))
    }

    fun field(parent: ViewGroup, hint: String, value: String = "", multi: Boolean = false): EditText = EditText(a).apply {
        setText(value); this.hint = hint; textSize = 20f; setTextColor(ink); setHintTextColor(muted)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or (if (multi) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
        if (!multi) isSingleLine = true
        minHeight = px(56)
        parent.addView(this, lp(6))
    }

    /** "Water every [ 7 ] days": minus and plus buttons. [zeroText] shows when 0 means "off". */
    fun stepper(parent: ViewGroup, title: String, start: Int, min: Int, max: Int, step: Int, unit: (Int) -> String, onChange: (Int) -> Unit): TextView {
        label(parent, title, 19f, top = 16)
        val r = row(parent, 6)
        var v = start
        val value = TextView(a).apply {
            textSize = 22f; setTypeface(typeface, Typeface.BOLD); setTextColor(ink); gravity = Gravity.CENTER
        }
        fun show() { value.text = unit(v); value.contentDescription = "$title: ${unit(v)}" }
        val minus = quiet(r, "−") { val nv = (v - step).coerceAtLeast(min); if (nv != v) { v = nv; show(); onChange(v) } }
        val plus = quiet(r, "+") { val nv = (v + step).coerceAtMost(max); if (nv != v) { v = nv; show(); onChange(v) } }
        minus.contentDescription = "Less"; plus.contentDescription = "More"
        r.removeAllViews()
        r.addView(minus, LinearLayout.LayoutParams(px(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        r.addView(value, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        r.addView(plus, LinearLayout.LayoutParams(px(72), ViewGroup.LayoutParams.WRAP_CONTENT))
        show()
        return value
    }

    fun gap(parent: ViewGroup, h: Int = 12) {
        parent.addView(View(a), LinearLayout.LayoutParams(1, px(h)))
    }
}

fun days(n: Int): String = if (n == 1) "1 day" else "$n days"
