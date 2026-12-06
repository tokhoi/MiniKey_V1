# MiniKey 0.2.1 · Offline Kotlin IME

Bàn phím Android độc lập, Telex + English, giao diện gọn với phím theo tỷ lệ.
Không dùng mã, icon, font, emoji art hay branding của Apple. Font sans-serif và emoji
do Android trên thiết bị hiển thị. Phím mở emoji dùng font Google Material Symbols
Outlined, glyph mood (subset 1.964 byte, đóng gói offline trong APK). Giấy phép
Apache 2.0 và nguồn font nằm trong app/src/main/assets/licenses/.

## Phạm vi mới

Bản MVP này chạy offline, **không có quyền INTERNET hoặc mic**, không analytics,
không đọc clipboard nền, không lưu nội dung gõ. Lưu cấu hình và các đoạn clipboard bạn chủ động bấm Lưu; không backup dữ liệu.
Không có tự sửa, đoán từ, hàng số hoặc toolbar mặc định.
AI, sticker, khóa API và mã Java v0.1 còn trong repo để đối chiếu nhưng bị loại khỏi
source set và manifest của APK mới. Dữ liệu của bản cũ không được truy cập bởi mã mới;
cập nhật APK không tự xóa dữ liệu cũ trên máy.

Hai mốc nghiệm thu:

- **A:** ABC / 123 / trang ký hiệu, emoji Unicode, bàn phím số; bật/chọn IME bằng UI.
- **B:** Telex, Shift ba trạng thái, nhấn giữ, Space đôi, trackpad, loại ô nhập,
  vòng đời composing và ma trận kiểm thử.

Trạng thái thực tế và các ca chưa thử nằm trong TEST_REPORT.md. Việc có mã nguồn
không đồng nghĩa mọi ca nghiệm thu đã đạt.

## Bật, dùng và tắt

1. Cài app/build/outputs/apk/debug/app-debug.apk.
2. Mở MiniKey → Bật MiniKey trong cài đặt → bật công tắc và xác nhận thông báo Android.
3. Quay lại → Chọn bàn phím → chọn MiniKey. Ứng dụng không tự thay IME mặc định.
4. Gõ thử trong ô native của Settings hoặc trang native / WebView offline.
5. Tắt: giữ VI/EN để mở danh sách IME, chọn bàn phím khác rồi tắt MiniKey trong
   Android Settings → danh sách bàn phím. Tên menu trên MagicOS có thể khác.

- Chạm VI/EN: đổi Telex / English, vị trí phím không đổi; giữ để chọn IME khác.
- Shift: một lần viết hoa một ký tự, hai lần trong 350 ms bật Caps Lock; chạm lại tắt.
- Giữ Xóa: xóa lặp sau thời gian nhấn giữ của hệ thống; nhả/hủy/ẩn IME dừng callback.
- Space đôi (có công tắc): trong 450 ms, chỉ sau chữ do IME vừa nhập ở ô text thường.
- Giữ Space rồi rê: di chuyển caret bằng DPAD; thả không chèn Space. Nếu editor không
  xử lý DPAD thì không cố thay vùng chọn bằng các offset suy đoán.
- Giữ nguyên âm/d: chọn biến thể; rê ngang sang phải rồi nhả. Với TalkBack,
  dùng hành động nhấn giữ và chọn ký tự trong popup.
- Sáng/tối, chiều cao chữ 42–64 dp (mặc định 54), số/passcode 48–76 dp (mặc định 62), rung nhẹ và Space đôi lưu trong app cài đặt.
  Chiều cao ở landscape được giới hạn 44 dp để còn chỗ cho editor.

## Bố cục, Zalo và clipboard
- Phím có mặt cách nhau 6 dp ngang / 10 dp dọc, vùng chạm vẫn phủ toàn ô.
  Shift là hình học tự vẽ, bè và đậm; bật Shift/Caps đổi toàn nền sang trắng và mũi tên đen.
- Numpad và mật khẩu số có bốn hàng 123 / 456 / 789 / * 0 # Xóa.
  Hàng tiện ích nhỏ bên dưới có Dán mã, action và + hoặc dấu âm/thập phân nếu ô cho phép.
  Ô mật khẩu chữ: bấm 123 mở numpad, ABC quay về chữ.
  Các ô chỉ cho số có thể từ chối * / # theo bộ lọc của ứng dụng.
- Mặc định bật “Zalo: Enter xuống dòng thay vì Gửi”. Chỉ áp dụng package com.zing.zalo
  với ô text thường yêu cầu action SEND. Tìm kiếm, email, URL, mật khẩu và app khác giữ action.
  Zalo vẫn có thể áp dụng bộ lọc riêng; cần xác nhận trên phiên bản Zalo thực tế.
- Chạm emoji → Clipboard (hoặc giữ emoji mở bảng tiện ích), rồi bấm Đọc clipboard.
  Không có listener theo dõi Copy, không đọc clipboard khi vừa mở bảng.
- Bấm Dán để chèn nguyên đoạn; Dán mã chỉ hiện khi có đúng một nhóm 4–8 chữ số,
  có thể dùng cho mã vừa Copy từ SMS/mail. Đây là hỗ trợ clipboard, không tự lấy OTP
  từ hộp thư/SMS, không phải tích hợp SMS Retriever hay inline Autofill.
  Nếu nguồn có nhiều số hoặc là số điện thoại, hãy Copy riêng mã.
- Bấm Lưu mới thêm vào bộ nhớ: tối đa 20 mục, 2.000 ký tự/mục, khử trùng lặp,
  AES-GCM với khóa Android Keystore, lưu cục bộ. Chạm mục để dán, Xóa/Xóa hết để bỏ.
- Ô nhạy cảm không hiển thị hoặc lưu lịch sử. Bản clipboard gắn cờ nhạy cảm chỉ được dán.
  Bản xem vừa đọc tự hết hạn sau 2 phút và xóa khỏi RAM khi đổi ô/ẩn bàn phím.
  Không lưu mật khẩu hay mã dùng một lần vào lịch sử, dù nguồn không gắn cờ nhạy cảm.

## Tải APK
Repo công khai: https://github.com/tokhoi/MiniKey_V1
Trang phát hành: https://github.com/tokhoi/MiniKey_V1/releases
Tag v* chạy unit test/build và phát hành MiniKey-debug.apk cùng SHA256SUMS.txt.
APK do CI build có chứng chỉ debug khác APK build trên máy phát triển; không cài đè được
nếu chữ ký khác. Để cập nhật bản đang dùng trên HONOR, dùng APK build local cùng khóa.
Gỡ app sẽ mất các cấu hình/clipboard đã lưu; hãy cân nhắc trước khi đổi nguồn APK.

## Quy tắc Telex

LanguageEngine giữ phím gốc trong RAM của từ hiện tại, render lại sau mỗi phím và
chuẩn hóa NFC. Backspace hoàn tác từng phím vật lý; không dùng từ điển/autocorrect.

- aa/ee/oo → â/ê/ô; aw/ow/uw → ă/ơ/ư; dd → đ; uow → ươ.
- s/f/r/x/j: sắc/huyền/hỏi/ngã/nặng; dấu mới thay dấu cũ. z bỏ dấu thanh.
- Lặp phím biến đổi để thoát: aaa → aa, eee → ee, ass → as, ddd → dd.
- a/e/o chỉ sửa nguyên âm liền trước; w có thể đặt sau phụ âm cuối.
- Ưu tiên ê/ô/ơ làm âm chính. Loại u sau q, i sau g khi có nguyên âm khác.
  Âm tiết đóng dùng nguyên âm cuối; âm tiết mở ia/ua/ưa dùng nguyên âm đầu,
  oa/oe/uy dùng nguyên âm cuối (hoà, khoẻ, thuỷ); cụm >=3 dùng nguyên âm giữa.
- Đây là quy tắc MVP xác định trước, không có bộ phân tích mọi âm tiết tiếng Việt.
  Để giữ nguyên tên riêng/từ tiếng Anh, chuyển EN trước khi gõ hoặc dùng quy tắc thoát.
  Không tự nhận diện tiếng Anh và không tự thêm dấu ngoài thao tác Telex.
- Email, URL, mật khẩu, số và cờ không cá nhân hóa dùng nhập trực tiếp, kể cả khi nút VI bật.

## Kiến trúc

- AndroidImeService.kt: vòng đời IME, EditorInfo, mode/ngôn ngữ/Shift.
- KeyboardLayout.kt: dữ liệu hàng phím, tỷ lệ, nhãn, biến thể.
- KeyboardUi.kt: mặt phím inset trong vùng chạm liền nhau, ripple, preview, haptic,
  nhấn giữ, callback lặp và trackpad. Mỗi phím là View có nhãn accessibility.
- LanguageEngine.kt: Kotlin thuần, không phụ thuộc Android.
- EditorAdapter.kt: composing/commit, selection, xóa grapheme ICU, DPAD, editor action.
- SettingsActivity.kt: cấu hình/hướng dẫn/ô thử; không tự chọn bàn phím.
- ImeTestActivity.kt: fixture native + WebView tắt JavaScript, file access và mạng.
- src/test: unit test engine; src/androidTest: editor và touch smoke tests.

Composing chỉ tồn tại trong từ hiện tại; kết thúc khi phân cách, đổi mode/ngôn ngữ,
ẩn IME, chuyển editor hoặc selection đi ra ngoài composing. Callback selection không
ghi lại nội dung. Xóa đọc tối đa 128 UTF-16 units ngay trước caret khi người dùng
nhấn Xóa và dùng ICU để tìm cụm ký tự cuối; nếu cửa sổ có thể cắt một cụm quá lớn,
ưu tiên không xóa thay vì để lại ký tự vỡ. Space đôi chỉ kiểm tra đúng một dấu cách.

## Build và test

JDK **17**, SDK 35, AGP 8.7.3 (Build Tools mặc định 34.0.0 trong lần build này),
Kotlin 2.0.21, Gradle Wrapper 8.9.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

Windows: dùng gradlew.bat và JAVA_HOME trỏ JDK 17. Nếu đường dẫn chứa Unicode làm
JDK 17/tool native lỗi, dùng đường dẫn ASCII (hoặc ánh xạ subst tạm cho workspace/SDK).
Không commit local.properties hay JDK trong .tools/. Android Studio cần Gradle JDK 17,
không dùng JDK 25 với Gradle 8.9.

Workflow CI dùng setup-android@v4 và wrapper. Chỉ coi CI đạt khi run GitHub Actions
thực tế thành công; xem TEST_REPORT.md để biết đã chạy ở môi trường nào.

Không đưa swipe typing, dictation, autocorrect, VNI, cloud sync hoặc AI vào MVP này.
