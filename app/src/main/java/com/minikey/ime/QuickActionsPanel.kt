package com.minikey.ime

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class QuickActionsPanel(context: Context, privateField: Boolean, private val action: (String) -> Unit) : LinearLayout(context) {
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    init {
        orientation = VERTICAL
        val appearance = KeyboardAppearance.from(context.getSharedPreferences("offline_keyboard", 0))
        val ink = KeyboardAppearance.ink(appearance.background)
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
        header.addView(MaterialIconView(context, "arrow_back").apply {
            text = "ABC"; contentDescription = "Về bàn phím"; setTextColor(ink); isClickable = true; isFocusable = true
            setOnClickListener { action("ABC") }
        }, LayoutParams(dp(48), dp(44)))
        header.addView(TextView(context).apply { text = "Thao tác nhanh"; textSize = 18f; setTextColor(ink) }, LayoutParams(0, -2, 1f))
        header.addView(MaterialIconView(context, "keyboard_hide").apply {
            text = "Ẩn"; contentDescription = "Ẩn bàn phím"; setTextColor(ink); isClickable = true; isFocusable = true
            setOnClickListener { action("HIDE") }
        }, LayoutParams(dp(48), dp(44)))
        addView(header)
        val actions = listOf(
            Triple("content_copy", "Clipboard", "CLIPBOARD"), Triple("content_paste", "Dán", "PASTE"),
            Triple("content_copy", "Sao chép", "COPY"), Triple("content_cut", "Cắt", "CUT"),
            Triple("select_all", "Chọn tất cả", "SELECT_ALL"), Triple("arrow_back", "Con trỏ trái", "MOVE_LEFT"),
            Triple("arrow_forward", "Con trỏ phải", "MOVE_RIGHT"), Triple("palette", "Giao diện", "CUSTOMIZE"),
            Triple("settings", "Cài đặt", "SETTINGS"))
        actions.chunked(3).forEach { items ->
            val row = LinearLayout(context)
            items.forEach { (icon, title, command) ->
                val enabled = !privateField || command !in listOf("COPY", "CUT", "SELECT_ALL")
                val tile = LinearLayout(context).apply {
                    orientation = VERTICAL; gravity = Gravity.CENTER; isClickable = true; isFocusable = true
                    contentDescription = title; isEnabled = enabled; alpha = if (enabled) 1f else .35f
                    background = KeySurfaceDrawable(appearance.control, appearance.accent, appearance.style,
                        resources.displayMetrics.density, appearance.glassOpacity)
                    setOnClickListener { action(command) }
                }
                tile.addView(MaterialIconView(context, icon, 25f).apply { setTextColor(ink); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO },
                    LayoutParams(dp(32), dp(32)))
                tile.addView(TextView(context).apply { text = title; textSize = 13f; setTextColor(ink); gravity = Gravity.CENTER },
                    LayoutParams(-1, dp(24)))
                row.addView(tile, LayoutParams(0, dp(76), 1f))
            }
            addView(row)
        }
    }
}
