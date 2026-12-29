# DoorAlert cho FYT UIS7862 (Raise, Ford Fiesta 2014)

Đặc tả đầy đủ: SPEC.md. Đọc nó trước khi làm bất kỳ giai đoạn nào.
Người dùng viết tiếng Việt: trả lời và viết chú thích bằng tiếng Việt.

## Mục tiêu
Cảnh báo cửa/cốp/capo mở bằng overlay + âm báo lặp cho tới khi đóng.
Có màn Debug CAN và màn chẩn đoán phần cứng.

## Luật bắt buộc
- CHỈ ĐỌC. Không gọi IRemoteModule.cmd, không ghi vào cổng serial.
  Mọi truy cập com.syu.ms đi qua ReadOnlySyuModule. Không thêm hàm gửi lệnh vào CanSource.
  Ngoại lệ DUY NHẤT: bridge/AirControl gửi phím điều hòa (AirKeys.ALLOWED, module 7, cmd 1 [172, phím(, 0/1)], AirKeys.isValid),
  chỉ khi công tắc "Cho phép gửi lệnh điều hòa" bật (mặc định tắt). Không mở rộng sang lệnh khác.
  Ngoại lệ thứ hai (người dùng duyệt 2026-12-29): bridge/VolumeControl gửi âm lượng màn FYT: module 4 (âm thanh),
  cmd FytVolume.CMD_VOL (0) với đúng 1 giá trị FytVolume.isValid (VOL_UP -1, VOL_DOWN -2, VOL_MUTE -3, VOL_UNMUTE -4,
  hoặc mức 0..ABS_LIMIT). Đọc lại U_VOL / U_MUTE để kiểm; tự dò cách gửi (từng nấc / đặt mức). Trợ lý (set/change/mute)
  và phím xe VOLUME_* dùng nó; không có com.syu.ms thì AudioManager. Không mở rộng sang lệnh âm thanh khác (EQ, loa...).
  Ngoại lệ thứ ba (người dùng duyệt 2026-12-29): bridge/FytRadioControl, như nút radio launcher gốc: module 1 C_NEXT_CHANNEL (0) /
  C_PREV_CHANNEL (1) với [0]; module 0 C_APP_ID (0) với [1] (bật radio) hoặc [0] (tắt). Chỉ FytMedia.radioCmdValid.
  Thêm (người dùng yêu cầu làm cuộc gọi Zalo 2026-12-29): msg/CallCard khi cuộc gọi Zalo đang nói/gọi đi gửi module 0 C_APP_ID [2]
  (nguồn điện thoại BT) để tiếng SCO ra loa, hết gọi trả nguồn cũ (chỉ 0/1/3/8/10). Chỉ FytMedia.callAudioCmdValid.
  Thêm (người dùng duyệt 2026-12-29): radio C_FREQ (13) đặt tần số với đúng 1 giá trị hợp lệ (FytMedia.freqCmdValid:
  FM MHz×100 8750..10800 / MHz×10, AM 531..1629) cho trợ lý "mở radio 95.6" (launcher/FmTuner: đặt tần số, đọc lại U_FREQ,
  dự phòng bấm kênh đã lưu; trợ lý được dùng bật/tắt/kênh kế/trước FM). Main C_APP_ID [3] (FytMedia.btMusicCmdValid) để
  tự chuyển sang nhạc Bluetooth khi điện thoại bắt đầu phát (core BtAutoSwitch, chỉ cạnh dừng→phát, không khi đang gọi Zalo,
  công tắc LauncherPrefs.autoBtMusic mặc định bật). Mọi lệnh qua FytRadioControl kiểm FytMedia.mediaCmdValid.
- Mã cửa chỉ có một chỗ mặc định: Defaults.fiestaRaise() trong :core (theo app gốc com.syu.canbus,
  Callback_0334_RZC). Mọi chỗ khác đọc từ hồ sơ (ProfileRepository / door_profile.json), chỉnh được trong app.
- Số transaction/DESCRIPTOR/action chỉ nằm trong SyuIpcSpec.kt (khớp 3 nguồn). SyuBridge phải giữ các
  bước kiểm lúc chạy: service tồn tại, DESCRIPTOR toolkit và module đúng. Không khai báo số của cmd.
- FYTCanbusMonitor (không giấy phép) và FYT-Launcher-Mod chỉ dùng làm nguồn thông tin, KHÔNG chép mã.
- OBD2 (ELM327 Bluetooth, module obd/) là đường riêng, không qua com.syu.ms: chỉ gửi lệnh AT của
  bộ ELM và yêu cầu ĐỌC mode 01 (và sau này 03 đọc lỗi). Xóa lỗi (mode 04) chỉ khi người dùng bấm, có xác nhận.
  Ngoại lệ người dùng đã duyệt (2026-12-06, tìm góc lái cho vạch lùi): bài "Dò góc lái" (obd/SteerProbeRunner,
  core/Steering.kt) được nghe bus thụ động (ATMA, ELM im lặng) và gửi mode 22 ReadDataByIdentifier (chỉ đọc)
  tới PSCM 730 / ABS 760 / RCM 737. Không dùng service ghi/điều khiển (2E, 2F, 31, 10, 11, 14, 27…).
- Trợ lý Xiaozhi (app/.../assistant, core/.../assistant) chỉ dùng intent Android + mạng, không chạm CAN.
  Ngoại lệ người dùng đã duyệt (2026-12-05): RIÊNG lệnh điều hòa (tăng/giảm nhiệt độ, bật/tắt AC) được ghi
  xuống hộp CAN, sau công tắc mặc định TẮT. Mã đọc đã xác định (core/Climate.kt). Bước hiện tại: thử từng
  lệnh trong Cài đặt (AirControlCard, hỏi "có hoạt động không", tự trả lại trạng thái cũ). Xiaozhi chỉ được
  dùng các lệnh đã xác nhận (Settings.airConfirmed, cách gửi Settings.airSend): CarToolExecutor.climate +
  core/assistant/ClimatePlan (câu nói → số lần bấm). Mỗi lần thử ghi canlog/air_test_*.txt. Dashboard chỉ hiển thị.
- Không sửa firmware, config.txt, không yêu cầu root cho tính năng chính.
- Ngoại lệ người dùng đã duyệt (2026-12-20): bản "sys" (flavor sys, gói com.fytcan.dooralert.sys) khai báo
  android.uid.system, ký bằng khóa platform thử nghiệm CÔNG KHAI của AOSP (app/platform-aosp-testkey.jks; firmware
  máy này khớp khóa, kiểm bằng Chẩn đoán → FirmwareKeyTest). Cài như app thường (không ghi phân vùng hệ thống).
  Quyền hệ thống CHỈ dùng để quản lý cửa sổ: ngăn PiP ghim của FYT (launcher/PinnedPip: thuộc tính sys.lsec.*,
  persist.launcher.packagename, setPinnedStackVisible, forceStopPackage app trong ngăn ghim) và tắt/bật bản thường
  (update/SettingsTransfer). Mọi luật CAN/OBD ở trên giữ nguyên cho cả hai bản. Bản normal giữ nguyên như cũ.
  Thêm (người dùng yêu cầu 2026-12-20): bật/tắt Wi-Fi và phát Wi-Fi (launcher/NetControl: setWifiEnabled,
  IConnectivityManager.startTethering/stopTethering). Bản thường mở trang cài đặt tương ứng.
  Thêm (người dùng duyệt 2026-12-29): giữ thanh hệ thống (launcher/SystemBars: IWindowManager.setForceShowSystemBars)
  CHỈ khi màn chính DoorAlert hiện (MainActivity onResume bật / onStop tắt), công tắc trong Cài đặt launcher (mặc định bật).
  Thêm (người dùng duyệt 2026-12-21): INSTALL_PACKAGES cho Kho ứng dụng (update/AppStoreManager): cài app trong
  danh sách apps.json không cần bấm xác nhận; chỉ cài APK tải từ danh sách, kiểm đúng tên gói. Quyền khác: hỏi trước.
- Đọc tin nhắn (người dùng yêu cầu 2026-12-22, cả hai bản): msg/ chỉ NHẬN tin từ app điện thoại "Zalo qua xe" (repo
  zalo-bt-call), không chạm CAN, không thêm quyền hệ thống. Chỉ đọc tin có nội dung. Khi đọc phải làm im app đang phát
  (audio focus độc quyền, app không nhường thì tạm dừng qua MediaSession), đọc xong trả lại. Không ghi nội dung tin vào log/file.
- Học từ launcher gốc (người dùng yêu cầu 2026-12-29): launcher/FytSources CHỈ ĐỌC nguồn FYT (module 0 mã 0), radio
  FM/AM (module 1 mã 0/1), nhạc Bluetooth (module 2 mã 0/1/13) — mã ở core/FytMedia. Nút nhạc BT gửi startService
  com.syu.bt.byav.widgetPrev/PlayPause/Next vào app com.syu.bt (như widget gốc, không qua cmd). Kênh FM kế/trước + bật/tắt radio: FytRadioControl;
  tắt màn hình, độ sáng, đặt tần số (cần cmd) CHƯA được duyệt. Dung lượng 4G: bản hệ thống READ_NETWORK_USAGE_HISTORY (tháng này),
  bản thường TrafficStats. Trợ lý mở app FYT (core/assistant/FytApps: camera 360, DVR, áp suất lốp, EQ, radio FM, nhạc BT, nhạc USB).
  Nhạc USB (người dùng yêu cầu 2026-12-29): CHỈ intent như launcher gốc — mở com.syu.music, nút startService
  com.syu.music.prev/playpause/next, nhận bài đang phát qua launcher/UsbMusicService (action com.fyt.launcher.music);
  Ô giữa (0.30): launcher/MusicSource (core MusicKind/MusicSlot) chọn nguồn YT Music / nhạc BT / USB / FM; chọn nguồn FYT thì
  tạm dừng YouTube Music và ngăn ghim không mở lại nó; nhạc USB mở TRONG ngăn ghim (bản hệ thống), BT/FM khung riêng;
  dock bấm Bluetooth/Radio/nhạc USB = chọn nguồn (không mở app toàn màn); theo nguồn FYT khi đổi (follow).
  Nhạc BT dừng / điện thoại ngắt quá 10 s (MusicSlot.BT_IDLE_RETURN_MS) thì ô giữa về YouTube Music, không tự phát.
  Dock mặc định: Maps, YouTube, Bluetooth, Radio | YT Music, Camera, Cài đặt, Tất cả (dock cũ chưa sửa tự đổi).
  Âm lượng trợ lý (2026-12-29): CHANGE_VOLUME theo "lần" × số nấc cài đặt (VolumeControl.step, mặc định 2, 1..5);
  SET_VOLUME theo mức trên thanh 0..max (AssistantConfig.volumeMax), % chỉ khi người dùng nói phần trăm. Gửi từng nấc chờ U_VOL đổi.
- Cuộc gọi Zalo trên màn xe (người dùng yêu cầu 2026-12-29): PhoneLink nhận LinkMessage.Call từ "Zalo qua xe" → PhoneLink.call,
  msg/CallCard (thẻ nổi Nghe / Từ chối / Gác máy, giữ audio focus cho nhạc dừng) gửi LinkMessage.CallAction về điện thoại.
  Không chạm CAN, không gửi lệnh com.syu.ms. Không ghi tên người gọi vào log.
  Phím vô lăng khi có cuộc gọi Zalo (2026-12-29): core CallKeys, mã 82 = nghe, 83 = gác/từ chối; chỉ lúc có cuộc gọi
  (MonitorService chặn trước KeyMapper), không có cuộc gọi thì phím chạy chức năng đã gán như cũ.
- Callback Binder chỉ đẩy vào hàng đợi (SharedFlow); không xử lý nặng trên luồng Binder.
- Logic thuần (không cần Android) đặt trong module :core và có unit test.

## Máy
- Android: (điền), SDK: (điền), MCU: (điền), loại CAN: (điền)
- Bind: (điền action/package sau khi chạy dumpsys) — chi tiết ở docs/device/README.md

## Cấu trúc
- core/        Kotlin thuần, test trên máy tính: CanEvent, CanSource, DoorProfile/DoorSignal/ValueSignal,
               Defaults (+ migrate schema), DoorStateTracker, AlertStateMachine (chống nháy 1,5 s / 1 s, mute 60 s, bíp dồn
               khi > 5 km/h), DoorDiscovery (dò 3/3), QuickLearn (Học nhanh), CanCsv (định dạng log),
               RaiseFrames (giải mã 7:1019), SignalBoard (bảng tín hiệu), ActionChecklist + StepRecorder,
               KeyMap (KeyAction, KeyBinding, KeyMapper: phím xe → chức năng), Obd (ObdPids, ElmParser), Dashboard (gộp OBD+CAN), AirProbe (dò mã điều hòa), Steering (SteerProbe dò góc lái, ElmCan tách ATMA/mode 22), Climate (giải mã 0x21, AirKeys, AirTests),
               Launcher (Fuel/FuelSmoother/FuelWarner cảnh báo xăng, Dock ô dock, WidgetGrid (cũ), NightAuto), QuickPlay (+ TripMeter), Switcher (SwitchTarget, SwitchCycle; v2 thêm Radio), PlatformKey, FytMedia (nguồn/radio/BT FYT, tần số, dung lượng), FytVolume (âm lượng FYT: mã module 4, isValid, % ↔ mức), AppStore (Kho ứng dụng: apps.json, version.json, trạng thái cài), TripLog (TripRecorder: chuyến theo nổ/tắt máy, xăng MAF > mức xăng > ước tính, TripSummary),
               MessageSpeech + ReadQueue (tin nhắn → câu đọc, hàng đợi), FmTune + BtAutoSwitch (tần số nói → mã FYT, tự chuyển nhạc BT), PhoneBook (nhiều điện thoại ghép nối, tối đa 5, chuyển từ bản 1 máy), link/ (LinkSpec, SecureLink bắt tay bằng mã 12 số + AES-GCM,
               LinkMessage; PHẢI giống hệt core/link của repo zalo-bt-call, test "vectơ chuẩn" canh),
               FuelEconomy (tự học L/100 km thật từ OBD 0x5E hoặc MAF + tốc độ, ~300 km gần nhất, hiệu chỉnh theo đồng hồ xe),
               assistant/ (Xiaozhi: XiaozhiGuide bảng lệnh mẫu (giữ micro, khi gán phím Xiaozhi), Radio (kênh VOV/VOH/Hà Nội, khớp tên nói), News (RSS VnExpress → tóm tắt), MicGain (độ nhạy micro), Chime (âm báo sẵn sàng / lỗi, PCM), hello/stt/tts/listen, XiaozhiOta kích hoạt, McpServer + CarTools công cụ cho AI,
               AppMatcher tìm app theo tên nói, Vn bỏ dấu, OpusCodec dùng Concentus)
- app/ .../          Graph (DI thủ công), Settings
- app/ .../bridge/   SyuIpcSpec (mọi hằng số Binder), ReadOnlySyuModule, ModuleCallbackBinder, AirControl (phím điều hòa),
                     SyuBridge (kiểm an toàn, bind, linkToDeath, bind lại, đếm tham chiếu mã), FakeSyuSource
- app/ .../profile/  ProfileRepository + ProfileJson (door_profile.json, StateFlow)
- app/ .../alert/    DoorAlertService, OverlayController, CarTopView, Beeper, BootReceiver,
                     MonitorService + SignalPanel (bảng tín hiệu nổi, nút Tiếp/Dừng của phiên ghi)
- app/ .../debug/    CanLogger (CSV, xoay 10 MB × 5, note giải mã), LiveBoard, LogSession (ghi theo checklist), LiveValues, Labels (labels.json), Exporter (zip → Download)
- app/ .../keys/     KeyMapRepository (keymap.json), KeyActionRunner (chạy chức năng phía Android)
- app/ .../obd/      ObdManager (ELM327, tự nối lại), ElmLink (SPP/BLE), ObdScanner (tìm + ghép đôi), ObdWidget, SteerProbeRunner (dò góc lái: hộp Raise + OBD, ObdManager.exclusive)
- app/ .../assistant/ XiaozhiSession (WebSocket OkHttp + mic/TTS Opus), AudioIo, CarToolExecutor (intent: YT Music,
                     Maps, âm lượng, YouTube, mở app), AssistantService (+ nút nổi AssistantOverlay), TalkActivity
                     (biểu tượng "Xiaozhi"), AssistantPrefs (địa chỉ Nhà/Công ty/Trường, lệnh tùy chỉnh)
- app/ .../launcher/ RadioPlayer (radio trực tuyến: MediaPlayer + MediaSession, link nhà đài lần lượt rồi Radio Browser; status cho khung Radio),
                     NetControl (Wi-Fi / phát Wi-Fi: nút cạnh micro, lệnh Xiaozhi self.network.control, phím xe),
                     PinnedPip + SystemMode (ngăn PiP ghim FYT, chỉ bản hệ thống; app bị đẩy khỏi ngăn: thử setTaskWindowingMode trước, phải dừng thì tự phát lại; kiểm 0,2 s, nhật ký history), Switcher (chuyển nhanh: phím/Xiaozhi,
                     core SwitchCycle), LauncherPrefs (dock, lưới widget, màn tối, khung giữa panelApp, vòng chuyển, bố cục layout: classic / compact), FuelMonitor (MonitorService gọi mỗi giây), FuelLearn (học mức tiêu hao, TripMonitor gọi; "Còn đi được" dùng số đã học),
                     Apps + Widgets (AppWidgetHost) + LauncherBus (màn tối/sửa), LIcons (icon nét từ path SVG)
- app/ .../msg/      PhoneLink (máy khách: mỗi điện thoại đã lưu một luồng, chạy cùng lúc; Bluetooth RFCOMM của Android rồi Wi-Fi, tự nối lại; cuộc gọi/nút gửi về đúng máy đang gọi), MsgReader (TTS, làm im app khác,
                     nhường cảnh báo cửa/Xiaozhi), MsgCard (thẻ nổi), CallCard (cuộc gọi Zalo), MsgPrefs; MonitorService giữ; giao diện ui/MessageCard
- app/ .../update/   Updater (tự cập nhật từ repo release công khai: version.json / version-sys.json; bản thường cài được bản hệ thống),
                     AppStoreManager (Kho ứng dụng: apps.json ở release công khai, core AppStore; cài qua PackageInstaller,
                     người dùng xác nhận; danh sách ở appstore/apps.json, CI đăng kèm release),
                     SettingsTransfer (xuất/nhập cài đặt giữa hai bản, tắt/bật bản thường)
- app/ .../          AppDirs (thư mục dữ liệu: bộ nhớ ngoài riêng, không ghi được thì bộ nhớ trong)
- app/ .../diag/     DiagTest + DiagRegistry + SystemTests (FirmwareKeyTest: firmware có ký bằng khóa AOSP công khai không, core PlatformKey), mỗi bài trả về PASS/FAIL/CONFIRM/SKIP + lý do
- app/ .../ui/       MainActivity (Compose, cũng là màn HOME), Launcher (màn chính theo bản nháp đã duyệt 2026-12-10:
                     thanh trạng thái chỉ icon, khối xe, widget, dock 4+Xiaozhi+4, màn tối, ngăn app; 0.14: bản nháp 3b không widget: khung Đang phát
                     (launcher/NowPlaying, Music) + Phát nhanh (core QuickPlay), dẫn đường + Chuyến đi (core TripRecorder, TripMonitor; 0.15: tắt máy hiện bảng tổng kết 10 s, lưu trips.csv)), LauncherSettings (có DPI + cỡ widget, chọn bố cục), 0.22.2 học launcher gốc (launcher17): MainActivity.keepStableFrame vẽ trải kín màn + chừa stable insets nên thanh trạng thái bị app trong ngăn ẩn đi thì khung không đổi cỡ; nhận com.lsec.pipdie để mở lại app trong ngăn (PinnedPip.onPipDied); LauncherParts.kt (tách từ LauncherScreen: Trợ giúp, CompactSide, dock, ngăn app, màn tối; hai tệp dùng chung màu/hàm internal), bố cục Gọn (mặc định từ 0.22; tài liệu bố cục: claude.ai/artifact/RQDjsEBUCb6qkeqPUdFdkK; 0.22.1: bỏ 4 tab trên thanh trạng thái; khung giữa luôn cao hơn rộng (0.22.2: rộng ≤ cao − 4 dp) để app trong ngăn ghim dùng bố cục "đứng" và tràn kín ô, phần ngang dư dồn cho cột phải; không có CAN thì khối xe ghi "Chưa có dữ liệu cửa" (DashData.doorsKnown); LauncherScreen.CompactSide: bỏ hàng dock, cột phải = trợ lý A.I (giữ lâu mở HelpModal: lệnh trợ lý + tính năng launcher có lối tắt; Cổ điển: giữ nút micro cũng vậy) + Wi-Fi, đi đâu 2×2 (Nhà, Công ty, Trường, Cây xăng), 4 app nhanh + Tất cả, chuyến đi ("Còn đi được" chữ lớn)), FytPanels (BtMusicPanel / FmRadioPanel thay khung nhạc khi nguồn FYT là BT / Radio, MobileDataChip), RadioPanel (khung Radio trong vòng chuyển: kênh đang nghe + chọn kênh), AppStoreScreen (Cài đặt → Kho ứng dụng),
                     Dashboard (bảng đồng hồ cũ), Settings (mọi cài đặt, log, debug), Doors, Wizard, Debug, Log, KeyMap, Obd, Diagnostics, DiagScreens
- app/src/main/aidl/com/syu/ipc/  chỗ đặt AIDL thật (tùy chọn, hiện trống)
- docs/device/       thông tin máy, kết quả jadx, codes.md (mã đã xác minh trên xe)

## Lệnh
- Build: ./gradlew assembleNormalDebug assembleSysDebug  (APK: app/build/outputs/apk/{normal,sys}/debug/)
- Test logic: ./gradlew :core:test   (Test app: ./gradlew testDebugUnitTest)
- Cài: adb install -r app/build/outputs/apk/normal/debug/app-normal-debug.apk
- Overlay: adb shell appops set com.fytcan.dooralert SYSTEM_ALERT_WINDOW allow
- Log: adb logcat -s DoorAlert:* SyuBridge:*

## Ghi chú
- Mã từ xe khác (Focus/Hiworld, 308/Raise) chỉ để tham khảo, không dùng làm mặc định.
- Ghi mọi mã đã xác minh trên xe vào docs/device/codes.md.
- CI: .github/workflows/build.yml build 2 APK (DoorAlert-debug.apk, DoorAlert-sys.apk) mỗi lần push main và đăng ở release "latest".
- Việc tiếp theo hợp lý: dashboard phụ (GĐ4) dùng mã trong labels.json.
