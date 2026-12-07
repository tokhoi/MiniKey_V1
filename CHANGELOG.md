# Changelog

## 0.2.8-live-glass — 2026-12-07
- Chuyển Glass sang trong suốt thật: bỏ preset/ảnh/nền màu phía sau; mặt phím
  trung tính hòa theo màu ứng dụng bằng compositing, không lấy mẫu pixel của app khác.
- Theme IME translucent, cửa sổ định dạng translucent, bỏ nền container và dim;
  window background blur theo khả năng thiết bị, cập nhật khi hệ thống bật/tắt blur.
- Giảm độ phủ mặt phím, giữ viền/bloom/nhún; thêm bảo vệ tương phản cho chữ/icon.
- Bỏ chọn ảnh/preset khỏi giao diện Glass; giữ RGB cho 3D/Phẳng và nhấn giữ/gõ không đổi.
- Thêm kiểm thử alpha và ứng dụng ngoài đổi nền dưới IME; xem TEST_REPORT về kết quả thực tế.

## 0.2.7-glass-v3 — 2026-12-07
- Glass V3 theo bản HTML: nền Cực quang/Hoàng hôn/Ngọc lam, viền Liquid/Magic Glow/Material,
  khung bo 22 dp, highlight hai góc và phím trong nhẹ hơn.
- Ảnh nền qua SAF, copy riêng + giới hạn đầu vào, tự phối màu; decode/blur/cache trên worker.
  Chỉnh độ mờ 0–24, preview dùng cùng renderer với IME.
- Giữ tốc độ nhấn 65 ms/nhả 91 ms, giảm độ co của phím; không đổi vùng chạm hoặc engine.
- CI main push tự cập nhật prerelease dev + APK/SHA-256/link Summary; tag v* có release riêng;
  pull request chỉ build/test. Có hỗ trợ secret debug signing tùy chọn.
- README có link tải cố định, badge và hướng dẫn push; không khẳng định CI đã chạy khi chỉ sửa local.



## 0.2.6-offline — 2026-12-07

- Đổi sửa dấu: Space chốt từ, phải Backspace xóa Space rồi mới sửa dấu;
  không còn bù dấu qua Space, giữ bộ nhớ 3 giây để nối lại raw keystroke.
- Cho phép Telex trong URL, tắt viết hoa/học từ ở URL; giữ nhập trực tiếp email/password.
- Giữ tổ hợp ddc/DDC nguyên dạng, thêm kiểm thử hồi quy.
- Nhãn ngôn ngữ VI · Telex / EN trên Space, giữ nhãn sau trackpad.
- Thêm dòng gợi ý tự học từ Việt/Anh trên máy, chỉ chèn khi chọn.
  Giới hạn 500 từ, không ghi câu hoặc lịch sử gõ, AES-GCM/Keystore ngoài UI thread,
  có tắt/xóa, không học dữ liệu clipboard hoặc trường nhạy cảm/email/URL/số.
- Tab emoji chỉ có icon và nhãn trợ năng; bỏ dòng tên nhóm/số lượng.
- ABC thường đổi chấm sang phẩy; Space ở trang số/ký hiệu trở về ABC.


## 0.2.5-offline — 2026-12-06

- Bộ nhớ tạm một từ trong RAM, hiệu lực 3 giây sau Space, không lưu nội dung gõ ra đĩa.
- Phím Telex sửa từ vừa chốt và giữ dấu cách: đưọc + Space + w → được + Space;
  hỗ trợ thêm/bỏ/đổi dấu và dấu mũ bằng cùng LanguageEngine.
- Chỉ nhận sửa nếu phím biến đổi chữ hiện có, đúng vị trí và đúng hậu tố.
  Hủy khi con trỏ/vùng chọn thay đổi, hết hạn, đổi ô/chế độ, xóa hoặc Enter.
- Công tắc Cách gõ → Sửa dấu sau Space trong 3 giây, mặc định bật.
  Nêu rõ phím dấu ưu tiên sửa từ trước trong cửa sổ này, có thể tắt để gõ từ mới.
- English và trường nhập trực tiếp/nhạy cảm không dùng bộ nhớ tạm.
- Thêm kiểm thử clock giả, vị trí/vùng chọn/nội dung thay đổi, lifecycle,
  hết hạn, công tắc và thao tác qua IME thực.


## 0.2.4-offline — 2026-12-06

- Telex gõ nhanh w → ư, uow → ươ; ww thoát lấy chữ w.
- Dấu mũ có thể nhập muộn trong từ đang composing (chuyenje → chuyện).
  Giới hạn đuôi âm tiết để giữ các trường hợp như banana.
- Kéo dài nguyên âm có dấu giữ dấu ở đầu chuỗi lặp: ddaxaaaa → đãaaaa.
- Tự viết hoa đầu câu, công tắc riêng; tôn trọng Shift/Caps và ô nhập trực tiếp.
- Cài đặt chia nhóm bằng thẻ, gộp tùy chỉnh giao diện vào màn hình preview,
  các ô thử nâng cao thu gọn; xác nhận trước khi xóa toàn bộ clipboard.
- Bảng chọn màu offline có mặt phẳng saturation/value, hue, RGB và alpha,
  xem trước màu/mã ARGB, xác nhận hoặc hủy. Alpha áp dụng vào renderer.
- Giữ nguyên quyền, Clipboard 2 giờ và các chức năng offline.


## 0.2.3-offline — 2026-12-06

- Nút đáy phải thành Mở rộng: Clipboard, Copy/Cắt/Dán/Chọn tất cả, con trỏ, Giao diện/Cài đặt;
  bỏ Clipboard cạnh Space và nút Clipboard riêng ở footer numpad.
- Dùng Google Material Symbols Outlined cho các icon điều khiển; Clipboard dùng content_copy.
- AppearanceActivity ghim bàn phím xem trước tương tác trong app, cùng mã UI với IME.
- Liquid Glass mặc định trong suốt, chỉnh độ hiện, glint theo điểm chạm và phản hồi nhanh;
  không thay vùng chạm hoặc blur nội dung ứng dụng phía sau.
- Theo phạm vi mới: tự nhớ Copy khi MiniKey là IME mặc định và còn hoạt động, thời hạn 2 giờ;
  mã hóa trên worker, 60 mục gần đây + 20 ghim, bỏ qua nội dung gắn cờ nhạy cảm/màn hình khóa.
- Clipboard dạng thẻ 2 cột và hai tab, dán/ghim/xóa; không cần Đọc clipboard.
- Nâng cấp giữ các mục Lưu cũ ở Đã ghim. Không thay đổi quyền mạng/mic/backup.
- Thêm kiểm thử TTL bằng đồng hồ giả, migration, glyph icon/kính alpha, preview cố định
  và Copy thật từ APK khác → tự ghi nhận → chạm thẻ dán.


## 0.2.2-offline — 2026-12-06

- Đóng gói Google Noto Color Emoji 2D (SIL OFL 1.1), danh mục 3.944 emoji Unicode 17,
  9 nhóm, lưới tái sử dụng ô và tải font/dữ liệu ngoài main thread.
- Nút Clipboard riêng; chuyển đổi VI/EN bằng địa cầu ở vùng dưới, giữ để chọn IME.
- Tùy chỉnh chiều cao phím chữ 42–70 dp, số 48–80 dp và khoảng nâng từ đáy 0–80 dp.
- Tùy chọn màu nền/mặt phím/ánh kính bằng swatch hoặc #RRGGBB, tự chọn màu chữ.
- Phím 3D nhẹ, Liquid Glass vẽ gradient/viền phản sáng/chiều sâu; giữ tùy chọn phẳng.
- Press feedback 65 ms vào / 91 ms ra (giảm 35% so với mốc 100/140 ms);
  nhập chữ không đợi hiệu ứng.
- Numpad 4 cột: 123+ / 456− / 789. / *0-Xóa-action.
  Giữ 0 chọn #, giữ phép tính để chọn biến thể; cho phép biến thể số trong ô nhạy cảm.
- Giữ nguyên privacy, Telex và Enter Zalo của 0.2.1; không thêm quyền hoặc gọi mạng.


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
