# DoorAlert cho FYT UIS7862 (Raise, Ford Fiesta 2014)

Đặc tả đầy đủ: SPEC.md. Đọc nó trước khi làm bất kỳ giai đoạn nào.
Người dùng viết tiếng Việt: trả lời và viết chú thích bằng tiếng Việt.

## Mục tiêu
Cảnh báo cửa/cốp/capo mở bằng overlay + âm báo lặp cho tới khi đóng.
Có màn Debug CAN và màn chẩn đoán phần cứng.

## Luật bắt buộc
- CHỈ ĐỌC. Không bao giờ gọi IRemoteModule.cmd, không ghi vào cổng serial.
  Mọi truy cập com.syu.ms đi qua ReadOnlySyuModule. Không thêm hàm gửi lệnh vào CanSource.
- Không viết cứng mã cửa. Mã lấy từ door_profile.json do wizard tạo.
- Số transaction/DESCRIPTOR/action chỉ nằm trong SyuIpcSpec.kt. Giá trị đã điền sẵn theo
  FYTCanbusMonitor; chỉ đổi VERIFIED_ON_DEVICE = true sau khi đối chiếu với jadx/dumpsys của
  máy thật (docs/device/README.md). Không khai báo số của cmd. Nếu dùng AIDL thì không đổi thứ tự hàm.
- FYTCanbusMonitor không có giấy phép: được dùng thông tin (số, tên mã), KHÔNG chép mã nguồn của nó.
- Không sửa firmware, config.txt, không yêu cầu root cho tính năng chính.
- Callback Binder chỉ đẩy vào hàng đợi (SharedFlow); không xử lý nặng trên luồng Binder.
- Logic thuần (không cần Android) đặt trong module :core và có unit test.

## Máy
- Android: (điền), SDK: (điền), MCU: (điền), loại CAN: (điền)
- Bind: (điền action/package sau khi chạy dumpsys) — chi tiết ở docs/device/README.md

## Cấu trúc
- core/        Kotlin thuần, test trên máy tính: CanEvent, CanSource, DoorProfile/DoorSignal,
               DoorStateTracker, AlertStateMachine (chống nháy 1,5 s / 1 s, mute 60 s),
               DoorDiscovery (dò 3/3), CanCsv (định dạng log)
- app/ .../bridge/   SyuIpcSpec (mọi hằng số Binder, cờ VERIFIED_ON_DEVICE), ReadOnlySyuModule, ModuleCallbackBinder,
                     SyuBridge (bind, linkToDeath, bind lại), FakeSyuSource (phát lại CSV)
- app/ .../profile/  DoorProfileStore (door_profile.json)
- app/ .../alert/    DoorAlertService, OverlayController, Beeper, BootReceiver
- app/ .../debug/    CanLogger (CSV, xoay 10 MB × 5), DebugTable, Labels (labels.json)
- app/ .../diag/     DiagTest + DiagRegistry, mỗi bài trả về PASS/FAIL/CONFIRM/SKIP + lý do
- app/ .../ui/       MainActivity (Compose), DebugScreen, WizardScreen, DiagnosticsScreen
- app/src/main/aidl/com/syu/ipc/  chỗ đặt AIDL thật (tùy chọn, hiện trống)
- docs/device/       thông tin máy, kết quả jadx, codes.md (mã đã xác minh trên xe)

## Lệnh
- Build: ./gradlew assembleDebug
- Test logic: ./gradlew :core:test   (Test app: ./gradlew testDebugUnitTest)
- Cài: adb install -r app/build/outputs/apk/debug/app-debug.apk
- Overlay: adb shell appops set com.fytcan.dooralert SYSTEM_ALERT_WINDOW allow
- Log: adb logcat -s DoorAlert:* SyuBridge:*

## Ghi chú
- Mã từ xe khác (Focus/Hiworld, 308/Raise) chỉ để tham khảo, không dùng làm mặc định.
- Ghi mọi mã đã xác minh trên xe vào docs/device/codes.md.
- Các chỗ còn phải làm được đánh dấu TODO(GĐ1), TODO(GĐ2), TODO(GĐ3).
