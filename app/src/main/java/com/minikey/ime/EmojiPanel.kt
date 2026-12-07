package com.minikey.ime

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.util.concurrent.Executors

/** Recycled cells; catalog/font load off the main thread, and detach invalidates pending UI work. */
class EmojiPanel(context: Context, private val action: (String) -> Unit) : LinearLayout(context) {
    companion object {
        private val loader = Executors.newSingleThreadExecutor { task -> Thread(task, "MiniKey-emoji").apply { isDaemon = true } }
        private val groupLabels = mapOf("Smileys & Emotion" to "😀 Cảm xúc", "People & Body" to "👋 Người",
            "Animals & Nature" to "🐻 Thiên nhiên", "Food & Drink" to "🍎 Đồ ăn", "Travel & Places" to "🚗 Du lịch",
            "Activities" to "⚽ Hoạt động", "Objects" to "💡 Đồ vật", "Symbols" to "❤️ Ký hiệu", "Flags" to "🏁 Cờ")
    }
    private var generation = 0
    private val appearance = KeyboardAppearance.from(context.getSharedPreferences("offline_keyboard", 0))
    private val ink = KeyboardAppearance.ink(appearance.background)
    private fun dp(n: Float) = (n * resources.displayMetrics.density + .5f).toInt()
    private val status = TextView(context).apply { text = "Đang mở emoji Google…"; setTextColor(ink); textSize = 14f }
    private val groups = LinearLayout(context)
    private val grid = GridView(context).apply {
        numColumns = GridView.AUTO_FIT; columnWidth = dp(48f); stretchMode = GridView.STRETCH_COLUMN_WIDTH
        verticalSpacing = dp(2f); clipToPadding = false
    }
    private var entries = emptyList<EmojiEntry>()
    private var font: Typeface? = null
    init {
        orientation = VERTICAL
        val tools = LinearLayout(context)
        listOf("ABC" to "ABC", "Clipboard" to "CLIPBOARD", "Mở rộng" to "TOOLS", "⌫" to "DELETE").forEach { (label, value) ->
            val icon = when (value) { "ABC" -> "arrow_back"; "CLIPBOARD" -> "content_copy"; "TOOLS" -> "more_horiz"; else -> "backspace" }
            tools.addView(MaterialIconView(context, icon).apply {
                text = label; contentDescription = if (value == "DELETE") "Xóa" else label
                setTextColor(ink); textSize = 15f; gravity = Gravity.CENTER; isClickable = true; isFocusable = true
                setOnClickListener { action(value) }
            }, LayoutParams(0, dp(44f), 1f))
        }
        addView(tools)
        addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(groups) }, LayoutParams(-1, dp(44f)))
        addView(status, LayoutParams(-1, dp(26f)))
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val prefs = context.getSharedPreferences("offline_keyboard", 0)
        val panelHeight = if (landscape) 120 else (prefs.getInt("height", 54) * 3).coerceIn(144, 204)
        addView(grid, LayoutParams(-1, dp(panelHeight.toFloat())))
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val request = ++generation
        val app = context.applicationContext
        loader.execute {
            try {
                val data = EmojiCatalog.load(app)
                val loadedFont = EmojiCatalog.font(app)
                post {
                    if (request != generation || !isAttachedToWindow) return@post
                    font = loadedFont
                    groups.removeAllViews()
                    data.groupBy { it.group }.forEach { (group, values) ->
                        val tab = TextView(context).apply {
                            text = groupLabels[group]?.substringBefore(" ") ?: "☺"; contentDescription = groupLabels[group] ?: group
                            setTextColor(ink); textSize = 14f; gravity = Gravity.CENTER; isClickable = true; isFocusable = true
                            setPadding(dp(12f), 0, dp(12f), 0)
                            setOnClickListener { showGroup(group, values) }
                        }
                        groups.addView(tab, LayoutParams(dp(48f), -1))
                    }
                    val first = data.firstOrNull()?.group
                    if (first != null) showGroup(first, data.filter { it.group == first })
                }
            } catch (_: Exception) {
                post { if (request == generation && isAttachedToWindow) status.text = "Không mở được bộ emoji. Bấm ABC để tiếp tục gõ." }
            }
        }
    }
    private fun showGroup(group: String, values: List<EmojiEntry>) {
        entries = values
        status.visibility = GONE
        status.text = ""
        grid.adapter = object : BaseAdapter() {
            override fun getCount() = entries.size
            override fun getItem(position: Int) = entries[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View =
                ((convertView as? TextView) ?: TextView(context).apply {
                    gravity = Gravity.CENTER; textSize = 30f; includeFontPadding = false
                    layoutParams = AbsListView.LayoutParams(-1, dp(48f))
                }).apply {
                    val item = entries[position]
                    text = item.value; typeface = font; contentDescription = item.name
                    setTextColor(ink)
                }
        }
        grid.setOnItemClickListener { _, _, position, _ -> action(entries[position].value) }
        grid.setSelection(0)
    }
    override fun onDetachedFromWindow() { generation++; super.onDetachedFromWindow() }
}
