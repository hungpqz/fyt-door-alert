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

- **Đọc tin nhắn:** nhận tin Zalo, Messenger, SMS… từ app "Zalo qua xe" trên điện thoại và đọc bằng giọng Việt,
  app đang phát nhạc tự im trong lúc đọc. Cài đặt → Đọc tin nhắn.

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

## Bảng tín hiệu nổi và ghi log theo checklist (0.3.0)

- **Bảng tín hiệu nổi** (Trang chủ → bật "Bảng tín hiệu nổi"): hiện đè lên mọi app, kéo bằng thanh
  tiêu đề. Có điện áp (0:114 × 0,1), số lùi (0:12), đèn, tốc độ (7:113), vòng tua (7:114), 6 cửa,
  phím vô lăng vừa bấm, thân xe 0x24, cảm biến lùi, đồng hồ xe (giải mã khung Raise 7:1019) và các
  mã khác vừa đổi. Dòng vừa đổi trong 2 giây tô vàng, có dấu ●. Dòng nào sai là thấy ngay.
- **Ghi log theo checklist** (Trang chủ → "Ghi log theo checklist hành động"): bấm Bắt đầu, làm
  đúng từng bước (19 bước: ngồi yên, từng cửa, phanh tay, dây an toàn, đèn, xi nhan, phím vô lăng,
  phanh, nổ máy, tăng ga, xoay vô lăng, số lùi, chạy chậm, tắt máy), bấm Tiếp sau mỗi bước, cuối
  cùng bấm Dừng. Nút Tiếp/Bỏ qua/Dừng có cả trên bảng nổi.
- Kết quả trong `canlog/`: `can_*.csv` có mốc "BƯỚC n BẮT ĐẦU/KẾT THÚC" và cột note giải mã sẵn
  (vd "Phím 84 nhấn", "Cửa lái MỞ", "Điện áp 12.0 V"), cùng `steps_*.json` và `steps_*.txt` tóm tắt
  mã nào đổi trong bước nào (đã trừ mã tự nhảy lúc ngồi yên). "Xuất zip ra Download" để gửi đi.

## Gán phím xe (0.4.0)

Trang chủ → "Gán phím xe". Bấm một phím trên xe (vô lăng, bàn phím số, nút táp lô); app bắt mã
từ khung 0x20 của hộp Raise rồi cho chọn chức năng: phát/dừng, bài tiếp/trước, âm lượng, về màn
chính, mở app bất kỳ, trợ lý giọng nói, tắt tiếng cảnh báo cửa, bật/tắt bảng tín hiệu. Lưu ở
`keymap.json`. Phím đã gán chạy nền (MonitorService), kể cả khi đóng app. Chỉ đọc mã phím, không
gửi gì xuống CAN. Phím 1/2/5 máy đã tự xử lý, không nên gán trùng.

## Điện áp ắc quy trên thanh trạng thái (0.4.1)

Trang chủ → "Hiển thị thử & ghi log": bật "Điện áp ắc quy thành biểu tượng" (biểu tượng thông
báo vẽ chữ số, vd 12.5) và/hoặc "Chữ điện áp đè lên thanh trạng thái" (chọn Trái/Giữa/Phải; đỏ
< 11,8 V, vàng < 12,2 V, xanh khi máy nổ). App thường không thêm được biểu tượng hệ thống như
wifi, nên đây là hai cách thay thế.

## Đọc cảnh báo bằng giọng tiếng Việt (0.6.1)

Trang chủ → Cảnh báo → "Đọc cảnh báo bằng giọng tiếng Việt": nói "Cửa tài đang mở", "Cửa tài và
cốp đang mở"… khi có cửa mới mở, nhắc lại 20 giây/lần, vẫn bíp kèm. Dùng bộ đọc TTS của Android
trên cùng luồng âm với tiếng bíp. Thiếu giọng Việt thì bấm "Cài giọng tiếng Việt" (Google TTS →
tải tiếng Việt).

## Âm báo không kêu?

Từ 0.3.1 tiếng bíp phát bằng AudioTrack trên luồng chọn được (Trang chủ → Cảnh báo). Mặc định là
luồng Nhạc, vì luồng Báo thức (bản 0.3.0) không kêu trên FYT. Nếu vẫn im: đổi luồng, xem dòng
"Âm lượng luồng" (0 = tắt), bấm "Tăng âm lượng luồng này", rồi "Thử âm báo".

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

## OBD2 qua ELM327 + widget màn hình chính (0.6.0)

Trang chủ → "OBD2". Cắm bộ ELM327 (Bluetooth thường hoặc BLE), bật khóa ON, bấm "Tìm bộ OBD":
app liệt kê bộ đã ghép đôi + quét Bluetooth/BLE, đưa tên giống OBD lên đầu; chọn là tự ghép đôi
(PIN 1234, máy hỏi thì nhập 1234/0000), lưu lại và tự nối lại mỗi lần nổ máy. Đọc mode 01: tốc độ,
vòng tua, nước làm mát, tải, bướm ga, điện áp ECU, nhiên liệu, nhiệt khí nạp, MAP, MAF… (chỉ
thông số xe hỗ trợ). Widget "DoorAlert: thông số xe" (6 ô + cửa) thêm từ danh sách widget của launcher.

## Tự cập nhật (0.5.0)

Mỗi lần push main, CI đăng APK + `version.json` lên repo công khai
`hungpqz/fyt-door-alert-releases` (release "latest"), dùng secret `RELEASES_TOKEN` (token
fine-grained chỉ có Contents: Read and write trên repo đó). App kiểm khi mở và 6 giờ/lần, có bản
mới thì báo; bấm "Cập nhật ngay" → app tải, kiểm đúng gói, mở trình cài Android (bấm Cập nhật một
lần; lần đầu phải cho phép DoorAlert cài app). versionCode = 1000 + số lần chạy CI.

## Giữ app sống khi xe tắt máy (0.4.2)

App tự bật lại (không cần root) khi:
- máy khởi động lạnh hoặc khởi động nhanh (BOOT_COMPLETED, LOCKED_BOOT_COMPLETED, QUICKBOOT_POWERON),
- cập nhật app, màn hình sáng lại (khi app còn sống),
- nhận tín hiệu ACC/thức dậy mà máy FYT có thể gửi (tên tín hiệu chưa xác minh trên máy này),
- job canh chừng 15 phút/lần (giữ qua khởi động lại).

Mỗi lần bật lại được ghi ở Trang chủ → "Chạy cùng màn" (file `start_log.txt`, có trong Xuất zip).
Nếu tắt xe mở lại mà nhật ký không có dòng mới: máy FYT đã **buộc dừng** app khi ngủ, Android chặn
mọi tín hiệu tới app cho tới khi mở app bằng tay. Khi đó vào Cài đặt máy → Ứng dụng → DoorAlert và
bật tự khởi động/chạy nền nếu firmware có, hoặc thêm app vào danh sách khởi động cùng máy của firmware.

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
