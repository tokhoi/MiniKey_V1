package com.minikey.ime

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** Settings grouped by task. Trial text is never saved. */
class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("offline_keyboard", MODE_PRIVATE) }
    private lateinit var content: LinearLayout
    private lateinit var page: LinearLayout
    private var dark = true
    private val ink get() = if (dark) Color.rgb(242, 243, 248) else Color.rgb(25, 28, 35)
    private val muted get() = if (dark) 0xffa8abb8.toInt() else 0xff626979.toInt()
    private val accent get() = if (dark) 0xffb9c6ff.toInt() else 0xff4058a8.toInt()
    private fun dp(n: Int) = (resources.displayMetrics.density * n + .5f).toInt()
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); render() }
    override fun onResume() { super.onResume(); if (::page.isInitialized && dark != prefs.getBoolean("dark", true)) render() }
    private fun label(value: String, size: Float = 14f) = TextView(this).apply {
        text = value; textSize = size; setTextColor(muted); setLineSpacing(dp(3).toFloat(), 1f)
        setPadding(0, dp(6), 0, dp(10))
    }.also { content.addView(it) }
    private fun section(title: String, icon: String, description: String? = null) {
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(if (dark) 0xff202229.toInt() else Color.WHITE); cornerRadius = dp(20).toFloat()
                setStroke(dp(1), if (dark) 0xff2d303a.toInt() else 0xffe5e8f0.toInt())
            }
        }
        page.addView(content, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        val heading = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(MaterialIconView(this, icon).apply { setTextColor(accent); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(dp(28), dp(32)))
        heading.addView(TextView(this).apply { text = title; textSize = 19f; setTextColor(ink); setTypeface(null, Typeface.BOLD); setPadding(dp(8), 0, 0, 0) })
        content.addView(heading)
        if (description != null) label(description)
    }
    private fun button(value: String, action: () -> Unit) {
        content.addView(Button(this).apply {
            text = value; textSize = 15f; isAllCaps = false; setTextColor(accent)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START; setPadding(dp(14), 0, dp(14), 0)
            background = GradientDrawable().apply { setColor(if (dark) 0xff2c303d.toInt() else 0xffeef1fc.toInt()); cornerRadius = dp(12).toFloat() }
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(8); bottomMargin = dp(4) })
    }
    private fun toggle(title: String, key: String, default: Boolean, changed: (() -> Unit)? = null) {
        content.addView(Switch(this).apply {
            text = title; textSize = 15f; setTextColor(ink); minHeight = dp(56)
            setPadding(0, dp(6), 0, dp(6)); switchPadding = dp(12)
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply(); changed?.invoke() }
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun trial(hint: String, type: Int, action: Int, id: Int) {
        content.addView(EditText(this).apply {
            this.hint = hint; inputType = type; imeOptions = action; this.id = id
            setTextColor(ink); setHintTextColor(muted); textSize = 17f; minHeight = dp(58); isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }, LinearLayout.LayoutParams(-1, -2))
    }
    private fun render() {
        dark = prefs.getBoolean("dark", true)
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(32)) }
        content = page
        setContentView(ScrollView(this).apply { setBackgroundColor(if (dark) 0xff12141a.toInt() else 0xfff3f5fa.toInt()); isFillViewport = true; addView(page) })
        page.addView(TextView(this).apply { text = "MiniKey"; textSize = 34f; setTextColor(ink); setTypeface(null, Typeface.BOLD) })
        label("Gọn gàng. Riêng tư. Gõ theo cách của bạn.", 16f)
        section("Giao diện", "palette", "Chỉnh ngay trên bàn phím xem trước. Màu sắc, độ trong suốt và kích thước ở cùng một nơi.")
        button("Giao diện • mở bàn phím luôn hiển thị") { startActivity(Intent(this, AppearanceActivity::class.java)) }
        toggle("Giao diện tối", "dark", true) { render() }
        section("Cách gõ", "keyboard")
        toggle("Tiếng Việt Telex • tắt để dùng English", "telex", true)
        toggle("Hiển thị hàng phím số (1–0)", "number_row", false)
        toggle("Tự viết hoa đầu câu", "auto_capitalize", true)
        toggle("Backspace sau Space: nối lại từ trong 3 giây", "late_accents", true)
        label("Space luôn chốt từ. Muốn sửa, xóa Space bằng Backspace rồi gõ thêm phím dấu. Không bù dấu qua khoảng trắng.")
        toggle("Gợi ý và tự học từ trên thiết bị", "suggestions", true)
        label("Chỉ học từ riêng lẻ bạn gõ rồi chốt; không tự thay chữ, không học trong mật khẩu, email hoặc URL. Từ học được lưu mã hóa trên máy.")
        button("Xóa các từ đã học") {
            LearnedWords.get(this).clear { Toast.makeText(this, "Đã xóa từ đã học.", Toast.LENGTH_SHORT).show() }
        }
        toggle("Rung nhẹ khi chạm", "haptic", false)
        toggle("Space đôi chèn dấu chấm", "double_space", true)
        toggle("Zalo: Enter xuống dòng thay vì Gửi", "zalo_newline", true)
        label("Telex: w → ư, uow → ươ. Có thể thêm dấu mũ khi còn đang soạn từ, ví dụ chuyenje → chuyện. Gõ ww để lấy chữ w.")
        section("Clipboard", "content_copy", "Các đoạn Copy gần đây tự hết hạn sau 2 giờ. Ghim để giữ lâu hơn.")
        toggle("Tự nhớ Copy trong 2 giờ", "auto_clipboard", true)
        label("Mở rộng ⋯ → Clipboard để dán, ghim hoặc xóa. Tối đa 60 mục gần đây và 20 mục ghim, mã hóa trên thiết bị. Bỏ qua mục có cờ nhạy cảm; ẩn lịch sử ở ô mật khẩu.")
        button("Xóa toàn bộ bộ nhớ clipboard đã lưu") {
            android.app.AlertDialog.Builder(this).setTitle("Xóa lịch sử Clipboard?")
                .setMessage("Xóa cả mục gần đây và mục đã ghim trong MiniKey.")
                .setNegativeButton("Hủy", null).setPositiveButton("Xóa") { _, _ ->
                    kotlin.concurrent.thread(name = "MiniKey-clear", isDaemon = true) {
                        val message = try { ClipboardStore.production(this).clear(); "Đã xóa bộ nhớ Clipboard." } catch (_: Exception) { "Chưa xóa được bộ nhớ." }
                        runOnUiThread { if (!isFinishing && !isDestroyed) Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
                    }
                }.show()
        }
        section("Bật và chọn bàn phím", "language")
        button("1. Bật MiniKey trong cài đặt") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Chọn bàn phím") { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
        label("Để tắt: chọn bàn phím khác, rồi tắt MiniKey trong danh sách bàn phím Android. MiniKey không tự thay bàn phím mặc định.")
        section("Gõ thử", "keyboard", "Giữ chữ để chọn biến thể. Nhấn đôi Shift bật Caps Lock. Giữ Space rồi rê để di chuyển con trỏ.")
        trial("Thử Telex / English và xuống dòng", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_NONE, 1001)
        button("Mở trang thử native / WebView") { startActivity(Intent(this, ImeTestActivity::class.java)) }
        val extra = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        button("Thử thêm email, số và mật khẩu") { extra.visibility = if (extra.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        content.addView(extra)
        val card = content; content = extra
        trial("Tìm kiếm", InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH, 1002)
        trial("Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, EditorInfo.IME_ACTION_NEXT, 1003)
        trial("https://", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, EditorInfo.IME_ACTION_GO, 1004)
        trial("Số thập phân", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED, EditorInfo.IME_ACTION_DONE, 1005)
        trial("Passcode (không nhập mã thật)", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE, 1008)
        trial("Điện thoại", InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_NEXT, 1006)
        trial("Mật khẩu thử (không nhập mật khẩu thật)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE, 1007)
        content = card
        section("Riêng tư", "check")
        label("Không kết nối mạng, không lưu phím gõ, không tự đọc email/SMS. Clipboard chỉ ghi nhận khi Android cho phép MiniKey truy cập; có thể bỏ lỡ Copy khi đổi IME hoặc service bị dừng.")
        label("MiniKey 0.2.8 • Live Glass • Offline", 13f)
    }
}
