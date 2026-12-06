# Changelog

## 0.2.1-offline — 2026-12-06

- Chỉnh tỷ lệ phím và màu sáng/tối, mặt phím cách 6 dp ngang / 10 dp dọc;
  chỉnh riêng chiều cao chữ 42–64 dp và numpad 48–76 dp.
- Shift tự vẽ bè/đậm/thấp; bật Shift/Caps sáng toàn nền phím, không dùng viền xanh.
- Numpad: 123 / 456 / 789 / * 0 # Xóa, thêm hàng tiện ích Dán mã/action;
  mật khẩu chữ có ABC và lối vào ký hiệu đầy đủ.
- Tùy chọn mặc định Zalo action Gửi thành xuống dòng; giữ Search và các loại ô khác.
- Clipboard chỉ đọc khi bấm, preview rồi Dán/Dán mã; mã là một nhóm 4–8 chữ số duy nhất.
  Không tự đọc mail/SMS, không triển khai SMS Retriever hoặc inline Autofill.
- Bộ nhớ clipboard lưu chủ động, AES-GCM + Android Keystore, tối đa 20 mục/2.000 ký tự;
  khử trùng lặp, xóa từng mục/xóa hết. Không lưu/hiện lịch sử trong ô nhạy cảm.
- Bản clipboard nhạy cảm không có Lưu; bản xem tự hết hạn 2 phút hoặc khi rời ô nhập.
- Giữ emoji mở bảng tiện ích, giữ VI/EN vẫn mở danh sách IME; không thêm toolbar chữ.
- Thêm kiểm thử mã clipboard, giới hạn/mã hóa/lưu lại, nền Shift và chính sách Enter Zalo.
- Workflow tag v* tạo GitHub Release và link APK debug cùng SHA-256.


## 0.2.0-offline — 2026-12-06

- Chuyển IME và app cài đặt sang Kotlin: AndroidImeService, KeyboardUi,
  KeyboardLayout, LanguageEngine, EditorAdapter, SettingsActivity.
- QWERTY ba hàng lệch, ABC/123/ký hiệu trang 2, emoji Unicode, numpad;
  không có toolbar hoặc hàng số mặc định.
- Vùng chạm phủ cả ô phím; mặt phím inset, ripple, preview và nhãn accessibility.
- Phím emoji dùng Google Material Symbols Outlined mood, font subset cục bộ 1.964 byte;
  kèm giấy phép Apache 2.0, không gọi Google Fonts lúc chạy.
- Nhấn giữ nguyên âm/d mở biến thể; giữ VI/EN hoặc emoji mở danh sách IME.
- Shift thường / hoa một chữ / Caps Lock; giữ Xóa lặp có hủy callback;
  Space đôi tùy chọn; giữ Space rê caret không chèn Space.
- Telex render tức thời, năm dấu thanh, đổi/bỏ dấu thanh, quy tắc thoát,
  hoàn tác theo phím gốc và NFC. English nhập nguyên văn.
- Mật khẩu, email, URL, số và cờ không cá nhân hóa nhập trực tiếp.
- EditorInfo chọn action Đi/Tìm/Gửi/Tiếp/Xong/Xuống dòng.
- Xóa cụm Unicode bằng ICU; đồng bộ selection và kết thúc composing an toàn.
- Sáng/tối, chiều cao, rung, Space đôi và ngôn ngữ lưu bằng SharedPreferences;
  ô gõ thử native/WebView offline, hướng dẫn bật/chọn/tắt IME.
- Bỏ INTERNET, các thành phần AI/sticker/API key khỏi APK mới. Prototype Java
  vẫn ở repo, bị loại khỏi compilation và manifest. Không tự xóa dữ liệu cũ.
- Thêm Gradle Wrapper 8.9, Kotlin 2.0.21, unit tests, instrumentation và
  UI Automator smoke tests. Sửa setup-android@v4 trong workflow.
- Xem TEST_REPORT.md để biết môi trường và ca thực sự đã chạy; chưa coi
  khả năng build local là bằng chứng CI. HONOR đã chạy 20/20 smoke tests.

## 0.1.0 — prototype

IME Java, Telex đơn giản, emoji, sticker PNG/WebP/ZIP và AI gọi API theo yêu cầu.
Phần này là lịch sử; không nằm trong phạm vi APK offline 0.2.
