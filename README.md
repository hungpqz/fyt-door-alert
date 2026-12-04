# DoorAlert · FYT UIS7862 · Raise · Ford Fiesta 2014

App Android cho head unit FYT (chip UIS7862, hộp CAN Raise) trên Ford Fiesta 2014:

- **Cảnh báo cửa:** cửa, cốp hoặc capo mở thì hiện dải đỏ có hình xe ở 25% trên màn hình (đè lên
  mọi app, không chặn bản đồ/camera) và bíp lặp tới khi đóng hết. Xe chạy trên 5 km/h thì bíp dồn.
  Có nút "Tắt tiếng 60 giây".
- **Cửa & hiệu chỉnh:** xem trạng thái từng cửa theo thời gian thực, sửa mã, "Học" mã bằng cách mở cửa.
- **Wizard 3/3:** dò lại toàn bộ mã cửa nếu mặc định sai.
- **Debug CAN:** xem mọi dữ liệu `com.syu.ms` gửi ra (module 0–17), đặt tên, gán cho cửa, ghi log, xuất zip.
- **Chẩn đoán phần cứng:** RAM/bộ nhớ, nhiệt CPU, USB/thẻ nhớ, WiFi, GPS, 4G, Bluetooth, micro,
  loa trái/phải, cảm ứng, màn hình, phím, điện áp, camera lùi, đèn nền, radio.

App **chỉ đọc**: không bao giờ gửi lệnh xuống CAN. Đặc tả: [SPEC.md](SPEC.md). Luật cho Claude Code: [CLAUDE.md](CLAUDE.md).

## Cài nhanh (không cần build)

Mỗi lần đẩy code lên `main`, GitHub Actions tự build và đăng APK ở
**Releases → [latest](../../releases/tag/latest)** (file `DoorAlert-debug.apk`).

```bash
adb install -r DoorAlert-debug.apk
adb shell appops set com.fytcan.dooralert SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +com.fytcan.dooralert
```
Không có adb: chép APK vào USB, cắm vào máy, mở bằng trình quản lý file để cài; quyền overlay cấp bằng
nút trong app. APK ký bằng khóa debug cố định trong repo, nên bản mới cài đè lên bản cũ được, không mất cấu hình.

## Hiệu chỉnh trên xe (một lần, khoảng 5 phút)

Mã cửa mặc định lấy từ chính app gốc của FYT (`com.syu.canbus`) cho loại CAN "RZC/Raise Fiesta":
module 7, capo = 0, cửa lái = 1, phụ = 2, sau trái = 3, sau phải = 4, cốp = 5, mở khi giá trị khác 0.

1. Bật khóa điện (ACC/ON). Mở app: dòng **com.syu.ms** phải là "đã kết nối".
2. Vào **Cửa & hiệu chỉnh**. Mở rồi đóng từng cửa: dòng tương ứng phải chuyển **MỞ** rồi **ĐÓNG**.
3. Cửa nào không đổi (hoặc đổi nhầm dòng): bấm **Học** ở dòng đó, giữ cửa đóng 3 giây, rồi mở cửa.
   App bắt mã vừa đổi, bạn bấm "Lưu mã này". Capo có thể không được hộp Raise báo: khi đó bấm "Bỏ theo dõi".
4. Xong thì bấm **Đã kiểm xong trên xe**. Bấm **Thử cảnh báo** ở trang chính để nghe thử âm lượng.
5. Nếu nhiều cửa sai: dùng **Wizard dò cửa 3/3**, hoặc **Debug CAN** (mở cửa, xem mã đỏ, bấm vào nó → gán cho cửa).

Ở màn **Cửa**, mục "Tín hiệu khác": tốc độ mặc định `7:113` (theo app gốc), điện áp và số lùi tự khai báo
sau khi tìm bằng Debug. Hồ sơ lưu ở `Android/data/com.fytcan.dooralert/files/door_profile.json`.

## An toàn khi kết nối com.syu.ms

App kết nối ngay lần cài đầu, nhưng trước khi đăng ký bất kỳ mã nào, nó kiểm:

1. Service `com.syu.ms/app.ToolkitService` có tồn tại (không phải máy FYT thì dừng).
2. Tên interface của toolkit và của từng module đúng là `com.syu.ipc.IRemoteToolkit` / `IRemoteModule`.
   Sai là dừng hẳn, không gọi gì thêm.
3. Chỉ dùng ba hàm mà app gốc `com.syu.canbus` cũng dùng: `getRemoteModule`, `register`, `unregister`.
   Số của hàm `cmd` (ghi lệnh) không có trong code.

Số thứ tự các hàm khớp giữa ba nguồn độc lập (FYTCanbusMonitor, FYT-Launcher-Mod, Dashwheel #181),
xem `SyuIpcSpec.kt`. Muốn chắc tuyệt đối, đối chiếu theo [docs/device/README.md](docs/device/README.md).
Có thể tắt kết nối thật ở trang chính (mục Nâng cao: phát lại log).

## Giữ app sống khi xe tắt máy

- Service tự chạy khi bật máy, khi cập nhật app, và kiểm lại kết nối mỗi khi màn hình sáng.
- FYT ngủ sâu khi tắt khóa và có thể kill app không nằm trong danh sách của hãng. Nếu sau khi bật lại xe
  mà thông báo "DoorAlert đang chạy" biến mất: thêm app vào danh sách khởi động của
  [FET (Fyt Extra Tool)](https://xdaforums.com/t/fet-fyt-extra-tool.4653315/).

## Build từ mã nguồn
```bash
./gradlew :core:test          # test logic thuần, không cần Android SDK
./gradlew assembleDebug       # cần Android SDK (Android Studio tự tạo local.properties)
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s DoorAlert:* SyuBridge:*
```

## Kết nối ADB với head unit
1. Cài đặt → Giới thiệu → bấm 7 lần vào số bản dựng (FYT có thể hỏi mật khẩu; cộng đồng hay dùng `7890`, chưa xác minh).
2. Bật Gỡ lỗi USB. Android 11+: bật Gỡ lỗi không dây, rồi `adb pair <ip>:<cổng>` và `adb connect <ip>:<cổng>`.
3. Android 10: cần cáp USB OTG/host, hoặc cài APK từ USB như ở trên.

## Giai đoạn
| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 1 | Debug CAN, dò mã | Có trong app |
| 2 | Cảnh báo cửa (overlay, âm báo, tự chạy) | Có trong app, cần hiệu chỉnh 1 lần trên xe |
| 3 | Chẩn đoán phần cứng | Có trong app |
| 4 | Dashboard phụ (tốc độ, vòng tua, điện áp…) | Chưa làm: dùng mã đã đặt tên trong `labels.json` |

## Cấu trúc
```
core/   Kotlin thuần + unit test: AlertStateMachine, DoorSignal/ValueSignal, Defaults,
        DoorDiscovery (3/3), QuickLearn (Học nhanh), CanCsv
app/    bridge/ (SyuIpcSpec, ReadOnlySyuModule, SyuBridge, FakeSyuSource)
        alert/  (DoorAlertService, OverlayController, CarTopView, Beeper, BootReceiver)
        profile/ debug/ diag/ ui/
docs/device/   ghi chú đối chiếu máy, AIDL cộng đồng (tham khảo), codes.md
```
