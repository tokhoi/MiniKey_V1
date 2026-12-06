package com.minikey.ime

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Preferences and explicitly saved clipboard snippets only. Trial text is never saved. */
class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("offline_keyboard", MODE_PRIVATE) }
    private lateinit var content: LinearLayout
    private var dark = true
    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()
    private val ink get() = if (dark) Color.WHITE else Color.rgb(25, 28, 35)
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text = value; textSize = size; setTextColor(ink); setPadding(0, dp(12), 0, dp(8))
    }.also { content.addView(it) }
    private fun button(value: String, action: () -> Unit) {
        content.addView(Button(this).apply {
            text = value; isAllCaps = false; setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, dp(52)))
    }
    private fun toggle(title: String, key: String, default: Boolean, changed: (() -> Unit)? = null) {
        content.addView(Switch(this).apply {
            text = title; setTextColor(ink); minHeight = dp(52)
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply(); changed?.invoke() }
        })
    }
    private fun trial(hint: String, type: Int, action: Int, id: Int) {
        content.addView(EditText(this).apply {
            this.hint = hint; inputType = type; imeOptions = action
            this.id = id; setTextColor(ink); setHintTextColor(if (dark) Color.LTGRAY else Color.DKGRAY)
            textSize = 18f; minHeight = dp(58); isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun heightSlider(title: String, key: String, minimum: Int, maximum: Int, default: Int) {
        val current = prefs.getInt(key, default).coerceIn(minimum, maximum)
        val value = label("$title: $current dp")
        content.addView(SeekBar(this).apply {
            contentDescription = title
            max = maximum - minimum; progress = current - minimum
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = "$title: ${minimum + progress} dp"
                    if (fromUser) prefs.edit().putInt(key, minimum + progress).apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
    }
    private fun render() {
        dark = prefs.getBoolean("dark", true)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(32))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(if (dark) Color.rgb(18, 19, 23) else Color.rgb(247, 248, 250))
            addView(content)
        })
        label("MiniKey", 28f)
        label("Bàn phím Việt–Anh offline. Không lưu nội dung gõ. Clipboard chỉ lưu khi bạn bấm Lưu, không truy cập mạng.")
        button("1. Bật MiniKey trong cài đặt") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Chọn bàn phím") { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
        label("Muốn tắt: chọn bàn phím khác, rồi tắt MiniKey trong danh sách bàn phím của Android.", 14f)
        toggle("Telex mặc định (tắt = English)", "telex", true)
        toggle("Giao diện tối", "dark", true) { render() }
        toggle("Rung nhẹ khi chạm", "haptic", false)
        toggle("Space đôi chèn dấu chấm", "double_space", true)
        toggle("Zalo: Enter xuống dòng thay vì Gửi", "zalo_newline", true)
        heightSlider("Chiều cao phím chữ", "height", 42, 64, 54)
        heightSlider("Chiều cao phím số / passcode", "number_height", 48, 76, 62)
        label("Clipboard và mã xác thực", 22f)
        label("Chạm emoji → Clipboard, hoặc giữ emoji. Chỉ đọc sau khi bấm Đọc clipboard. Copy mã từ mail/SMS, đọc lại rồi bấm Dán mã; không tự truy cập hộp thư/SMS. Nếu có nhiều nhóm số, hãy Copy riêng mã.", 14f)
        label("Bấm Lưu để nhớ đoạn vừa Copy (tối đa 20 mục, mã hóa trên thiết bị). Ô mật khẩu không mở lịch sử hoặc lưu mục mới. Nội dung được app nguồn đánh dấu nhạy cảm chỉ dán, không lưu. Bản xem clipboard tự hết hạn sau 2 phút.", 14f)
        button("Xóa toàn bộ bộ nhớ clipboard đã lưu") {
            ClipboardStore(this).clear()
            android.widget.Toast.makeText(this, "Đã xóa bộ nhớ clipboard của MiniKey.", android.widget.Toast.LENGTH_SHORT).show()
        }
        label("Gõ thử", 22f)
        label("Giữ chữ để chọn biến thể. Nhấn đôi Shift bật Caps Lock. Giữ Space rồi rê để di chuyển con trỏ. Giữ VI/EN để chọn IME khác.", 14f)
        trial("Thử Telex / English và xuống dòng", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_NONE, 1001)
        trial("Tìm kiếm", InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH, 1002)
        trial("Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, EditorInfo.IME_ACTION_NEXT, 1003)
        trial("https://", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, EditorInfo.IME_ACTION_GO, 1004)
        trial("Số thập phân", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED, EditorInfo.IME_ACTION_DONE, 1005)
        trial("Passcode (số, không nhập mã thật)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE, 1008)
        trial("Điện thoại", InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_NEXT, 1006)
        trial("Mật khẩu thử (không nhập mật khẩu thật)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE, 1007)
        button("Mở trang thử native / WebView") { startActivity(Intent(this, ImeTestActivity::class.java)) }
    }
}
