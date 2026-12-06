# MiniKey 0.2.0-offline — báo cáo kiểm thử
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
- APK: [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk).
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
