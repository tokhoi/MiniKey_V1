package com.minikey.ime

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Compact cards inspired by familiar Vietnamese keyboard clipboard workflows. Original UI/assets. */
class ClipboardPanel(context: Context, entries: List<ClipboardEntry>, pinnedTab: Boolean,
    autoEnabled: Boolean, privateField: Boolean, busy: Boolean, action: (String) -> Unit) : LinearLayout(context) {
    private val appearance = KeyboardAppearance.from(context.getSharedPreferences("offline_keyboard", 0))
    private val ink = KeyboardAppearance.ink(appearance.background)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun icon(name: String, label: String, command: String, action: (String) -> Unit) =
        MaterialIconView(context, name, 22f).apply {
            text = label; contentDescription = label; setTextColor(ink); isClickable = true; isFocusable = true
            setOnClickListener { action(command) }
        }
    init {
        orientation = VERTICAL
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
        header.addView(icon("arrow_back", "ABC", "ABC", action), LayoutParams(dp(44), dp(44)))
        header.addView(MaterialIconView(context, "content_copy", 22f).apply { setTextColor(ink); contentDescription = "Clipboard" }, LayoutParams(dp(32), dp(44)))
        header.addView(TextView(context).apply { text = "Clipboard"; textSize = 18f; setTextColor(ink) }, LayoutParams(0, -2, 1f))
        if (!privateField) header.addView(icon("delete", if (pinnedTab) "Xóa mục đã ghim" else "Xóa lịch sử 2 giờ",
            if (pinnedTab) "CLIP_CLEAR_PINNED" else "CLIP_CLEAR_RECENT", action), LayoutParams(dp(48), dp(44)))
        addView(header)
        if (privateField) {
            addView(TextView(context).apply {
                text = "Ô nhạy cảm: lịch sử Clipboard được ẩn."; textSize = 16f; setTextColor(ink)
                gravity = Gravity.CENTER; setPadding(dp(12), dp(20), dp(12), dp(20))
            }, LayoutParams(-1, dp(100)))
            addView(icon("content_paste", "Dán clipboard", "PASTE", action), LayoutParams(-1, dp(48)))
        } else {
            val tabs = LinearLayout(context)
            listOf("2 giờ" to "CLIP_RECENT", "Đã ghim" to "CLIP_PINNED").forEachIndexed { index, (label, command) ->
                tabs.addView(TextView(context).apply {
                    text = label; textSize = 15f; gravity = Gravity.CENTER; setTextColor(ink)
                    isClickable = true; isFocusable = true; contentDescription = label
                    typeface = Typeface.create("sans-serif", if ((index == 1) == pinnedTab) Typeface.BOLD else Typeface.NORMAL)
                    alpha = if ((index == 1) == pinnedTab) 1f else .6f
                    setOnClickListener { action(command) }
                }, LayoutParams(0, dp(40), 1f))
            }
            addView(tabs)
            addView(Switch(context).apply {
                text = "Tự nhớ Copy • 2 giờ"; textSize = 13f; setTextColor(ink); minHeight = dp(44)
                isChecked = autoEnabled
                setOnCheckedChangeListener { _, _ -> action("CLIP_TOGGLE_AUTO") }
            })
            val items = entries.filter { it.pinned == pinnedTab }
            if (items.isEmpty()) addView(TextView(context).apply {
                text = if (busy) "Đang mở Clipboard…" else if (pinnedTab) "Ghim một đoạn để giữ lại lâu hơn."
                    else "Copy văn bản trong ứng dụng để hiện ở đây. Mục thường tự hết hạn sau 2 giờ."
                textSize = 15f; gravity = Gravity.CENTER; setTextColor(ink); setPadding(dp(16), dp(12), dp(16), dp(12))
            }, LayoutParams(-1, dp(184)))
            else addView(GridView(context).apply {
                numColumns = 2; horizontalSpacing = dp(6); verticalSpacing = dp(6)
                stretchMode = GridView.STRETCH_COLUMN_WIDTH
                adapter = object : BaseAdapter() {
                    override fun getCount() = items.size
                    override fun getItem(position: Int) = items[position]
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                        val item = items[position]
                        val card = LinearLayout(context).apply {
                            orientation = VERTICAL; setPadding(dp(8), dp(4), dp(4), 0)
                            background = GradientDrawable().apply {
                                setColor(KeyboardAppearance.mix(appearance.background, appearance.key, .25f))
                                cornerRadius = dp(10).toFloat()
                            }
                        }
                        val preview = TextView(context).apply {
                            text = item.text; textSize = 15f; setTextColor(ink); maxLines = 3
                            ellipsize = TextUtils.TruncateAt.END; contentDescription = item.text
                            isClickable = true; isFocusable = true; setOnClickListener { action("CLIP_ITEM:" + item.id) }
                        }
                        card.addView(preview, LayoutParams(-1, dp(64)))
                        val tools = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
                        tools.addView(TextView(context).apply {
                            text = if (item.pinned) "Đã ghim" else {
                                val minutes = ((ClipboardStore.RETENTION_MS - (System.currentTimeMillis() - item.copiedAt)) / 60_000).coerceIn(0, 120)
                                "Còn $minutes phút"
                            }
                            textSize = 10f; setTextColor(ink); alpha = .65f
                        }, LayoutParams(0, -2, 1f))
                        tools.addView(icon("push_pin", if (item.pinned) "Bỏ ghim" else "Ghim", "CLIP_PIN:" + item.id, action), LayoutParams(dp(44), dp(44)))
                        tools.addView(icon("delete", "Xóa đoạn", "CLIP_DELETE:" + item.id, action), LayoutParams(dp(44), dp(44)))
                        card.addView(tools)
                        card.layoutParams = AbsListView.LayoutParams(-1, dp(112))
                        return card
                    }
                }
            }, LayoutParams(-1, dp(218)))
        }
    }
}
