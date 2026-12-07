# MiniKey 0.2.8 · Live Glass

[![Build APK](https://github.com/tokhoi/MiniKey_V1/actions/workflows/build-apk.yml/badge.svg)](https://github.com/tokhoi/MiniKey_V1/actions/workflows/build-apk.yml)

**[Tải APK thử mới nhất](https://github.com/tokhoi/MiniKey_V1/releases/download/dev/MiniKey-debug.apk)** ·
[Trang tải / thông tin commit](https://github.com/tokhoi/MiniKey_V1/releases/tag/dev) ·
[SHA-256](https://github.com/tokhoi/MiniKey_V1/releases/download/dev/SHA256SUMS.txt)

Link dev được tạo/cập nhật sau khi push lên main và workflow mới chạy thành công.
Việc sửa workflow ở máy local chưa tạo một bản tải trên GitHub.

## Live Glass — trong suốt nền ứng dụng
- Glass không vẽ ảnh nền, preset, lớp màu phủ hoặc nền dock đặc.
  Nền ứng dụng đang gõ được Android hiển thị trực tiếp qua khoảng trống và mặt phím.
- Phím dùng kính trung tính rất mỏng, viền phản sáng, bloom theo điểm chạm;
  màu nhìn thấy hòa theo nền thật bằng alpha compositing, không lấy mẫu/chụp màn hình chat.
- Blur nền ứng dụng 0–24 dp qua API Android 12+, 0 để trong rõ.
  Có listener khi hệ thống bật/tắt blur. Không làm mờ toàn bộ app phía trên bàn phím.
- Sáng/tối chọn màu chữ; bóng tương phản cho nhãn/icon giúp đọc trên nền khác nhau.
  3D/Phẳng vẫn dùng bảng RGB. Màu Nền/Phím cũ không phủ lên Glass.
- Giữ Telex, gợi ý, Clipboard, emoji và toàn bộ vùng chạm.
- Chế độ này phụ thuộc phần nội dung app vẽ sau vùng IME. App resize có thể chỉ
  để lại nền trống/đơn sắc; MiniKey không ép đổi layout của app và không nhân bản
  phần chat phía trên xuống dưới. Preview trong cài đặt dùng nền chính màn hình cài đặt.
- Không có quyền quay màn hình, overlay, Internet hoặc mã dùng API ẩn/root.
  Hiệu ứng không được khẳng định tương đương toàn bộ refraction của vật liệu hệ thống.

Build 0.2.8 và 13 JVM tests đạt; 28 Android tests không cần UI đạt trên HONOR.
Cả bộ UI/IME cuối đang chờ mở khóa điện thoại để chạy lại; chưa nghiệm thu đầy đủ.
Chi tiết và các lượt lỗi nằm trong [TEST_REPORT.md](TEST_REPORT.md).

## Push lên GitHub để có link APK
1. Commit các thay đổi mã nguồn, font/assets và .github/workflows/build-apk.yml.
   Giữ .tools/, local.properties và dữ liệu riêng ngoài Git.
2. Push main bằng GitHub Desktop hoặc Git như bình thường.
3. Actions → Build MiniKey APK → job build + release thành công:
   link tải nằm ngay trong Summary và trong Release dev.
   Link APK ở đầu README giữ nguyên qua các lần push.
4. Tag v* tạo Release riêng theo phiên bản; pull request chỉ build/test, không publish.

Workflow chỉ dùng GITHUB_TOKEN có contents:write ở job release; không cần PAT để publish.
Nếu chính sách repository/organization chặn quyền này, chủ repo cần cho phép workflow tạo release.
CI chạy JVM tests và build Android; kiểm thử thiết bị thật được ghi riêng trong TEST_REPORT.md.

APK là bản debug thử nghiệm. Để giữ chữ ký CI ổn định/cài đè không mất dữ liệu, có thể đặt
repository Actions secret MINIKEY_DEBUG_KEYSTORE_B64 bằng base64 của một debug.keystore
dùng alias/password Android debug mặc định (androiddebugkey / android).
Secret chỉ được giải mã trong runner và không upload vào artifact/release.
Không đặt keystore hoặc khóa production vào repository.
Khi chưa có secret, runner dùng debug key tạm; chữ ký có thể khác APK local hoặc lần build trước.



## Hành vi hiện tại — 0.2.6

- Space chốt từ: `đưọc␠ + w → đưọc␠ư`, không sửa ngược qua Space.
  Muốn sửa: `đưọc␠ → Backspace → w → được`.
  Bộ nhớ tạm 3 giây giúp khôi phục đúng keystroke khi xóa Space.
- URL cho gõ Telex và chữ có dấu; không tự viết hoa hoặc học từ trong URL.
  Email và mật khẩu vẫn nhập trực tiếp.
- `ddc` / `DDC` giữ nguyên sau khi gõ trọn tổ hợp.
- Space hiển thị **VI · Telex** hoặc **EN** theo ngôn ngữ đang chọn.
- Dòng gợi ý tự học từ riêng lẻ (2–32 chữ, tối đa 500 từ), xếp theo tần suất,
  tìm được cả khi tiền tố chưa có dấu. Chỉ chèn khi chạm chọn, không tự sửa.
  Có công tắc và nút xóa tại Cách gõ. Từ đã học lưu AES-GCM/Android Keystore,
  không backup, không gửi mạng; không học từ clipboard, mật khẩu, email, URL hoặc số.
- Tab nhóm emoji chỉ hiện icon; giữ tên nhóm cho TalkBack.
- ABC thường dùng phím phẩy, giữ để chọn chấm/dấu khác; email/URL vẫn có chấm thuận tiện.
- Gõ ký hiệu ở 123/#+= rồi Space sẽ trở lại ABC. Numpad theo loại ô nhập giữ nguyên.

Các mô tả 0.2.5 bên dưới là lịch sử và đã được thay thế bởi hành vi Space/Backspace bên trên.


## Mới trong 0.2.5

- Sau khi nhấn Space, giữ tạm từ vừa soạn trong RAM, có hiệu lực **3 giây**:
  `đưọc␠ + w → được␠`, `chuyẹn␠ + e → chuyện␠`, `ban␠ + s → bán␠`.
  Dấu cách giữ nguyên, không chuyển con trỏ vào giữa từ.
- Trong cửa sổ này, phím dấu hợp lệ ưu tiên sửa từ trước; đây là quy tắc chủ động,
  không đoán chính tả. Gõ chữ không sửa được từ trước sẽ bắt đầu từ mới.
  Có thể tắt tại **Cách gõ → Sửa dấu sau Space trong 3 giây** nếu muốn
  s/f/r/x/j hoặc phím dấu khác luôn bắt đầu từ mới sau Space.
- Hủy bộ nhớ tạm khi hết hạn, đổi selection/con trỏ/ô nhập, xóa, chèn ký hiệu,
  Enter, đổi chế độ hoặc rời IME; chỉ lưu một từ tối đa 64 ký tự, không ghi ra đĩa.
  English, email, URL, số và mật khẩu không dùng cơ chế này.
- Trước khi sửa, kiểm tra đúng hậu tố và vị trí selection. Nếu editor không cung cấp
  thông tin đủ tin cậy hoặc từ đã thay đổi, không quay lại sửa.
  Trên Android dưới 12, chỉ sửa khi đã nhận được callback vị trí con trỏ phù hợp.


## Mới trong 0.2.4

- Telex: `w → ư`, `uow → ươ`; `ww` lấy lại chữ w.
  Khi vẫn đang soạn từ, `chuyenj → chuyẹn`, thêm `e → chuyện`.
  Kéo dài `ddaxaaaa → đãaaaa`, dấu không trôi sang cuối chuỗi nguyên âm.
  Từ 0.2.5 có cửa sổ sửa 3 giây sau Space như mô tả bên trên; đổi ô hoặc di chuyển con trỏ vẫn chốt từ.
- Tự viết hoa đầu câu theo thông tin editor, mặc định bật và có công tắc tắt.
  Shift thủ công/Caps Lock vẫn có ưu tiên; không áp dụng cho mật khẩu, email, URL và số.
  Nếu editor không cung cấp trạng thái viết hoa, chỉ kiểm tra tạm tối đa 64 ký tự trước con trỏ
  để nhận ranh giới câu; không lưu/log/gửi nội dung đó.
- Cài đặt chia thành các thẻ: Giao diện, Cách gõ, Clipboard, Bật và chọn bàn phím, Gõ thử, Riêng tư.
- Giao diện → mở bàn phím luôn hiển thị → chọn Nền / Phím / Ánh kính:
  bảng màu trực quan, sắc màu, R/G/B (0–255), opacity (0–100%), xem mã #AARRGGBB,
  Áp dụng hoặc Hủy. Màu và alpha được lưu cùng cấu hình.
  RGB nền chỉ áp dụng 3D/Phẳng; từ 0.2.8 Glass để lộ nền ứng dụng thật như mô tả đầu README.


Bàn phím Android độc lập, Telex + English, giao diện gọn với phím theo tỷ lệ.
Không dùng mã, icon, font, emoji art hay branding của Apple. Font chữ dùng sans-serif Android; bảng emoji dùng font màu Google Noto đóng gói offline.
Emoji gửi đi là Unicode và do ứng dụng nhận hiển thị. Phím mở emoji dùng font Google Material Symbols
Outlined cho các icon điều khiển (subset đóng gói offline), gồm content_copy cho Clipboard. Giấy phép
Apache 2.0 và nguồn font nằm trong app/src/main/assets/licenses/.

## Phạm vi mới

Bản MVP này chạy offline, **không có quyền INTERNET hoặc mic**, không analytics,
không lưu câu hoặc lịch sử phím gõ. Nếu bật gợi ý tự học, chỉ lưu từ riêng lẻ đủ điều kiện đã chốt, mã hóa trên máy và có thể xóa/tắt. Theo yêu cầu của bản 0.2.3, Clipboard tự ghi nhận các lần Copy khi MiniKey là IME mặc định và dịch vụ đang hoạt động, giữ mục thường 2 giờ. Có công tắc tắt; dữ liệu được mã hóa và không backup.
Không tự sửa hoặc tự thay từ; chỉ có gợi ý hoàn thành từ khi chạm chọn. Không có hàng số hoặc toolbar mặc định.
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
5. Tắt: giữ nút địa cầu để mở danh sách IME, chọn bàn phím khác rồi tắt MiniKey trong
   Android Settings → danh sách bàn phím. Tên menu trên MagicOS có thể khác.

- Chạm địa cầu ở vùng dưới bàn phím: đổi Telex / English, vị trí phím không đổi; giữ để chọn IME khác.
  Đã bỏ nút VI/EN và Clipboard cạnh Space. Nút ba chấm ở dưới mở bảng thao tác nhanh, bao gồm Clipboard.
- Shift: một lần viết hoa một ký tự, hai lần trong 350 ms bật Caps Lock; chạm lại tắt.
- Giữ Xóa: xóa lặp sau thời gian nhấn giữ của hệ thống; nhả/hủy/ẩn IME dừng callback.
- Space đôi (có công tắc): trong 450 ms, chỉ sau chữ do IME vừa nhập ở ô text thường.
- Giữ Space rồi rê: di chuyển caret bằng DPAD; thả không chèn Space. Nếu editor không
  xử lý DPAD thì không cố thay vùng chọn bằng các offset suy đoán.
- Giữ nguyên âm/d: chọn biến thể; rê ngang sang phải rồi nhả. Với TalkBack,
  dùng hành động nhấn giữ và chọn ký tự trong popup.
- Sáng/tối, chiều cao chữ 42–70 dp (mặc định 54), số/passcode 48–80 dp (mặc định 62), khoảng nâng từ đáy 0–80 dp, rung nhẹ và Space đôi lưu trong app cài đặt.
  Chiều cao ở landscape được giới hạn 44 dp để còn chỗ cho editor.

## Bố cục, Zalo và clipboard
- Phím có mặt cách nhau 6 dp ngang / 10 dp dọc, vùng chạm vẫn phủ toàn ô.
  Shift dùng Google Material Symbols; bật Shift/Caps đổi toàn nền sang trắng và mũi tên đen.
- Numpad/mật khẩu số dùng 4 cột: 1 2 3 + / 4 5 6 − / 7 8 9 . / * 0 Xóa action.
  Giữ 0 để nhập #; giữ +/− để chọn phép tính khác; giữ chấm để chọn dấu khác.
  Phím 7–9 được giữ đầy đủ. Mở rộng → Clipboard dùng được cả từ numpad.
  Ô mật khẩu chữ: bấm 123 mở numpad, ABC quay về chữ.
  Các ô chỉ cho số có thể từ chối *, # hoặc phép tính theo bộ lọc của ứng dụng.
- Mặc định bật “Zalo: Enter xuống dòng thay vì Gửi”. Chỉ áp dụng package com.zing.zalo
  với ô text thường yêu cầu action SEND. Tìm kiếm, email, URL, mật khẩu và app khác giữ action.
  Zalo vẫn có thể áp dụng bộ lọc riêng; cần xác nhận trên phiên bản Zalo thực tế.
- Nút ba chấm Mở rộng có Clipboard, Copy/Cắt/Dán/Chọn tất cả, con trỏ trái/phải,
  Giao diện và Cài đặt; bàn phím chữ vẫn gọn, không có toolbar trên hàng QWERTY.
- Clipboard tự hiện lịch sử dạng thẻ 2 cột, tab “2 giờ” và “Đã ghim”, không có nút Đọc.
  Chạm thẻ để dán, ghim để giữ lâu hơn, xóa từng thẻ hoặc xóa tab.
- Mặc định bật tự nhớ Copy trong bản này theo phạm vi mới. Tối đa 60 mục gần đây +
  20 mục ghim, 2.000 ký tự/mục; khử trùng lặp, AES-GCM + Android Keystore, I/O trên worker.
  Mục thường hết hạn 2 giờ tính từ timestamp lần Copy. Lọc khi đọc, dọn mỗi phút khi
  dịch vụ/màn hình đang chạy; khi app bị dừng, lần mở sau sẽ lọc và xóa các mục hết hạn.
- Các đoạn đã Lưu thủ công từ 0.2.1/0.2.2 được chuyển sang Đã ghim, không mất dữ liệu.
  Xóa một mục không làm nó tự xuất hiện lại từ cùng bản clipboard cũ.
- Chỉ ghi nhận văn bản khi MiniKey đang là IME mặc định và dịch vụ còn hoạt động.
  Không khôi phục được các lần Copy trước khi tính năng chạy, khi đổi IME hoặc bị ROM dừng.
  Chỉ đọc text có sẵn, không mở URI ảnh/tệp hoặc truy cập mail/SMS.
- Bỏ qua Copy gắn cờ nhạy cảm, màn hình khóa và lúc IME hiện trong ô nhạy cảm.
  Ô mật khẩu/cờ không cá nhân hóa ẩn lịch sử, chỉ có Dán do người dùng bấm.
  Bảo vệ phụ thuộc cờ do ứng dụng nguồn đặt khi không biết loại ô nhập nguồn.
- Xem giới hạn nền tảng: https://developer.android.com/reference/android/content/ClipboardManager

## Emoji và giao diện
- Bảng có 3.944 chuỗi fully-qualified Unicode Emoji 17.0, 9 nhóm, gồm tông da,
  cờ và các tổ hợp ZWJ. Font Noto Color Emoji 2D đầy đủ (~10,23 MiB) được đóng gói
  trong APK theo SIL OFL 1.1, cùng license dữ liệu Unicode; nguồn/pin commit trong assets/licenses.
- Chạm emoji mở lưới theo nhóm. Lưới tái sử dụng ô, dữ liệu/font tải trên luồng riêng;
  không dựng đồng thời hàng nghìn View. Không gọi mạng, không dùng artwork/font Apple.
- Màu nền, mặt phím, ánh kính có bảng màu nhanh và mã #RRGGBB tùy chọn.
  Màu chữ được chọn sáng/tối theo độ sáng mặt phím.
- 3 chế độ: Liquid Glass trong suốt (mặc định cho cấu hình mới), khối 3D nhẹ và phẳng.
  Độ hiện phím kính 8–70% (mặc định 24%), glint đi theo điểm chạm và lún nhẹ; hitbox không co giãn.
  Từ 0.2.8, Glass dùng nền ứng dụng thật và window blur khi hỗ trợ; viền/bloom do MiniKey vẽ. Không phải vật liệu hệ thống MagicOS.
- Nhấn tô màu 65 ms, nhả 91 ms, tương ứng giảm 35% so với mốc thiết kế 100/140 ms.
  Ripple cũ do hệ thống điều khiển nên không tuyên bố đã đo nhanh hơn đúng 35% trên mọi máy.
  Commit phím không chờ animation, nhấn giữ/con trỏ/Xóa lặp giữ thời gian riêng.
- Vùng địa cầu cao tối thiểu 44 dp, cộng khoảng nâng tùy chọn. Landscape giới hạn
  phần nâng 24 dp và chiều cao hàng 44 dp. System insets vẫn được chừa riêng.

## Chỉnh giao diện với bàn phím luôn hiện
Settings → “Giao diện • mở bàn phím luôn hiển thị”, hoặc Mở rộng → Giao diện.
Màn hình này ghim chính KeyboardUi ở đáy để xem trước/gõ tương tác, điều chỉnh ngay
chiều cao, nâng đáy, độ trong và màu; cuộn phần cài đặt không làm mất bàn phím.
Đây là bàn phím xem trước bên trong app, không cần thay IME mặc định hay quyền overlay.
Mã màu dùng bàn phím xem trước; nút hình bàn phím ở góc phải đổi giữa chữ và số. Không lưu chữ gõ thử.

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
- Email, URL, mật khẩu, số và cờ không cá nhân hóa dùng nhập trực tiếp, kể cả khi Telex đang bật.

## Kiến trúc

- AndroidImeService.kt: vòng đời IME, EditorInfo, mode/ngôn ngữ/Shift.
- KeyboardLayout.kt: dữ liệu hàng phím, tỷ lệ, nhãn, biến thể.
- KeyboardUi.kt: mặt phím inset trong vùng chạm liền nhau, press feedback, preview, haptic,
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
