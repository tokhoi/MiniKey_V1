# MiniKey 0.2.8-live-glass — báo cáo kiểm thử
Ngày 07/12/2026, versionCode 10.

## Kết quả đã xác minh
- Build app + JVM + APK test cuối: **BUILD SUCCESSFUL**, **1 phút 27 giây**
  (shell-43). JVM **13/13 đạt**.
- Cài đè app và APK kiểm thử thành công trên HONOR Magic 5 Pro / PGT-AN10,
  Android 16 / MagicOS 10 (shell-44).
- Android tests không cần màn hình mở: **OK (28 tests)**, **0.817 giây**
  (shell-45): EditorSmoke 10, LateAccent 9, RequestedBehavior 4, LearnedWordsStorage 1,
  GlassV3 3, LiveGlass alpha 1.
- Ca alpha mới xác nhận giữa dock không có pixel nền và mặt phím không vẽ đặc.
  Ca cấu hình xác nhận Glass bỏ qua màu nền/phím cũ; 3D/Phẳng vẫn giữ màu RGB.
- Đã quan sát IME thật trên ứng dụng fixture riêng: nền đỏ của app hiện xuyên qua
  khoảng trống và mặt phím. Không dùng ảnh chụp chat làm background.
  Quan sát này dùng renderer Live Glass của 0.2.8; chưa thay thế kiểm thử toàn bộ
  APK cuối sau bổ sung chặn hàng phím chưa đo kích thước.
- HONOR báo cross-window blur supported=true, enabled=true qua wm disable-blur
  (chỉ truy vấn, không đổi cài đặt blur hệ thống).
- APK: app/build/outputs/apk/debug/app-debug.apk, **11.943.359 byte**.
  SHA-256: `B5616268D7B49CE15F350B6B7D4E76D1625E77DA5A68062634FFEF86078349EF`.
- aapt dump permissions không có uses-permission. git diff --check đạt.
- Workflow auto APK sau push main giữ nguyên; chưa push hoặc chạy CI online.

## Chưa đạt nghiệm thu thiết bị đầy đủ
- Lượt cả bộ shell-42 chạy 68 ca, có 18 lỗi, không đánh dấu pass.
  Live IME bị chặn vì màn hình HONOR khóa; các fixture UI không hiển thị/đo được.
  Một kỳ vọng màu còn theo Glass cũ cũng thất bại.
- Đã cập nhật test màu theo Glass mới, chờ fixture đo kích thước và thêm guard
  cho findKeyAt khi hàng phím chưa có kích thước (tránh coerceIn với khoảng rỗng).
  Chưa chạy lại cả bộ sau các sửa cuối vì đang chờ người dùng mở khóa máy.
- Ca kiểm thử đổi nền ứng dụng dưới IME chưa pass: các lượt đầu không thấy
  fixture khi màn hình khóa. Đã dùng shell launch và truy cập cửa sổ accessibility
  IME như fixture hiện có; không bỏ assertion so sánh pixel.
- Cần mở khóa rồi chạy lại:
```sh
adb shell am instrument -w com.minikey.ime.test/androidx.test.runner.AndroidJUnitRunner
```
- Chưa xác minh Glass trong Zalo/Telegram thực tế, nền ảnh/video đổi liên tục,
  pin/frame time, toàn bộ nền rất sáng/tối, hoặc blur bị hệ thống tắt.
  Không khẳng định chất lượng/refraction tương đương vật liệu của OS.
- Android chỉ compositing nội dung mà app thật sự vẽ sau IME; app resize có thể
  để lại nền đơn sắc/trống. MiniKey không ép app đổi layout hoặc lấy nội dung chat.
  [Cơ chế blur và giới hạn Android](https://source.android.com/docs/core/display/window-blurs).

---

# Lịch sử: MiniKey 0.2.7-glass-v3 — báo cáo kiểm thử
Ngày 07/12/2026, versionCode 9.

## Kết quả 0.2.7
- Build Android + JVM + APK kiểm thử: **BUILD SUCCESSFUL**, 1 phút 15 giây (shell-21).
  JVM: **13/13 đạt**, không thêm/sửa logic engine ở bản này.
- Cài đè APK thành công trên HONOR Magic 5 Pro / PGT-AN10, Android 16 / MagicOS 10.
- Lượt hồi quy cuối: **OK (66 tests)**, **78.175 giây** (shell-25).
  Gồm 63 ca hiện có + 3 ca GlassV3Test; APK test cuối build riêng shell-24.
- GlassV3Test: preset/viền/độ mờ và ưu tiên màu tùy chọn; render nền khác nhau,
  góc trong suốt; import ảnh PNG fixture vào vùng riêng, phối màu, blur/cache,
  từ chối dữ liệu không phải ảnh và xóa ảnh. Fixture tách dữ liệu người dùng.
- Có một ca Clipboard thất bại ở lượt đầu vì chưa có View của thẻ khi tìm.
  Chạy lại riêng đạt; đã thay chờ cố định 400 ms bằng đợi thẻ xuất hiện tối đa 3 giây,
  sau đó cả bộ 66 ca đạt. Không sửa logic Clipboard để vượt test.
- Đã xem giao diện thật, đổi Cực quang → Hoàng hôn → Cực quang, cập nhật ngay;
  để sẵn Cực quang / Liquid trong màn hình Giao diện. Đã gỡ APK kiểm thử.
  [Ảnh trên HONOR](docs/screenshots/honor-glass-v3-027.png).
- APK: app/build/outputs/apk/debug/app-debug.apk, **11.940.307 byte**.
  SHA-256: `CCD9A1A4A52DC2E354D09652C65F207D7EE93CA9547E02468DCA65E487E61C2D`.
- aapt dump permissions: chỉ package com.minikey.ime, không có uses-permission.
- Workflow qua actionlint 1.7.12: exit 0 (không chạy ShellCheck/Pyflakes).
  git diff --check đạt; chưa push hoặc chạy GitHub Actions/Release bản mới.

## Cách chạy lại
```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.minikey.ime.test/androidx.test.runner.AndroidJUnitRunner
```
Windows dùng gradlew.bat, JDK 17. Máy này dùng subst K: cho project, S: cho SDK,
G: cho Gradle user home để tránh lỗi đường dẫn Unicode của tool native.

## CI và giới hạn
- Push main: test/build → artifact → prerelease dev; APK/SHA-256 có link ở Summary,
  README và Release. Tag v* tạo bản riêng; pull request không publish.
- Link dev chỉ có bản mới sau khi workflow đã push và chạy thành công.
  Chữ ký debug CI cần secret tùy chọn để ổn định giữa các runner; xem README.
- Chưa chạy emulator trong lượt này; chưa xác minh CI online, Zalo thực tế,
  pin/frame time, ảnh rất lớn hoặc JPEG có EXIF xoay. EXIF chưa tự hiệu chỉnh.
- Kiểm thử nhập ảnh dùng fixture nội bộ; chưa đi hết quy trình chọn ảnh cá nhân
  qua từng provider SAF trên MagicOS. Không đọc thư viện ảnh ngoài ảnh người dùng chọn.
- Hiệu ứng kính dùng nền MiniKey vẽ/cache; blur cửa sổ phụ thuộc thiết bị.
  Chưa khẳng định tương đương vật liệu hệ thống Apple/MagicOS.

---

# Lịch sử: MiniKey 0.2.6-offline — báo cáo kiểm thử
Ngày 07/12/2026, versionCode 8.

## Kết quả hiện tại
- Build app + JVM + APK kiểm thử: BUILD SUCCESSFUL, **1 phút 27 giây** (shell-7).
- JVM: **13/13 đạt** (LanguageEngineTest 8, ClipboardTextTest 3, SuggestionLexiconTest 2).
- HONOR Magic 5 Pro / PGT-AN10: cài APK mới thành công.
  Lượt cuối cả bộ **OK (62 tests)**, **80.964 giây** (shell-12).
  APK kiểm thử build shell-11, 1 phút 1 giây; chỉ fixture đổi sau build app.
- Kiểm thử bổ sung LearnedWordsStorageTest: **OK (1 test)**, **0.071 giây** (shell-14),
  lưu mã hóa và tạo lại bộ đọc trong thư mục fixture riêng; không sửa từ điển người dùng.
  APK test bổ sung build shell-13, 1 phút 3 giây. Tổng cộng 63 ca riêng biệt đạt
  qua lượt 62 ca + lượt lưu trữ 1 ca, không chạy một lượt gộp 63.
- APK: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk), **11.908.873 byte**.
  SHA-256: `1E585B3E6807CD03CB012012525299E63885CCACEFF7D5B0EA7F669B4319EFD8`.
- aapt dump permissions chỉ có package com.minikey.ime, không có uses-permission.
  Đã gỡ APK test và mở lại Cài đặt trên HONOR.
- Chưa chạy emulator, CI hoặc GitHub Release trong lần cập nhật này.

## Phạm vi đã chạy trên HONOR
| Nhóm | Số ca |
|---|---:|
| ClipboardHistoryTest | 8 |
| ColorPickerTest | 2 |
| EditorSmokeTest | 10 |
| KeyboardRevisionTest | 8 |
| KeyboardTouchSmokeTest | 8 |
| LateAccentTest | 9 |
| LiveImeSmokeTest | 13 |
| RequestedBehaviorTest | 4 |
| LearnedWordsStorageTest (lượt bổ sung) | 1 |

- Space không bù dấu ngược. Backspace xóa Space rồi w sửa đưọc thành được,
  cả editor cục bộ và IME thật trong APK thử riêng.
- Kiểm tra clock giả, hết hạn, lựa chọn/con trỏ, trường mật khẩu và English.
- URL native: gõ https://việt bằng Telex; không học hoặc tự viết hoa trong URL.
- ddc/DDC giữ nguyên trong JVM; Telex tự do và Unicode NFC có ca hồi quy.
- Space hiển thị VI · Telex/EN, ABC có phẩy, ký hiệu rồi Space trở về ABC.
- Gợi ý: tần suất, tiền tố chưa có dấu, không lưu câu/mã số/URL, chạm để thay
  đúng từ đang soạn; có ca riêng cho English, không thay vùng chọn.
- Giữ Xóa nhanh, chạm đa điểm không mất thứ tự, emoji và trackpad đạt.
- Bảng emoji chỉ hiện icon nhóm, tên vẫn có trong contentDescription cho TalkBack.

## Ghi chú
- Có các lượt test đầu thất bại vì fixture còn dựa vào nhãn “dấu cách”,
  số thứ tự hàng trước khi có gợi ý và chưa đợi bảng emoji đổi kích thước.
  Đã sửa fixture, lượt 62 ca cuối đạt.
- Không khẳng định mọi ô URL/WebView hoặc Zalo thực tế đã kiểm thử.
  Chưa đo pin/frame time hoặc chất lượng gợi ý khi dùng lâu dài.
- Chỉ học từ đơn đủ điều kiện, không lưu câu hay lịch sử phím; dữ liệu học được
  mã hóa ở noBackupFilesDir, có công tắc và nút xóa.
- Các phần dưới là lịch sử, không đại diện hành vi Space của bản hiện tại.

---

# Lịch sử: MiniKey 0.2.4-offline — báo cáo kiểm thử
Ngày 06/12/2026, versionCode 6.

## Kết quả 0.2.4
- Build chính + JVM + APK kiểm thử: **BUILD SUCCESSFUL**, 49 giây (shell-174).
  Sau sửa fixture test: build APK kiểm thử thành công, 52 giây (shell-176).
  Sau chỉnh gradient bảng màu cuối cùng: build APK chính + test thành công,
  **1 phút 35 giây** (shell-182). Engine/editor không đổi sau shell-174.
- JVM: **7/7 đạt**, 4 LanguageEngineTest + 3 ClipboardTextTest, không skip/lỗi.
- HONOR Magic 5 Pro / PGT-AN10, Android 16 / MagicOS 10.0:
  cài APK thành công, lượt chạy toàn bộ **OK (43 tests)**, **65.645 giây** (shell-177).
  Sau sửa gradient bảng màu cuối cùng, chạy lại nhóm bị ảnh hưởng ColorPickerTest:
  **OK (2 tests)**, **1.601 giây** (shell-183), có kiểm tra pixel SV thật có màu/bão hòa.
  Không chạy lại toàn bộ 43 ca sau thay đổi gradient riêng này.
- APK: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk),
  **11.819.127 byte** (~11,27 MiB).
- SHA-256: `6792953A95C9AFB786C8E3A53D9E098BEC4D11050B4CF2F42A56D323DFDDC3E7`.
- aapt dump permissions chỉ có package com.minikey.ime, không có uses-permission.
- Đã gỡ APK kiểm thử, giữ MiniKey, bật Tự viết hoa đầu câu và mở màn hình tùy chỉnh trên HONOR.
- [Ảnh Cài đặt trên máy thật](docs/screenshots/honor-settings-024.png), chỉ giao diện MiniKey.
  Không lưu ảnh bảng màu khi có cửa sổ nổi của ứng dụng cá nhân trên màn hình.
- Chưa chạy CI/GitHub Release hoặc emulator cho bản này.

## Ma trận 43 ca trên HONOR
| Nhóm | Số ca | Phạm vi |
|---|---:|---|
| ClipboardHistoryTest | 8 | TTL, ghim, migration, dữ liệu nhạy cảm, icon và preview cố định |
| ColorPickerTest | 2 | RGB/HSV, giữ alpha, xác nhận/Hủy, alpha thực tế khi vẽ và nền luôn kín |
| EditorSmokeTest | 9 | Composing, selection, Enter, xóa grapheme, loại ô nhập và viết hoa đầu câu/đầu dòng |
| KeyboardRevisionTest | 8 | Zalo policy, numpad, Shift, emoji và clipboard |
| KeyboardTouchSmokeTest | 6 | Touch, giữ phím, Shift, Space và layout |
| LiveImeSmokeTest | 10 | Gõ qua IME thực trong APK riêng, native/WebView, lifecycle, Copy/Dán, Telex mới và viết hoa |

## Các thao tác mới đã kiểm tra
- JVM: `w → ư`, `W → Ư`, `ww → w`, `Ww → W`, `thw → thư`,
  `thww → thw`, `uow → ươ`, `tuowng → tương`.
- JVM: `chuyenj → chuyẹn`, thêm `e → chuyện`; Backspace khôi phục `chuyẹn`.
- JVM: `ddaxaaaa → đãaaaa`, giữ dấu ở đầu chuỗi kéo dài; banana và escape cũ vẫn đạt.
- HONOR, native field ở app thử riêng: gõ `Chuyện đãaaaa. Ư`, Enter, gõ `Hi`.
  Kiểm tra viết hoa đầu văn bản, sau dấu chấm + Space và sau newline bằng thao tác phím thật.
- Không bật tự viết hoa cho email, URL, mật khẩu, số hoặc trường nhạy cảm.
  Nếu editor không trả caps mode, chỉ đọc tạm tối đa 64 ký tự sát con trỏ để xác định đầu câu;
  không lưu/log/gửi dữ liệu. Công tắc tắt hoàn toàn phép kiểm tra này.
- Test bảng màu: thay SV trên bảng, màu đổi nhưng callback chưa chạy trước Áp dụng;
  Áp dụng giữ alpha, Hủy không thay màu. Key alpha 0/128/255 cho pixel tương ứng.
- Cài đặt chung chia theo thẻ; chuyển Giao diện tới màn hình bàn phím nhúng,
  chọn màu Nền/Phím/Ánh kính bằng bảng màu + RGB/opacity. Cấu hình lưu trong preferences.
- Vẫn chỉ sửa từ đang composing; không tự quay lại sửa từ đã chốt bằng Space hoặc đổi selection.

## Giới hạn và ghi chú
- Trong quá trình phát triển, test đã tìm ra quy tắc dấu muộn làm sai banana và thiếu viết hoa
  sau newline; cả hai đã sửa, các ca hồi quy giữ lại.
- WebView có một lượt không mở IME sau chạm đầu tiên. Fixture hiện đợi editor/IME
  và thử chạm lại một lần nếu WebView chưa nhận focus; lượt cuối cả bộ đạt.
  Chưa khẳng định mọi WebView hoặc ứng dụng đều có hành vi tương tự.
- Zalo được kiểm tra bằng EditorInfo có package/action tương ứng, chưa chạy thao tác thực trong Zalo.
- Chưa đo frame time, pin hoặc sử dụng lâu dài; chưa thử mọi ngữ cảnh tự viết hoa.
- Không thay quyền hoặc cơ chế clipboard của 0.2.3. Các kết quả cũ dưới đây là lịch sử.

---

# Lịch sử: MiniKey 0.2.3-offline — báo cáo kiểm thử
Ngày 06/12/2026, versionCode 5.

## Kết quả 0.2.3
- Build Android: **BUILD SUCCESSFUL**, 1 phút 3 giây (shell-162):
  assembleDebug + testDebugUnitTest + assembleDebugAndroidTest.
  JDK 17 / Gradle Wrapper 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / compileSdk 35.
- JVM: **6/6 đạt**, không skip/lỗi.
- HONOR Magic 5 Pro / PGT-AN10, Android 16 / MagicOS 10.0:
  APK main + test cài thành công; **OK (39 tests)**, **62.381 giây**
  (shell-163), sau thay đổi cuối cùng chặn lệnh clipboard cũ khi đã đổi chế độ.
- APK: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk),
  **11.805.635 byte** (~11,26 MiB).
- SHA-256: `5C674486B661E73EE57B2D3A05DD60939C8FB7736A88932531F3EB5658A42B95`.
- aapt dump permissions chỉ có package com.minikey.ime, không có uses-permission.
- Chưa chạy CI/GitHub Release và chưa chạy lại emulator cho 0.2.3.
  Kết quả emulator và phiên bản cũ phía dưới là lịch sử.

## Phạm vi xác minh trên HONOR
| Nhóm | Số ca | Phạm vi |
|---|---:|---|
| EditorSmokeTest | 8 | Composing, Telex, selection, loại ô nhập và thao tác editor |
| KeyboardTouchSmokeTest | 6 | Vùng chạm, Shift, giữ phím, Space và layout |
| KeyboardRevisionTest | 8 | Layout, Extend, clipboard, biểu tượng và giao diện |
| LiveImeSmokeTest | 9 | IME thực trong app kiểm thử riêng; Copy từ app khác tự vào lịch sử rồi dán |
| ClipboardHistoryTest | 8 | TTL 2 giờ, ghim, giới hạn, chống nhập lại mục đã xóa, dữ liệu nhạy cảm, migration, preview và icon kính |

- Clipboard tự thu thập văn bản khi Android cho phép MiniKey (IME mặc định) truy cập.
  Mục thường hết hạn sau 2 giờ; tối đa 60 mục gần đây + 20 mục ghim.
  Không thể truy hồi những bản Copy đã xảy ra trước khi theo dõi, khi service bị dừng,
  khi dùng IME khác, máy khóa hoặc ROM chặn. Mục có cờ nhạy cảm bị bỏ qua;
  không hiển thị lịch sử ở ô mật khẩu. Không theo dõi clipboard bằng quyền trợ năng.
- Lưu AES-GCM/Android Keystore; không gửi clipboard hay nội dung gõ lên mạng.
  Kiểm thử app khác dùng chuỗi mẫu và khôi phục clipboard gốc sau test.
- Extend thay nút cài đặt ở chân bàn phím; clipboard đã bỏ khỏi cạnh Space.
  Các nút điều khiển dùng Google Material Symbols Outlined, gồm content_copy.
- Màn hình Giao diện có bàn phím nhúng luôn hiển thị, dùng chung KeyboardUi,
  có gõ thử và cập nhật cấu hình trực tiếp; không tự đổi IME mặc định.
- Liquid Glass mặc định cho cấu hình mới: lớp phím alpha, viền/lens gradient,
  glint theo vị trí ngón tay, nhấn 65 ms/nhả 91 ms.
  Đây là hiệu ứng vẽ trong bàn phím, không làm mờ/chụp nền ứng dụng khác.
- [Ảnh Clipboard trên HONOR, chỉ dữ liệu mẫu](docs/screenshots/honor-clipboard-023.png).
  Không đưa lịch sử clipboard cá nhân vào ảnh bàn giao.
- Chưa xác nhận toàn bộ tổ hợp trong Zalo/WebView hoặc độ mượt bằng đo frame.
  Bộ 39 test không thay thế sử dụng thực tế lâu dài.

## Lệnh build tái lập
```powershell
$env:JAVA_HOME = 'K:\.tools\jdk17\jdk-17.0.21.1+2'
$env:GRADLE_USER_HOME = 'G:\'
& 'K:\gradlew.bat' -p K:\ :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon --console=plain
```
K: là ổ subst tới thư mục dự án; G: là Gradle cache cục bộ.
Trên máy khác có JDK 17 và Android SDK phù hợp, dùng
`./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest`.

---

# Lịch sử: MiniKey 0.2.2-offline — báo cáo kiểm thử
Ngày 06/12/2026, versionCode 4, offline.

## Kết quả cuối
- Build Android: **BUILD SUCCESSFUL**, 35 giây (shell-143):
  assembleDebug + testDebugUnitTest + assembleDebugAndroidTest.
  JDK 17 / Gradle Wrapper 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / compileSdk 35,
  Build Tools 34.0.0, cùng lệnh build ở phần lịch sử bên dưới.
- JVM: **6/6 đạt**, 3 LanguageEngineTest và 3 ClipboardTextTest, không skip/lỗi.
- HONOR Magic 5 Pro / PGT-AN10, Android 16 / MagicOS 10.0:
  APK main + test cài thành công; **OK (30 tests)**, Time: **51.491 giây**
  (shell-144). Đây là lượt chạy sau thay đổi canh icon đáy cuối cùng.
- APK local: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk),
  11.739.328 byte (~11,2 MiB).
- SHA-256: `A174E9D8CBCF1AF9C50F413698D2DA8708B628333A56BCE2D71A070881F4EFB3`.
- aapt dump permissions chỉ có package com.minikey.ime, không có uses-permission.
- Chưa chạy CI/GitHub Release cho 0.2.2; chưa chạy lại emulator đang không phản hồi ADB.
  Các kết quả emulator cũ phía dưới không đại diện cho 0.2.2.

## Ma trận 30 ca trên HONOR
| Nhóm | Số ca | Phạm vi |
|---|---:|---|
| EditorSmokeTest | 8 | Telex/composing/selection, English, Space đôi, Unicode delete, password/email/URL trực tiếp, action, số/phone |
| KeyboardTouchSmokeTest | 6 | Mép ô chạm, Xóa lặp/dừng, cancel, Space trackpad, giữ chữ chọn biến thể, giữ 0 trong ô nhạy cảm chỉ nhập # |
| KeyboardRevisionTest | 8 | Zalo action/newline, numpad 4 cột, clipboard nhạy cảm, Shift fill, store mã hóa/lưu/giới hạn/xóa; catalog/font; clipboard riêng/địa cầu/khoảng nâng/màu; chiều cao ABC/123 tách khỏi numpad |
| LiveImeSmokeTest | 8 | IME thật vào APK editor riêng: native + WebView, email/Search, rotation, Shift/Caps/pages/language, số/phone/giữ 0, emoji/trackpad, Clipboard→ABC không tự đọc clipboard |

Kiểm tra emoji tải đủ **3.944 mục, 9 nhóm, không trùng**, Paint.hasGlyph đạt cho
toàn bộ 3.944 chuỗi với font Google Noto trên HONOR. Có mẫu cờ, ZWJ gia đình,
tông da và emoji mới. Đây là kiểm tra font + thao tác chọn một số emoji, không phải
đánh giá bằng mắt từng glyph hay thử mọi chuỗi xóa trên mọi phiên bản Android.

Kiểm thử màu/chiều cao dùng preferences fixture riêng, không xóa cấu hình hoặc
clipboard người dùng. Lịch sử clipboard vẫn chỉ lưu chủ động; không có quyền mạng/SMS/mail.

## Kiểm tra bằng mắt
Đã xem ảnh chụp trực tiếp:
- [Liquid Glass và nút Clipboard/địa cầu](docs/screenshots/honor-glass-022.png)
- [Emoji Google theo nhóm](docs/screenshots/honor-emoji-022.png)
- [Numpad 4 cột và hàng icon đáy](docs/screenshots/honor-numpad-022.png)
- [Tùy chọn màu và kiểu phím](docs/screenshots/honor-settings-022.png)

Giữ nguyên lựa chọn màu/kiểu hiện có của người dùng khi kết thúc. MiniKey vẫn là
IME mặc định như trước lượt thử. Đã khôi phục khóa xoay dọc, gỡ APK kiểm thử,
mở SettingsActivity và dọn ảnh/XML debug tạm trên điện thoại.

## Các lượt chưa đạt và cách xử lý
- Lượt đầu có 7 ca không thấy editor khi màn hình tắt. Fixture kiểm thử nay giữ sáng,
  harness đánh thức và kiểm tra khóa màn hình. Không thêm wake lock/keep-screen-on vào IME.
- Sửa chuỗi mẫu clipboard vô tình dùng dấu Telex f khi kỳ vọng chữ English nguyên văn.
- Các lượt 28/30 và 29/30 bị thao tác ngay lúc đổi chiều cao bảng; harness chờ surface
  ổn định ở bước mở Clipboard/quay ABC/đổi trang. Lượt cuối 30/30 đạt.
- Rà lại UI đã sửa việc trang 123 mười cột bị nhận nhầm là numpad, nên trang 123/ABC
  giữ chiều cao chữ; chỉ numpad 4 cột dùng chiều cao số. Có assertion hồi quy cho hai chiều cao.
- Chỉnh nét icon clipboard theo đơn vị canvas và tắt baseline alignment của hàng icon đáy;
  build và 30 test cuối chạy sau các sửa này.

## Giới hạn
- Liquid Glass là gradient, viền sáng và chiều sâu vẽ trong MiniKey, không blur xuyên ứng dụng
  hay hiệu ứng hệ thống MagicOS. Chưa benchmark FPS, độ trễ hay bộ nhớ dài hạn.
- 65 ms nhấn / 91 ms nhả là giảm 35% so với mốc thiết kế 100/140 ms. Không đo thời gian
  ripple hệ thống cũ, nên không khẳng định mọi máy nhanh hơn đúng 35%.
- Emoji nhập là Unicode; hình ở ứng dụng nhận do ứng dụng/nền tảng quyết định.
  Font/corpus pin và giấy phép Noto OFL + Unicode nằm trong assets/licenses.
- Chưa kiểm tra API 26 thực tế, đầy đủ TalkBack/điều hướng ba nút, mọi tông da/ZWJ khi xóa.
- Chưa thử chat Zalo thật, chỉ editor mô phỏng package/action, native và WebView riêng.
- Chưa kiểm tra mọi tổ hợp màu, reboot thiết bị, hoặc long-press bằng mọi loại thiết bị trỏ.
- Trang số giữ đủ 7–9 dù mẫu người dùng thiếu hàng đó. Ô chỉ nhận số có thể từ chối
  *, # hoặc phép tính theo filter của ứng dụng.

---

# Lịch sử: MiniKey 0.2.1-offline — báo cáo kiểm thử
Ngày 06/12/2026; versionCode 3.

## Lượt kiểm thử 0.2.1
- Build Android cuối thành công trong 53 giây: assembleDebug, testDebugUnitTest,
  assembleDebugAndroidTest, cùng lệnh JDK 17/Wrapper bên dưới.
- JVM: 6/6 test đạt (3 LanguageEngineTest, 3 ClipboardTextTest).
- HONOR PGT-AN10 / Android 16: APK main và test cài thành công; instrumentation
  **OK (26 tests)**, Time: 32.825 giây.
- Gồm 20 ca hồi quy bên dưới và 6 KeyboardRevisionTest:
  chính sách Zalo Send→newline nhưng không đổi Search/app khác; InputConnection thực
  chèn newline không gọi Send; numpad mật khẩu đúng bốn hàng; nền Shift trắng toàn mặt;
  panel clipboard nhạy cảm ẩn lịch sử/Lưu; Keystore mã hóa, mở lại store, khử trùng lặp,
  giới hạn 20 mục, xóa một/xóa hết. Store kiểm thử dùng preference/key riêng,
  không xóa bộ nhớ clipboard người dùng.
- aapt dump permissions của APK cuối không có uses-permission.
- SHA-256 APK local:
  `D25E323C827214A230608D6B5D91C2B9E3E06011859EEE6E399E44DF0A6AC92D`.
- Đã xem trực tiếp ảnh HONOR:
  [layout](docs/screenshots/honor-layout-021.png),
  [Shift bật](docs/screenshots/honor-shift-021.png),
  [numpad mật khẩu](docs/screenshots/honor-numpad-021.png).
- Đã gỡ APK kiểm thử, giữ MiniKey và mở cài đặt. Giữ MiniKey làm IME mặc định
  vì đó là trạng thái máy trước lượt kiểm thử này; khóa xoay dọc được khôi phục.
- Chưa chạy lại emulator với 0.2.1: ADB shell emulator không phản hồi.
  Kết quả 18/20 của 0.2.0 bên dưới không được chuyển thành pass cho 0.2.1.
- Chưa thử Zalo thật; kiểm thử package/action và editor native không thay thế kiểm thử
  trên bản Zalo đang dùng. Ứng dụng có thể lọc newline riêng.
- Chưa kiểm thử lấy/dán clipboard xuyên ứng dụng bằng clipboard cá nhân trên HONOR;
  đã thử code extraction, store và panel bằng dữ liệu fixture. Không đọc clipboard cá nhân
  để tạo ảnh báo cáo. Chưa tích hợp Autofill/SMS Retriever, không tự đọc mail/SMS.
- Chưa đo latency dài hạn hay kiểm tra mọi thiết bị; các giới hạn lịch sử bên dưới còn áp dụng.

## Phát hành
Repo công khai: https://github.com/tokhoi/MiniKey_V1
Tag dự kiến: v0.2.1-offline. Workflow tag build APK rồi tạo Release cùng SHA256SUMS.txt.
Trạng thái CI/release được kiểm tra riêng sau push, không suy ra từ build local.
APK CI dùng khóa debug của runner, khác APK local trên HONOR; không cài đè nếu chữ ký khác.
Local APK vẫn ở app/build/outputs/apk/debug/app-debug.apk.

---

# Lịch sử: MiniKey 0.2.0-offline — báo cáo kiểm thử
Ngày: 06/12/2026. applicationId: com.minikey.ime, versionCode: 2.

## Build và APK
Build Android thực bằng JDK 17.0.21, Gradle Wrapper 8.9, AGP 8.7.3,
Kotlin 2.0.21, compileSdk 35, Build Tools 34.0.0.
Lệnh đã chạy thành công:
```powershell
$env:JAVA_HOME = 'K:\.tools\jdk17\jdk-17.0.21.1+2'
$env:GRADLE_USER_HOME = 'G:\'
& 'K:\gradlew.bat' -p K:\ :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest '-Pkotlin.compiler.execution.strategy=in-process' --max-workers=2 --no-daemon --console=plain
```
K: ánh xạ workspace, G: ánh xạ Gradle cache, S: ánh xạ Android SDK để tránh
lỗi Unicode trên máy Windows này. Đây là thiết lập cục bộ, không phải yêu cầu của app.
Trên máy có đường dẫn bình thường dùng ./gradlew với JAVA_HOME là JDK 17.

- Kết quả cuối: BUILD SUCCESSFUL (47 giây), tạo APK main và APK kiểm thử.
- Kiểm thử bổ sung LearnedWordsStorageTest: **OK (1 test)**, **0.071 giây** (shell-14),
  lưu mã hóa và tạo lại bộ đọc trong thư mục fixture riêng; không sửa từ điển người dùng.
  APK test bổ sung build shell-13, 1 phút 3 giây. Tổng cộng 63 ca riêng biệt đạt
  qua lượt 62 ca + lượt lưu trữ 1 ca, không chạy một lượt gộp 63.
- APK: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk), **11.908.873 byte**.
  SHA-256: `1E585B3E6807CD03CB012012525299E63885CCACEFF7D5B0EA7F669B4319EFD8`.
- aapt dump permissions chỉ có package com.minikey.ime, không có uses-permission.
  Đã gỡ APK test và mở lại Cài đặt trên HONOR.
- SHA-256: `F5690AAE02725E407593F286B5AEAA8FDE7BD8E42D13702540DE395222E3EB54`.
- aapt dump permissions của APK cuối chỉ trả package; không có uses-permission,
  bao gồm INTERNET và RECORD_AUDIO.
- git diff --check: không lỗi whitespace; có cảnh báo Git chuyển LF sang CRLF.
- Workflow đã đổi setup-android@v4 và dùng wrapper; chưa chạy GitHub Actions,
  chưa có artifact CI hoặc bằng chứng CI xanh.
- CLI build thành công; lần Gradle sync trong IDE vẫn báo lỗi không kèm chi tiết.
  Không coi build CLI là bằng chứng IDE sync thành công. Gradle JDK phải là 17.

## Kết quả trên thiết bị
| Môi trường | Kết quả |
|---|---|
| JVM LanguageEngineTest | 3 test đạt, gồm bảng 30 ví dụ Telex, hoàn tác phím và các guard |
| HONOR PGT-AN10 / Magic 5 Pro, Android 16 | 20/20 instrumentation đạt, Time: 36.865 giây |
| Emulator Medium Phone API 37 / Android 17 | 18/20 đạt, Time: 345.819 giây. Emoji/trackpad: Missing IME key; Shift/Caps: Missing/failed key B. Chưa xác định hết nguyên nhân, chưa nghiệm thu hai ca trên emulator. |

MagicOS 10 là thông tin chủ máy cung cấp; Android 16 đọc trực tiếp từ thiết bị.
Đã cài APK cuối lên HONOR qua ADB WLAN. Sau test đã khôi phục Laban Key làm IME
mặc định, khóa xoay dọc như trước, gỡ riêng APK fixture kiểm thử và giữ MiniKey.
App không tự chọn IME mặc định trong luồng sử dụng.

## Ma trận tự động (20 test trên HONOR)
| Nhóm | Số ca | Phạm vi |
|---|---:|---|
| EditorSmokeTest | 8 | Telex composing/commit/backspace; English; selection; password/email/URL trực tiếp; no-personalized-learning; Space đôi; xóa family/skin-tone/flag/heart/combining Unicode; numeric/phone; action |
| KeyboardTouchSmokeTest | 5 | Chạm mép vùng phím; giữ Xóa rồi nhả dừng; cancel dừng/không commit; giữ Space rê không nhập Space; chọn biến thể nhấn giữ |
| LiveImeSmokeTest | 7 | IME thật gõ trong APK editor riêng: native Telex/newline; WebView Telex; email/Search; xoay rồi gõ từ tiếp; Shift/Caps/123/trang ký hiệu/ngôn ngữ; số signed decimal/phone/Done; emoji/trackpad không nhân đôi |

Các fixture chỉ dùng nội dung kiểm thử; không mở chat hay đọc nội dung riêng của người dùng.
Kiểm thử live yêu cầu bật và chọn MiniKey trước:
```sh
adb -s SERIAL shell ime enable com.minikey.ime/.AndroidImeService
adb -s SERIAL shell ime set com.minikey.ime/.AndroidImeService
adb -s SERIAL shell am instrument -w -r com.minikey.ime.test/androidx.test.runner.AndroidJUnitRunner
```
Sau test cần chọn lại bàn phím trước đó và gỡ com.minikey.ime.test nếu không còn dùng.
Dùng JUnit4, AndroidX runner và UI Automator; không thêm DI/database/framework mock
vì engine thuần Kotlin và editor fixture thật đã đủ cho phạm vi này.

## Kiểm tra icon
Đã nhìn ảnh chụp trực tiếp HONOR: phím mở emoji hiển thị đúng nét viền Google Material
Symbols Outlined mood, thay emoji màu trước đó. Font subset 1.964 byte đóng gói trong
res/font; không tải font qua mạng lúc chạy. Nhãn accessibility và chức năng emoji giữ nguyên.
Ảnh: [honor-mood.png](docs/screenshots/honor-mood.png).
Giấy phép và nguồn: app/src/main/assets/licenses/.

## Các lượt lỗi và sửa
Các lượt đầu phát hiện fixture APK riêng thiếu Kotlin runtime; đã chuyển fixture sang
Java platform-only. Sửa expectation Aa chạy nhầm chế độ Telex (aa hợp lệ thành â).
Sửa harness chờ IME, gửi DOWN/UP và kiểm tra giữ Xóa theo sự kiện thực thay vì thời gian
cứng. UI dùng eventTime để phân biệt tap/hold và nhận diện nhấn đôi khi emulator chậm.
Không đánh dấu các lượt lỗi là pass. Một lượt emulator sau cùng 13/20 đạt, 7 ca live
dừng ở precondition vì Gboard đang được chọn; đã chọn lại MiniKey và chạy lại.

## Chưa nghiệm thu
- Chưa thử Telegram/Zalo/Messenger/WhatsApp hoặc mọi editor bên thứ ba; APK editor
  riêng có native và WebView giúp kiểm tra liên ứng dụng nhưng không thay thế các app đó.
- Chưa kiểm tra minSdk 26, mọi OEM, chế độ điều hướng ba nút và toàn bộ thao tác TalkBack.
- Chưa benchmark độ trễ/CPU, gõ lâu nhiều giờ, hoặc chứng minh không lỗi trên mọi editor.
- Chưa thử toàn bộ âm tiết tiếng Việt, selection trong mọi WebView, hay rotation đúng giữa
  một từ đang composing. Quy tắc Telex MVP được mô tả trong README, không autocorrect.
- Chưa kiểm tra thủ công persistence sau reboot, theme/chiều cao/rung trên mọi thiết bị.
- Sticker và AI thuộc prototype cũ, bị loại khỏi APK offline theo phạm vi mới;
  không tuyên bố đã kiểm thử các chức năng đó trong bản này.
