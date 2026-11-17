# MiniKey · Android keyboard MVP (0.1.0)

**MiniKey** là bản mẫu bàn phím Android tự làm, tối giản kiểu Gboard, dành cho HONOR Magic 5 Pro / MagicOS 10 và các máy Android tương thích.

> **Trạng thái:** Mã nguồn đã được tạo và kiểm tra cú pháp Java/XML; bộ gõ Telex đã có bài kiểm thử tự động. **Chưa build/kiểm thử APK trên thiết bị thật** trong môi trường tạo bản mẫu này (không có Android SDK/Gradle và môi trường chạy không truy cập được các kho tải SDK). File `preview.html` là bản mô phỏng giao diện, không thay thế APK.

## Chức năng đã đưa vào mã nguồn

- IME độc lập viết bằng Java, `InputMethodService`, QWERTY / bàn phím ký tự số, bật/tắt Telex cơ bản; phím Shift, xóa, Enter, đổi bàn phím; vuốt Space để chuyển con trỏ.
- Emoji phổ biến, chọn trực tiếp trong tab `☺`.
- Nhập nhiều ảnh PNG/WebP hoặc ZIP từ trình chọn tài liệu Android; lưu ảnh trong kho nội bộ, tối đa **6 MB/ảnh**, tối đa 1.000 mục ZIP. Không cần quyền đọc toàn bộ bộ nhớ.
- Sticker: xem hình, đổi tên để gắn từ khóa, gắn yêu thích, xem gần đây, gợi ý sticker trùng từ đang gõ.
- Gửi ảnh qua Android `InputConnection.commitContent`; nếu app nhận không hỗ trợ, mở menu **Chia sẻ** của Android. Zalo/Messenger không được đảm bảo gửi thành sticker gốc.
- Dịch Anh–Việt, viết gọn, viết lịch sự qua **OpenAI Responses API**, gọi mạng chỉ sau khi người dùng bấm nút. Kết quả hiện dưới dạng bản xem trước, chỉ chèn vào tin nhắn khi được xác nhận.
- Khóa OpenAI API được **mã hóa bằng Android Keystore**, không hard-code, không thu thập thói quen gõ, không có analytics, quảng cáo hoặc máy chủ riêng. Trường mật khẩu không bật AI/gợi ý/sticker.
- Chiều cao phím 42–60dp, rung khi chạm bật/tắt, tùy chọn gợi ý.

## Chức năng *chưa* có như Gboard/Laban Key

Bản này là MVP: **chưa có** mô hình sửa lỗi và dự đoán từ quy mô lớn, từ điển tiếng Việt đầy đủ, vuốt chữ liên tục, nhập giọng nói, theme nâng cao, bàn phím nổi, đa layout, đồng bộ hóa. Telex mới hỗ trợ các quy tắc thông dụng, còn lỗi với một số tổ hợp hiếm và hành vi chỉnh sửa vị trí con trỏ. Cần hoàn thiện/kiểm thử trước khi dùng làm bàn phím chính.

## 1. Xem thử giao diện ngay

Mở `preview.html` bằng Chrome/Edge trên điện thoại hoặc máy tính. Có thể gõ thử, chuyển tab emoji, nhập ảnh PNG/WebP để xem bố cục. **Không thể dùng trang HTML làm bàn phím hệ thống** và các nút AI trong preview chỉ mô phỏng.

## 2. Build APK bằng GitHub Actions (không cần cài Android Studio)

1. Tạo một repository GitHub **private** mới, ví dụ `MiniKey-Android`.
2. Đẩy toàn bộ nội dung thư mục `MiniKey` lên branch `main`, bao gồm thư mục `.github/workflows/` (đừng chỉ upload file ZIP một mình).
3. Vào tab **Actions** → workflow **Build MiniKey APK** → **Run workflow**. Có thể chờ workflow tự chạy sau push.
4. Khi job thành công, tải artifact `MiniKey-debug-apk` từ màn hình run, giải nén để lấy `app-debug.apk`.
5. Chép APK sang Magic 5 Pro và cài đặt (máy có thể yêu cầu cấp quyền cài ứng dụng từ nguồn này).

Nếu job lỗi, xem log step `gradle :app:assembleDebug` để biết nguyên nhân. Chưa xác nhận workflow thành công vì môi trường hiện tại không có Android SDK và không chạy được GitHub Actions.

## 3. Build APK trên máy tính bằng Android Studio

Yêu cầu: JDK 17, Android SDK Platform API 35, Build Tools 35.0.0, Android Gradle Plugin 8.7.3, Gradle 8.9.

Mở dự án trong Android Studio, thiết lập Gradle 8.9 (dùng Gradle cài sẵn hoặc tạo wrapper từ Gradle 8.9), Sync, rồi **Build → Build APK(s)**. Đường dẫn APK khi build xong: `app/build/outputs/apk/debug/app-debug.apk`.

Dự án không chứa `gradlew` hoặc Gradle Wrapper JAR vì môi trường tạo bản mẫu không có bản Gradle để sinh wrapper. Workflow GitHub Actions đã thiết lập phiên bản Gradle độc lập với wrapper.

## 4. Kích hoạt trên HONOR MagicOS 10

1. Cài APK và mở app **MiniKey**.
2. Bấm **Bật MiniKey trong cài đặt** → kích hoạt MiniKey trong danh sách bàn phím.
3. Bấm **Chọn MiniKey làm bàn phím** → chọn MiniKey từ menu hệ thống.
4. Bấm **Nhập hình**, chọn nhiều ảnh `.png`/`.webp`, hoặc **Nhập ZIP**.
5. Mở Telegram/WhatsApp/Messenger/Zalo, chạm vùng nhập, chọn tab `▧` rồi chọn sticker. Nơi không nhận `commitContent` sẽ hiện menu chia sẻ.
6. Muốn AI, vào Cài đặt MiniKey, nhập **OpenAI API key** của bạn, lưu, rồi dùng nút `✦` trên bàn phím. Khóa API không phải gói ChatGPT Plus; API có thể phát sinh phí theo mức sử dụng.

**Lưu ý:** trên ROM nội địa Trung Quốc, vị trí tên menu, yêu cầu cài APK ngoài và lựa chọn bàn phím có thể khác nhau. Không cần root. Không có quyền truy cập nào từ bên ngoài để tự cài lên điện thoại của bạn.

## 5. Quyền riêng tư

- Không có quyền truy cập tệp rộng; chỉ sao chép file do bạn chọn bằng trình duyệt tệp của Android.
- API key mã hóa bằng Android Keystore. Không ghi token vào log. Không bật sao lưu dữ liệu app.
- AI chỉ truy cập văn bản được chọn hoặc tối đa 180 ký tự của dòng ngay trước con trỏ **khi nhấn nút AI**. Văn bản đi tới `https://api.openai.com/v1/responses` theo HTTPS, với tham số `store=false`. Không có yêu cầu chạy nền.
- **Không nhập thông tin tài chính/mật khẩu nhạy cảm bằng bản prototype chưa qua kiểm thử bảo mật.** Bàn phím thứ ba theo Android có quyền xem phím gõ, dù mã nguồn này không ghi lại dữ liệu.
- Dùng API key trực tiếp trong ứng dụng di động chỉ phù hợp bản cá nhân thử nghiệm; nếu phân phối rộng, nên dùng backend/proxy có xác thực và giới hạn chi phí thay vì nhúng API key người dùng vào client.

## 6. Kiểm thử mã nguồn ngoại tuyến

```sh
mkdir -p /tmp/minikey-test
javac -encoding UTF-8 -d /tmp/minikey-test \
  app/src/main/java/com/minikey/ime/TelexEngine.java \
  tests/TelexEngineTest.java tests/SyntaxCheck.java
java -cp /tmp/minikey-test TelexEngineTest
java -cp /tmp/minikey-test SyntaxCheck $(find app/src/main/java -name '*.java')
```

Lưu ý: `SyntaxCheck` chỉ kiểm tra cú pháp Java bằng parser, **không** kiểm tra kiểu Android, không phải bằng chứng đã build được APK.

## Tệp quan trọng

- `app/src/main/java/com/minikey/ime/MiniImeService.java` – UI và hành vi bàn phím
- `app/src/main/java/com/minikey/ime/TelexEngine.java` – bộ gõ Telex
- `app/src/main/java/com/minikey/ime/StickerRepository.java` – nhập và lập danh mục sticker
- `app/src/main/java/com/minikey/ime/StickerProvider.java` – URI chia sẻ sticker chỉ-đọc
- `app/src/main/java/com/minikey/ime/MainActivity.java` – cấu hình và nhập sticker
- `app/src/main/java/com/minikey/ime/AiClient.java` – OpenAI Responses API
- `app/src/main/java/com/minikey/ime/SecureApiKey.java` – mã hóa credential
- `.github/workflows/build-apk.yml` – build APK tự động

## Tham khảo API chính thức

- Android input method: https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method
- Android rich content: https://developer.android.com/reference/android/view/inputmethod/InputConnection#commitContent(android.view.inputmethod.InputContentInfo,%20int,%20android.os.Bundle)
- OpenAI Responses API: https://developers.openai.com/api/reference/resources/responses/methods/create
- Model `gpt-6-luna`: https://developers.openai.com/api/docs/models
