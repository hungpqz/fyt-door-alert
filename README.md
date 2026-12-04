# DoorAlert · FYT UIS7862 · Raise · Ford Fiesta 2014

App Android chạy trên head unit FYT (chip UIS7862) để:
1. **Debug CAN**: xem mọi dữ liệu `com.syu.ms` gửi ra, dò mã cửa.
2. **Cảnh báo cửa**: overlay đỏ + bíp lặp khi cửa/cốp/capo mở, cho tới khi đóng hết.
3. **Chẩn đoán phần cứng**: micro, loa, GPS, WiFi, cảm ứng…

App **chỉ đọc**: không bao giờ gửi lệnh xuống CAN. Đặc tả đầy đủ ở [SPEC.md](SPEC.md),
luật cho Claude Code ở [CLAUDE.md](CLAUDE.md).

> Đây là **khung dự án**. Logic lõi (máy trạng thái cảnh báo, giải mã hồ sơ cửa, thuật toán
> dò 3/3, log CSV) đã có và có test. Kết nối `com.syu.ms` đã viết nhưng **cố ý chưa chạy**
> cho tới khi bạn điền thông số lấy từ chính máy (GĐ0). Wizard và phần lớn bài chẩn đoán
> còn là TODO.

## Yêu cầu trên máy tính
- Android Studio (Ladybug trở lên) hoặc JDK 17+ và Android SDK (platform 35).
- `adb` (Android platform-tools), `jadx` (để đọc `com.syu.ms.apk`).
- Claude Code (tùy chọn) để làm tiếp các giai đoạn.

## Build
```bash
git clone <repo này>
cd fyt-door-alert
./gradlew :core:test          # test logic thuần, không cần Android SDK
./gradlew assembleDebug       # cần Android SDK (Android Studio tự tạo local.properties)
```
Nếu chạy bằng dòng lệnh mà chưa có `local.properties`, tạo file với dòng
`sdk.dir=/đường/dẫn/tới/Android/sdk`.

## Kết nối ADB với head unit
1. Cài đặt → Giới thiệu → bấm 7 lần vào số bản dựng (FYT có thể hỏi mật khẩu; cộng đồng hay dùng `7890`, chưa xác minh).
2. Bật Gỡ lỗi USB. Android 11+: bật Gỡ lỗi không dây, rồi `adb pair <ip>:<cổng>` và `adb connect <ip>:<cổng>` (máy tính và head unit cùng WiFi).
3. Android 10: cần cáp USB OTG/host, hoặc chép APK qua USB và cài bằng trình quản lý file.

## Cài và cấp quyền
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell appops set com.fytcan.dooralert SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +com.fytcan.dooralert
adb shell pm grant com.fytcan.dooralert android.permission.RECORD_AUDIO
adb shell pm grant com.fytcan.dooralert android.permission.ACCESS_FINE_LOCATION
adb logcat -s DoorAlert:* SyuBridge:*
```

## Lộ trình

### GĐ0 · Khảo sát máy (bắt buộc trước mọi thứ)
`SyuIpcSpec.kt` đã điền sẵn thông số lấy từ
[FYTCanbusMonitor](https://github.com/AxesOfEvil/FYTCanbusMonitor) (dịch ngược `com.syu.ms` trên UIS7862).
Việc còn lại là xác nhận trên máy bạn theo [docs/device/README.md](docs/device/README.md)
(`dumpsys` + grep kết quả jadx, khoảng 5 phút), rồi đổi `VERIFIED_ON_DEVICE = true`.
Trước đó app hiện "chưa đối chiếu với máy" và không kết nối, để không gọi nhầm hàm ghi lệnh.

Câu giao cho Claude Code: *"Đọc CLAUDE.md và docs/device/. Đối chiếu kết quả jadx/dumpsys
với SyuIpcSpec.kt; nếu khớp thì bật VERIFIED_ON_DEVICE, nếu khác thì sửa số."*

### GĐ1 · Debug CAN để dò mã cửa
Mở app → **GĐ1 · Debug CAN**. App nghe module 0–17 × mã 0–2047, hiện giá trị dạng
thập phân/hex/nhị phân, tô đỏ mã vừa đổi, ghi log CSV vào
`Android/data/com.fytcan.dooralert/files/canlog/`. Mở/đóng từng cửa và xem mã nào đổi.
Kéo log về: `adb pull /sdcard/Android/data/com.fytcan.dooralert/files/canlog/`.
Ghi mã tìm được vào [docs/device/codes.md](docs/device/codes.md). Nên xem trước `7:1004`
(hộp CAN có báo cửa không), `7:1011` (popup cửa gốc đang hiện) và `7:1031` (tốc độ), xem SPEC.md.

Còn làm: lọc theo module, đặt tên mã (labels.json), nút Xuất.
Thử trên xe: bind được `com.syu.ms`, thấy dữ liệu chạy khi mở cửa.

### GĐ2 · Cảnh báo cửa
Wizard dò 3/3 tạo `door_profile.json` (định dạng trong SPEC.md); trong lúc chưa có
Wizard có thể viết tay file này vào `Android/data/com.fytcan.dooralert/files/`.
`DoorAlertService` (foreground) đọc hồ sơ, chỉ nghe các mã đó, chạy `AlertStateMachine`,
hiện overlay đỏ ở 25% trên màn hình và bíp mỗi 2 giây; nút "Tắt tiếng 60 giây".
Tự chạy khi bật máy (`BootReceiver`).

Còn làm: màn Wizard, hình xe trong overlay, bíp dồn khi xe chạy, sống sót sau khi FYT ngủ.
Thử trên xe: theo danh sách trong SPEC.md, mục "Kiểm thử".

### GĐ3 · Chẩn đoán phần cứng
Màn **GĐ3 · Chẩn đoán**: đã có bài RAM/bộ nhớ và nhiệt độ CPU; các bài khác đang SKIP.
Làm các bài dùng API Android chuẩn trước, bài qua `com.syu.ms` sau khi đã dò mã ở GĐ1.

## Chạy không cần xe
Đặt `Graph.useFake = true` và chép một log CSV từ màn Debug thành
`Android/data/com.fytcan.dooralert/files/replay.csv`: app phát lại log thay cho `com.syu.ms`
(chạy được trên emulator).

## Cấu trúc
```
core/   Kotlin thuần + unit test (AlertStateMachine, DoorSignal, DoorDiscovery, CanCsv)
app/    Android: bridge/ alert/ debug/ profile/ diag/ ui/
docs/device/   thông tin máy, AIDL cộng đồng (tham khảo), codes.md
SPEC.md        đặc tả
CLAUDE.md      luật cho Claude Code
```
