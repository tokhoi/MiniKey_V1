package com.minikey.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.*

/** Shared settings controls; focus stays in the embedded trial editor. */
class AppearanceControls(context: Context, changed: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("offline_keyboard", 0)
    private val dark = prefs.getBoolean("dark", true)
    private val ink = if (dark) Color.WHITE else Color.BLACK
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun title(value: String) = TextView(context).apply {
        text = value; textSize = 15f; setTextColor(ink); setPadding(dp(8), dp(10), dp(8), dp(4))
    }.also { addView(it) }
    private fun heading(value: String) { title(value).apply { textSize = 18f; setTypeface(null, Typeface.BOLD); setPadding(dp(8), dp(22), dp(8), dp(8)) } }
    private fun rebuild(changed: () -> Unit) {
        val host = parent as? android.view.ViewGroup ?: return
        val index = host.indexOfChild(this)
        host.removeView(this); host.addView(AppearanceControls(context, changed), index)
        changed()
    }
    init {
        orientation = VERTICAL; setPadding(dp(12), 0, dp(12), dp(16))
        heading("Kiểu phím")
        addView(RadioGroup(context).apply {
            listOf("glass" to "Liquid Glass trong suốt", "raised" to "3D nhẹ", "flat" to "Phẳng").forEachIndexed { index, (value, label) ->
                addView(RadioButton(context).apply {
                    id = 6100 + index; text = label; setTextColor(ink); isFocusable = false; minHeight = dp(48)
                    isChecked = prefs.getString("key_style", "glass") == value
                })
            }
            setOnCheckedChangeListener { _, id ->
                val style = listOf("glass", "raised", "flat").getOrNull(id - 6100) ?: return@setOnCheckedChangeListener
                prefs.edit().putString("key_style", style).apply(); changed()
            }
        })
        heading("Kính trong suốt • nền ứng dụng thật")
        title("Không vẽ nền màu hoặc ảnh bên dưới. Mặt phím nhận màu bằng hòa trong suốt với ứng dụng. Độ mờ 0 cho nhìn rõ; tăng để làm mờ nền thật nếu thiết bị hỗ trợ.")
        title("Kiểu viền kính")
        addView(RadioGroup(context).apply {
            orientation = HORIZONTAL
            listOf("liquid" to "Liquid", "magic" to "Magic Glow", "material" to "Material").forEachIndexed { index, (value, label) ->
                addView(RadioButton(context).apply {
                    id = 6300 + index; text = label; textSize = 12f; setTextColor(ink); isFocusable = false; minHeight = dp(48)
                    isChecked = prefs.getString("glass_edge", "liquid") == value
                }, RadioGroup.LayoutParams(0, -2, 1f))
            }
            setOnCheckedChangeListener { _, id ->
                val edge = listOf("liquid", "magic", "material").getOrNull(id - 6300) ?: return@setOnCheckedChangeListener
                prefs.edit().putString("glass_edge", edge).apply(); changed()
            }
        })
        heading("Bố cục & Kích thước")
        addView(Switch(context).apply {
            text = "Hiển thị hàng phím số (1–0)"
            textSize = 15f
            setTextColor(ink)
            isFocusable = false
            minHeight = dp(48)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            isChecked = prefs.getBoolean("number_row", false)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean("number_row", on).apply()
                changed()
            }
        }, LayoutParams(-1, -2))
        fun slider(label: String, key: String, min: Int, max: Int, default: Int, suffix: String = "dp") {
            val value = title("$label: ${prefs.getInt(key, default)} $suffix")
            addView(SeekBar(context).apply {
                contentDescription = label; isFocusable = false; this.max = max - min
                progress = prefs.getInt(key, default).coerceIn(min, max) - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar?, progress: Int, user: Boolean) {
                        value.text = "$label: ${progress + min} $suffix"
                        if (user) { prefs.edit().putInt(key, progress + min).apply(); changed() }
                    }
                    override fun onStartTrackingTouch(bar: SeekBar?) {}
                    override fun onStopTrackingTouch(bar: SeekBar?) {}
                })
            }, LayoutParams(-1, dp(44)))
        }
        slider("Chiều cao phím chữ", "height", 42, 70, 54)
        slider("Chiều cao phím số", "number_height", 48, 80, 62)
        slider("Nâng bàn phím", "keyboard_lift", 0, 80, 0)
        heading("Màu và độ trong suốt")
        slider("Độ hiện phím kính", "glass_opacity", 8, 70, 24, "%")
        slider("Blur nền ứng dụng", "glass_blur", 0, 24, 9, "dp")
        val appearance = KeyboardAppearance.from(prefs)
        listOf(Triple("Nền", "background_color", appearance.background), Triple("Phím", "key_color", appearance.key),
            Triple("Ánh kính", "accent_color", appearance.accent)).forEach { (name, key, initial) ->
            val row = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)); isClickable = true; isFocusable = false
                background = GradientDrawable().apply { setColor(if (dark) 0xff252831.toInt() else 0xffe8ecf5.toInt()); cornerRadius = dp(14).toFloat() }
            }
            val swatch = TextView(context).apply { text = "●"; textSize = 32f; gravity = Gravity.CENTER; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = TextView(context).apply { textSize = 15f; setTextColor(ink) }
            fun update() {
                val current = prefs.getInt(key, initial)
                swatch.setTextColor(current)
                label.text = "Màu $name\n" + String.format("#%08X", current) + "  •  RGB / Opacity"
            }
            update()
            row.contentDescription = "Chọn màu $name theo RGB và opacity"
            row.addView(swatch, LayoutParams(dp(44), dp(48)))
            row.addView(label, LayoutParams(0, -2, 1f))
            row.addView(MaterialIconView(context, "palette").apply { setTextColor(ink) }, LayoutParams(dp(40), dp(44)))
            row.setOnClickListener {
                RgbColorPicker.show(context, "Màu $name", prefs.getInt(key, initial)) { color ->
                    prefs.edit().putInt(key, color).apply(); update(); changed()
                }
            }
            addView(row, LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) })
        }
        title("Glass giữ nền trong suốt. Màu Nền/Phím chỉ dùng ở 3D hoặc Phẳng; Ánh kính dùng khi chạm. Độ hiện phím chỉ tăng/giảm lớp phản sáng, không thêm ảnh nền.")
        addView(Button(context).apply {
            text = "Khôi phục giao diện mặc định"; isAllCaps = false; isFocusable = false
            setOnClickListener {
                val hadPhoto = prefs.getString("glass_scene", "aurora") == "photo"
                prefs.edit().remove("background_color").remove("key_color").remove("accent_color").remove("key_style")
                    .remove("glass_opacity").remove("glass_scene").remove("glass_edge").remove("glass_blur").remove("height").remove("number_height").remove("keyboard_lift").apply()
                if (hadPhoto) GlassWallpaper.remove(context) {}
                val parent = parent as? android.view.ViewGroup
                if (parent != null) { val index = parent.indexOfChild(this@AppearanceControls); parent.removeView(this@AppearanceControls); parent.addView(AppearanceControls(context, changed), index) }
                changed()
            }
        }, LayoutParams(-1, dp(52)))
    }
}
