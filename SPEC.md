# Đặc tả app cảnh báo cửa cho FYT UIS7862 (Raise, Ford Fiesta 2014)

*Cập nhật: 2026-12-04*

## Tổng quan và mục tiêu

App đầu tiên chỉ làm một việc: khi cửa, cốp hoặc capo mở thì hiện một cửa sổ nổi đè lên mọi màn hình và kêu lặp lại, cho tới khi tất cả đã đóng. Cảnh báo gốc của máy FYT chỉ hiện vài giây rồi tắt, nên đây là chỗ app bù vào.

- **Máy:** head unit FYT, chip UIS7862 (Unisoc, Android 10 hoặc 11 tùy firmware).
- **CAN:** hộp giải mã Raise (RZC), xe Ford Fiesta 2014.
- **Phạm vi:** chỉ đọc. App không bao giờ ghi lệnh xuống CAN và không sửa file hệ thống.
- **Mở rộng sau:** dashboard phụ (tốc độ, vòng tua, nhiệt độ, điện áp), nhắc nhở, tự động hóa. Kiến trúc dưới đây để chừa chỗ cho các phần này.

Tài liệu này dùng ba nhãn cho mọi thông tin kỹ thuật:

| Nhãn | Nghĩa |
|---|---|
| Đã xác minh | Có nguồn công khai (mã nguồn mở, bài cộng đồng) ghi rõ, link ở cuối tài liệu |
| Theo cộng đồng | Nhiều người báo cáo nhưng có thể khác giữa các firmware |
| Giả định | Phải kiểm tra trên chính máy của bạn trước khi tin |

Nguyên tắc cho Claude Code: không mã nào về cửa được viết cứng khi chưa dò trên máy thật. App phải có chế độ Discovery để ghi lại mọi dữ liệu CAN nhận được, rồi bạn mở/đóng từng cửa để tìm đúng mã.

## Bối cảnh FYT: dữ liệu cửa đi từ xe lên app như thế nào

Trạng thái cửa đi qua bốn chặng: mạng CAN của xe, hộp Raise, cổng serial UART của máy, rồi service hệ thống `com.syu.ms`. App của bạn chỉ cần nghe ở chặng cuối, giống cách app gốc `com.syu.canbus` đang làm.

1. **Hộp Raise** đọc CAN của Fiesta và dịch sang giao thức serial riêng của Raise.
2. **com.syu.ms** (app hệ thống của FYT) đọc serial, giải mã theo loại CAN bạn chọn trong cài đặt xe, rồi phát dữ liệu theo dạng `module:code` qua Binder (AIDL).
3. **com.syu.canbus** là giao diện gốc (thông tin xe, popup cửa). Nó cũng chỉ là một client của `com.syu.ms`.
4. **App của bạn** bind vào `com.syu.ms`, đăng ký callback cho các mã cần nghe, và không gửi lệnh nào.

| Điều | Trạng thái | Chi tiết |
|---|---|---|
| App bên thứ ba bind được `com.syu.ms` không cần root, chỉ nghe | Đã xác minh | Một người dùng FYT UIS8581A (Android 10, không root) làm vậy qua `IRemoteToolkit.getRemoteModule(n)` rồi `IRemoteModule.register` ([Dashwheel #181](https://github.com/deviloufr-ai/Dashwheel/issues/181)) |
| Dữ liệu đánh số `module:code`, module 0 = main, module 7 = canbus | Đã xác minh | Cùng nguồn trên; [lanceur-308](https://github.com/kylianprebost075-maker/lanceur-308) dùng module 0, 4, 7 |
| Mã cửa giống nhau giữa các xe | Sai | Ford Focus/Hiworld có cửa ở `7:1`…`7:5` và `0:151`; Peugeot 308/Raise lại đánh số khác. Phải dò trên máy bạn |
| Mã cửa cho Raise Fiesta | Lấy từ app gốc, cần kiểm 1 lần | `com.syu.canbus` (dịch ngược trong [FYT-Launcher-Mod](https://github.com/vasyl91/FYT-Launcher-Mod)): loại CAN `CAR_RZC_NewFiestar` (983374) và `CAR_RZC_XP1_OldFiestar` (330) dùng `Callback_0334_RZC_XP1_Focus2015`, khai báo cửa module 7: capo 0, lái 1, phụ 2, sau trái 3, sau phải 4, cốp 5; mở khi ≠ 0. Tốc độ `7:113`, vòng tua `7:114` |
| Chữ ký AIDL chính xác (tên gói, thứ tự hàm) | Đã xác minh cho UIS7862 (firmware 2022), vẫn phải đối chiếu | [FYTCanbusMonitor](https://github.com/AxesOfEvil/FYTCanbusMonitor) dịch ngược `com.syu.ms`: DESCRIPTOR `com.syu.ipc.*`, toolkit `getRemoteModule = 1`; module `cmd = 1, get = 2, register = 3, unregister = 4`; callback `update = 1`; bind `com.syu.ms/app.ToolkitService`, action `com.syu.ms.toolkit` |
| Giao thức serial Raise: header `0x2E`, 38400 8N1, cửa ở khung `0x41`/`0x01` dạng bitmask | Đã xác minh cho bản VW | [VwRaiseCanbox](https://github.com/icarome/VwRaiseCanbox). Bản Ford có thể khác: giả định |
| Đường dẫn cổng serial (`/dev/ttyS*`) trên UIS7862 | Giả định | Chưa tìm được nguồn; chỉ cần cho phương án dự phòng có root |
| Capo (nắp máy) có được Raise Ford gửi lên không | Giả định | Không nguồn nào nhắc tới capo. Nhiều hộp CAN chỉ gửi 4 cửa và cốp |

Trước khi code, hãy ghi lại trên máy: phiên bản Android, bản MCU, và loại CAN đang chọn (Cài đặt → Thông tin xe / Canbus). Ba thông tin này quyết định mã dữ liệu.

## Kiến trúc app

Một lớp cầu nối duy nhất (`SyuBridge`) nói chuyện với `com.syu.ms` và chỉ cho phép nghe; mọi phần còn lại nhận dữ liệu từ nó. Bộ xử lý cảnh báo không biết mã nào là cửa nào cho tới khi wizard tạo ra `door_profile.json`.

```text
Ford Fiesta 2014 (CAN) --> Hộp CAN Raise --UART--> com.syu.ms (service FYT)
                                                  | Binder (AIDL)
                                                  v
        SyuBridge (ReadOnlySyuModule: chỉ register / get)
          |                    |                     |
   Wizard dò cửa      Bộ xử lý cảnh báo        Màn Debug CAN
          |            (chống nháy, mute 60s)   (mọi mã, log CSV)
   door_profile.json --> Overlay + âm báo      Chẩn đoán phần cứng
```
*Sơ đồ: kiến trúc app · từ xe tới overlay*

Đọc từ trên xuống: dữ liệu đi từ xe qua hộp Raise vào `com.syu.ms`, rồi vào app. Màn Debug đặt tên cho mã (`labels.json`) để module chẩn đoán và dashboard sau này dùng lại.

- **SyuBridge:** bind, `linkToDeath`, bind lại khi mất kết nối, phát sự kiện `(module, code, ints, flts, strs, thời điểm)` vào một `SharedFlow`.
- **Bộ xử lý cảnh báo:** đọc hồ sơ, gộp trạng thái các cửa, áp chống nhấp nháy, điều khiển overlay và âm báo. Thuần Kotlin, test được trên máy tính.
- **Overlay + âm báo:** chạy trong foreground service `DoorAlertService`.
- **Nguồn dữ liệu thay thế:** `FakeSyuSource` (phát lại log CSV) và, nếu cần, `UartSource` (root) cùng một interface `CanSource`.

## Kết nối com.syu.ms qua AIDL

Kết nối gồm ba bước: bind service của `com.syu.ms` để lấy `IRemoteToolkit`, gọi `getRemoteModule(id)` để lấy module, rồi `register(callback, code, 1)` cho từng mã. Hai tên hàm `getRemoteModule` và `register` đã được xác minh qua Dashwheel #181; phần còn lại dưới đây là bản cộng đồng hay dùng và phải đối chiếu với APK trên máy.

### Bước 0: lấy đúng giao diện từ chính máy của bạn (bắt buộc)

Binder gọi hàm theo số thứ tự (transaction code). Sai một hàm là gọi nhầm hàm khác, có thể là `cmd` (ghi lệnh). Vì vậy:

```bash
adb shell pm path com.syu.ms            # tìm đường dẫn APK
adb pull <đường-dẫn>/com.syu.ms.apk .
jadx -d syu_ms_src com.syu.ms.apk        # dịch ngược
grep -rn "DESCRIPTOR\|TRANSACTION_" syu_ms_src | grep -i ipc
adb shell dumpsys package com.syu.ms | grep -A3 -i "service\|Action"
```

Từ kết quả, ghi lại: tên gói của các interface (thường là `com.syu.ipc`), số `TRANSACTION_` của từng hàm, và action/class của service xuất ra. Claude Code phải sao chép y nguyên các file này vào dự án.

### Bản AIDL cộng đồng hay dùng (Theo cộng đồng)

```java
// com/syu/ipc/IRemoteToolkit.aidl
package com.syu.ipc;
import com.syu.ipc.IRemoteModule;
interface IRemoteToolkit {
    IRemoteModule getRemoteModule(int moduleCode);
}

// com/syu/ipc/IRemoteModule.aidl
package com.syu.ipc;
import com.syu.ipc.IModuleCallback;
import com.syu.ipc.ModuleObject;
interface IRemoteModule {
    void cmd(int cmdCode, in int[] ints, in float[] flts, in String[] strs);
    ModuleObject get(int getCode, in int[] ints, in float[] flts, in String[] strs);
    void register(IModuleCallback callback, int updateCode, int update);
    void unregister(IModuleCallback callback, int updateCode);
}

// com/syu/ipc/IModuleCallback.aidl
package com.syu.ipc;
oneway interface IModuleCallback {
    void update(int updateCode, in int[] ints, in float[] flts, in String[] strs);
}

// com/syu/ipc/ModuleObject.aidl
package com.syu.ipc;
parcelable ModuleObject;   // chứa int[] ints, float[] flts, String[] strs
```

- **Bind:** `Intent("com.syu.ms.toolkit")` với component `com.syu.ms/app.ToolkitService` (Đã xác minh qua FYTCanbusMonitor; kiểm lại bằng `dumpsys` ở trên).
- **Kiểu gọi:** app gốc gọi `register`/`unregister`/`cmd` dạng oneway; `get` trả về `int` cờ (0 = null) rồi `int[]`, `float[]`, `String[]`.
- **Tham số ****`update = 1`** trong `register` được cho là yêu cầu gửi ngay giá trị hiện tại (Giả định). App vẫn phải chịu được việc không có giá trị ban đầu.
- **An toàn:** app không bao giờ gọi `cmd`. Bọc module trong một lớp `ReadOnlySyuModule` chỉ có `register`, `unregister`, `get`.
- **Android 11+:** khai báo `<queries><package android:name="com.syu.ms"/></queries>` trong manifest, nếu không `bindService` sẽ thất bại âm thầm.
- **Nếu bản trên máy khác:** thay vì AIDL, Claude Code có thể viết lớp Proxy Java tay dùng `IBinder.transact` với đúng DESCRIPTOR và số TRANSACTION đọc từ jadx. Cách này chắc chắn nhất.

### Module đã biết

| Module | Vai trò | Nguồn |
|---|---|---|
| 0 | Main: số lùi `0:12`, cảm biến lùi `0:18`…`0:21`, cửa `0:151` (Ford Focus, Hiworld) | [Dashwheel #181](https://github.com/deviloufr-ai/Dashwheel/issues/181) |
| 0 | Điện áp `0:114` = (raw + 4) × 0,1 V, nhiệt độ ngoài `0:40` (Peugeot 308, Raise) | [lanceur-308](https://github.com/kylianprebost075-maker/lanceur-308) |
| 4 | Âm thanh: âm lượng `4:2` (tối đa 36) | lanceur-308 |
| 7 | Canbus: cửa `7:1`…`7:5` (Focus), mã hộp CAN `7:1005` (308) | Dashwheel #181, lanceur-308 |

Danh sách đầy đủ mã module của `com.syu.ms` (theo [FYTCanbusMonitor](https://github.com/AxesOfEvil/FYTCanbusMonitor), `ModuleCodes`): 0 main, 1 radio, 2 BT, 3 DVD, 4 sound, 5 iPod, 6 TV, 7 canbus, 8 TPMS, 9 DVR, 10 steer (phím vô lăng), 11 customer, 12 OBD, 13 test, 14 can_up, 15 amp, 16 emitter, 17 gsensor. Màn Debug quét cả 0–17.

Module 7 (canbus) còn có nhóm mã cấu hình chung từ 1000 (theo `CanbusIdCodes` của FYTCanbusMonitor), đáng xem đầu tiên ở GĐ1:

| Mã | Tên trong FYT | Ghi chú |
|---|---|---|
| `7:1000` | U_CANBUS_ID | loại CAN đang chọn |
| `7:1002` | U_DOOR_WINDOW_ENABLE | bật popup cửa gốc |
| `7:1004` | U_EXIST_DOOR | hộp CAN có báo cửa hay không |
| `7:1005` | U_CANBUS_VER | phiên bản hộp CAN |
| `7:1011` | U_SHOW_DOOR_WINDOW | đang hiện popup cửa gốc (có thể dùng để dò mã cửa) |
| `7:1012` | U_EXIST_TEMP_OUT | có nhiệt độ ngoài trời |
| `7:1031` | U_CUR_SPEED | tốc độ xe (cho bíp dồn khi xe chạy) |
| `7:1032` | U_ENGINE_SPEED | vòng tua |

Ví dụ của FYTCanbusMonitor nghe module 0 mã 0–119, module 7 mã 0–50 và 1000–1036, module 4 mã 0–49, module 14 mã 100. Mã cửa riêng của từng xe vẫn phải dò.

## Dò mã cửa trên máy thực tế

Mã cửa được tìm bằng cách so sánh: ghi lại mọi mã khi tất cả đóng, mở một cửa, xem mã nào đổi, lặp lại 3 lần. Mã nào đổi đúng 3/3 lần và trở về khi đóng là mã của cửa đó. Đây cũng là cách "Signal Finder" của Dashwheel học được 4 cửa và cốp trên một xe Ford Focus.

Bài học từ Dashwheel #181: công cụ đó chỉ nghe module 7 nên bỏ sót số lùi nằm ở module 0. App của bạn phải nghe **tất cả module 0–9, mã 0–2047** (Giả định về khoảng; tăng nếu thấy mã lớn hơn như `7:1049`).

### Trình hướng dẫn trong app (Wizard)

1. Xe đỗ, bật khóa điện (ACC/ON), đóng hết cửa, cốp, capo. Bấm "Ghi mốc". App lưu ảnh chụp mọi `module:code` và giá trị.
2. App yêu cầu "Mở cửa lái", đợi 5 giây, ghi lại những mã đã đổi so với mốc.
3. "Đóng cửa lái", đợi 5 giây, kiểm những mã đó có trở về giá trị mốc không.
4. Lặp bước 2–3 ba lần. Giữ ứng viên đạt 3/3.
5. Làm tương tự cho: cửa phụ trước, sau trái, sau phải, cốp, capo.
6. Với mã dạng mảng hoặc bitmask, xác định chính xác phần tử `ints[i]` hoặc bit nào đổi (ví dụ `7:1049[6]` trên Focus dùng các bit 64/128/16/32/8).
7. App hiển thị bảng kết quả để bạn xác nhận, rồi lưu thành hồ sơ `door_profile.json`.

### Định dạng hồ sơ

```json
{
  "car": "Ford Fiesta 2014 / Raise",
  "doors": {
    "front_left":  {"module": 7, "code": 1, "index": 0, "bit": null, "openValue": 1},
    "front_right": {"module": 7, "code": 2, "index": 0, "bit": null, "openValue": 1},
    "trunk":       {"module": 7, "code": 5, "index": 0, "bit": null, "openValue": 1},
    "hood":        null
  }
}
```

Các con số trong ví dụ lấy từ Ford Focus/Hiworld, không phải Fiesta/Raise. `hood: null` nghĩa là hộp CAN không gửi capo; app khi đó ẩn capo khỏi cảnh báo và nói rõ lý do trong cài đặt.

Mẹo: mở popup cửa gốc của máy cùng lúc. Nếu popup gốc hiện capo thì chắc chắn có mã cho capo ở đâu đó.

## Màn hình Debug CAN: xem mọi thứ com.syu.ms gửi ra

Không có danh sách công khai nào liệt kê hết mã của Raise cho Fiesta, nên app tự lập danh sách: đăng ký nghe mọi `module:code`, ghi lại mã nào có dữ liệu, và cho bạn đặt tên dần. Sau vài lần lái xe, bạn sẽ có bản đồ đầy đủ cho chính xe mình, dùng cho dashboard và tự động hóa sau này.

### Nội dung màn hình

| Cột | Ý nghĩa |
|---|---|
| `module:code` | Ví dụ `7:1`, `0:114` |
| Tên | Trống cho tới khi bạn đặt ("Cửa lái", "Điện áp"), lưu vào `labels.json` |
| Giá trị thô | Toàn bộ `ints[]`, `flts[]`, `strs[]`; số nguyên hiện cả thập phân, hex và nhị phân để thấy bit nào đổi |
| Giá trị trước | Để so với hiện tại; phần tử hoặc bit vừa đổi được tô màu |
| Lần đổi cuối | Giờ:phút:giây.mili giây |
| Số lần đổi | Giúp phân biệt mã đứng yên (cấu hình) với mã nhảy liên tục (tốc độ, vòng tua) |

Các nút: lọc theo module, "chỉ hiện mã vừa đổi trong 10 giây", tạm dừng, đánh dấu mốc thời gian (ví dụ bấm "Vừa bật đèn pha" để sau này dò lại trong log), và ghi log.

### Ghi log

- File CSV trong `Android/data/<app>/files/canlog/`, mỗi dòng: `thời_điểm_ms,module,code,ints,flts,strs,ghi_chú`.
- Chỉ ghi khi giá trị đổi, xoay file khi quá 10 MB, giữ 5 file gần nhất.
- Nút "Xuất" nén log kèm `labels.json` ra thẻ nhớ hoặc USB để bạn mở trên máy tính và đưa cho Claude phân tích.

### Cách quét

- Đăng ký module 0–9, mã 0–2047, theo từng đợt nhỏ (ví dụ 256 mã mỗi 200 ms) để không làm nghẽn `com.syu.ms`. Nếu module không tồn tại, `getRemoteModule` trả về null: bỏ qua.
- Callback chạy trên luồng Binder: chỉ đẩy vào hàng đợi, xử lý và vẽ giao diện ở luồng khác.
- Chế độ quét toàn bộ chỉ bật khi mở màn Debug. Lúc chạy bình thường, app chỉ nghe các mã trong hồ sơ.
- Chỉ đọc: màn Debug không có nút gửi lệnh nào.

### Mã đã biết để đối chiếu

Chưa tìm được nguồn nào ghi mã `com.syu.ms` cho Raise Ford Fiesta. Những mã dưới đây đến từ xe khác và chỉ dùng để biết nên tìm ở đâu.

| Mã | Ý nghĩa | Xe, hộp CAN |
|---|---|---|
| `0:12` | Số lùi (1 = R) | Ford Focus 2012, Hiworld |
| `0:18`…`0:21` | Cảm biến lùi (15 = trống, nhỏ = gần) | Ford Focus 2012, Hiworld |
| `0:151` | Cửa dạng `[vị trí, mở]`: 1 cốp, 2 lái, 3 phụ, 4 sau trái, 5 sau phải | Ford Focus 2012, Hiworld |
| `7:1`…`7:5` | Cửa lái, phụ, sau trái, sau phải, cốp (1 = mở) | Ford Focus 2012, Hiworld |
| `7:1049[6]` | Bitmask cửa (64/128/16/32/8) | Ford Focus 2012, Hiworld |
| `0:114` | Điện áp = (raw + 4) × 0,1 V | Peugeot 308, Raise |
| `0:40` | Nhiệt độ ngoài trời | Peugeot 308, Raise |
| `4:2` | Âm lượng (0–36) | Peugeot 308, Raise |

Nguồn: [Dashwheel #181](https://github.com/deviloufr-ai/Dashwheel/issues/181), [lanceur-308](https://github.com/kylianprebost075-maker/lanceur-308). Ngoài ra, giao thức serial Raise (bản VW) có khung thông tin xe chứa vòng tua, tốc độ, điện áp, nhiệt độ, số km và xăng ([VwRaiseCanbox](https://github.com/icarome/VwRaiseCanbox)), nên nhiều khả năng Raise Ford cũng gửi các giá trị này (Giả định).

## Module chẩn đoán phần cứng

Phần lớn thành phần kiểm được bằng API Android chuẩn, không cần root. Riêng radio, Bluetooth, camera lùi, phím vô lăng và đèn nền trên FYT đi qua MCU và `com.syu.ms` chứ không qua API Android, nên chỉ kiểm được bán tự động: bạn thao tác, app xem có mã nào phản ứng.

Mỗi bài kiểm tra cho một trong bốn kết quả: **Đạt**, **Không đạt**, **Cần bạn xác nhận** (app hỏi "Bạn có nghe/thấy không?"), **Không kiểm được** (kèm lý do). Cuối cùng app xuất báo cáo JSON và một trang tóm tắt.

| Thành phần | Cách kiểm | Tự động? | Tiêu chí đạt | Độ chắc chắn |
|---|---|---|---|---|
| Micro | `AudioRecord` nguồn `MIC` 3 giây, đo RMS; phát lại đoạn ghi | Tự động + nghe lại | Mức khi nói cao hơn lúc im lặng ít nhất 10 dB | API chuẩn; trên FYT micro có thể bị module Bluetooth chiếm khi đang gọi (Giả định) |
| Loa | `AudioTrack` phát tiếng 1 kHz lần lượt trái, phải | Cần xác nhận | Bạn nghe đúng bên | API chuẩn; fader trước/sau nằm trong MCU, không chỉnh được |
| Radio | Mở app radio gốc bằng Intent, xem mã tần số của module radio đổi khi bạn chuyển đài | Bán tự động | Có mã thay đổi theo tần số và bạn nghe tiếng | Giả định (radio nằm trong MCU, chưa biết mã) |
| Bluetooth | `BluetoothAdapter` nếu có; nếu không, theo dõi mã module Bluetooth khi bạn kết nối điện thoại | Bán tự động | Thấy trạng thái "đã kết nối" | Giả định (FYT dùng module BT riêng, API Android có thể không thấy) |
| WiFi | `WifiManager`: đang bật, quét thấy mạng | Tự động | Ít nhất 1 mạng quét được | API chuẩn (cần quyền vị trí) |
| GPS | `LocationManager` + `GnssStatus` trong 2 phút | Tự động (đỗ ngoài trời) | Có định vị, hoặc ≥4 vệ tinh C/N0 > 20 dB-Hz | API chuẩn |
| 4G / SIM | `TelephonyManager`: trạng thái SIM, mạng | Tự động | SIM sẵn sàng, có sóng | API chuẩn; bỏ qua nếu máy không có 4G |
| USB, thẻ nhớ | `StorageManager`/`UsbManager`: cắm USB, đọc ghi thử 1 MB | Tự động | Thấy ổ, ghi đọc khớp | API chuẩn |
| Camera lùi | Khi mã số lùi (ví dụ `0:12`) báo R, hỏi bạn có thấy hình không | Cần xác nhận | Có hình | Giả định (camera FYT qua cổng AV, `CameraManager` có thể không liệt kê) |
| Cảm ứng | Lưới 8×5 ô, bạn vuốt phủ hết; thêm bài đa chạm | Tự động | Mọi ô được chạm, nhận ≥2 ngón | API chuẩn |
| Màn hình | Nền đỏ, xanh, lam, trắng, đen toàn màn | Cần xác nhận | Không điểm chết, không sọc | API chuẩn |
| Phím vô lăng, phím cứng | Màn "bấm từng phím": bắt `onKeyDown`, đồng thời xem mã `com.syu.ms` nào đổi | Bán tự động | Mỗi phím sinh một keycode hoặc một mã | Giả định (phím âm lượng có thể bị hệ thống nuốt) |
| Đèn nền (dây ILL) | Bạn bật đèn pha, app xem mã nào đổi và độ sáng màn có giảm | Bán tự động | Có mã đổi theo đèn | Giả định |
| Điện áp, ACC | Đọc mã điện áp tìm được qua Debug | Tự động | 11,5–14,8 V | Giả định về mã; ngưỡng là chuẩn ắc quy 12 V |
| Nhiệt độ CPU, RAM, bộ nhớ | `/sys/class/thermal/*/temp`, `ActivityManager.MemoryInfo`, `StatFs` | Tự động | CPU < 85 °C, còn > 10% bộ nhớ | API chuẩn; file thermal có thể bị SELinux chặn |

Với mọi dòng "Giả định", chạy màn Debug trước để tìm mã, rồi ghi vào hồ sơ như mã cửa. Môđun chẩn đoán không gửi lệnh nào vào `com.syu.ms`: nó chỉ mở app gốc bằng Intent và nghe.

## Overlay, âm báo, khởi động cùng máy, chống bị kill

Một foreground service giữ kết nối `com.syu.ms` và vẽ overlay; nó được khởi động lại ở mọi cơ hội (bật máy, thức dậy, mở app). Phần khó nhất trên FYT là chế độ ngủ khi tắt khóa: máy không tắt hẳn mà ngủ sâu, và theo cộng đồng thì nó kill các app không nằm trong danh sách của hãng.

### Overlay

- Quyền `SYSTEM_ALERT_WINDOW`, cấp một lần bằng `adb shell appops set <package> SYSTEM_ALERT_WINDOW allow` (nhanh hơn tìm trong Cài đặt FYT).
- Cửa sổ `TYPE_APPLICATION_OVERLAY`, nằm trên cùng, chiếm dải trên khoảng 25% chiều cao, nền đỏ, hình xe nhìn từ trên với cửa đang mở tô sáng, chữ "Cửa lái đang mở".
- Không chặn cảm ứng phần còn lại của màn hình (`FLAG_NOT_TOUCH_MODAL`), để vẫn dùng được bản đồ và camera lùi.
- Có nút "Tắt tiếng 60 giây". Overlay vẫn còn cho tới khi mọi cửa đóng.
- Chống nhấp nháy: chỉ hiện khi cửa mở liên tục 1,5 giây, ẩn khi đóng đủ 1 giây.

### Âm báo

- `SoundPool` hoặc `AudioTrack` phát tiếng bíp mỗi 2 giây, `AudioAttributes.USAGE_ALARM`.
- Nếu tìm được mã tốc độ: khi xe chạy trên 5 km/h bíp dồn hơn (mỗi 0,5 giây).
- Giả định cần thử: khi đang nghe radio (âm thanh analog qua MCU), kênh âm Android có thể bị tắt tiếng hoặc nhỏ. Thử với radio, Bluetooth, USB nhạc và ghi lại kết quả.

### Khởi động và sống sót

| Cơ chế | Cách làm | Trạng thái |
|---|---|---|
| Bật cùng máy | `BroadcastReceiver` cho `BOOT_COMPLETED` gọi `startForegroundService` | API chuẩn |
| Thức dậy sau khi tắt khóa | FYT ngủ sâu nên không phát lại `BOOT_COMPLETED`. Nghe thêm `SCREEN_ON`, `USER_PRESENT`, và mã ACC trong `com.syu.ms` nếu tìm được | Giả định, phải thử |
| App bị kill khi ngủ | Dùng app [FET (Fyt Extra Tool)](https://xdaforums.com/t/fet-fyt-extra-tool.4653315/) của cộng đồng XDA để khởi động app mỗi lần thức dậy | Theo cộng đồng |
| Không bị tối ưu pin | `adb shell dumpsys deviceidle whitelist +<package>` | API chuẩn |
| Service tự dậy lại | `START_STICKY`, thông báo foreground loại `specialUse` (Android 14) hoặc không loại (Android 10–11) | API chuẩn |
| `com.syu.ms` khởi động lại | `linkToDeath` trên binder; mất kết nối thì bind lại sau 1, 2, 4…30 giây và đăng ký lại mọi mã | API chuẩn |

Không sửa firmware, `config.txt` hay danh sách kill của hãng trong giai đoạn này. Nếu sau khi thử vẫn bị kill, hãy quay lại trao đổi trước khi đụng vào hệ thống.

## Phương án dự phòng: đọc serial UART (cần root)

Chỉ dùng khi `com.syu.ms` không cho bind hoặc không có mã cửa. App đọc trực tiếp luồng byte từ hộp Raise. Cách này rủi ro hơn: cổng serial đang do `com.syu.ms` giữ, mở song song có thể làm mất dữ liệu của app gốc.

Giao thức Raise bản VW (đã xác minh qua [VwRaiseCanbox](https://github.com/icarome/VwRaiseCanbox)):

- 38400 baud, 8N1.
- Khung: `0x2E` · mã chức năng · độ dài · dữ liệu · checksum. Checksum = (tổng từ mã chức năng tới hết dữ liệu) XOR `0xFF`.
- Cửa: mã `0x41`, dữ liệu `0x01, doorByte`. Bit 0 trước trái, 1 trước phải, 2 sau trái, 3 sau phải, 4 cốp, 5 phanh tay, 6 nước rửa kính, 7 dây an toàn. 1 = mở (suy từ ví dụ). Không có bit capo.
- Ví dụ tự tính: cửa trước trái mở = `2E 41 02 01 01 BA`.

Giả định phải kiểm: Raise cho Ford có dùng cùng khung này không, và cổng nào (`/dev/ttyS*`). Cách dò khi đã root:

```bash
adb shell su -c 'ls -l /dev/ttyS* /dev/ttyMT* 2>/dev/null'
adb shell su -c 'ls -l /proc/$(pidof com.syu.ms)/fd | grep tty'   # cổng com.syu.ms đang mở
adb shell su -c 'stty -F /dev/ttySX 38400 raw; timeout 10 cat /dev/ttySX | xxd'
```

Trong 10 giây đó, mở và đóng một cửa; tìm khung có byte đầu `2E` thay đổi. Nếu đọc trực tiếp làm app gốc mất dữ liệu, dừng lại: không đưa vào app. Tuyệt đối không ghi byte nào vào cổng này.

## Thiết lập dự án, cài APK, kiểm thử

Dự án Kotlin một module, build bằng Gradle trên máy tính, cài lên máy qua ADB. Phần lớn logic được kiểm trên máy tính bằng cách phát lại log CAN; chỉ phần bind, overlay và âm thanh cần ra xe.

### Thông số dự án

| Mục | Giá trị |
|---|---|
| Ngôn ngữ | Kotlin, giao diện Jetpack Compose (màn Debug, chẩn đoán, cài đặt); overlay dùng View thường cho nhẹ |
| `minSdk` | 29 (Android 10). Kiểm bằng `adb shell getprop ro.build.version.sdk` |
| `targetSdk` | 34, khai báo `foregroundServiceType="specialUse"` |
| Quyền | `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `POST_NOTIFICATIONS` |
| `<queries>` | `com.syu.ms`, `com.syu.canbus` |
| Giấy phép ký | Khóa debug của bạn; không cần khóa hệ thống FYT |

### Kết nối ADB với máy

1. Trên máy: Cài đặt → Giới thiệu → bấm 7 lần vào số bản dựng (một số firmware FYT hỏi mật khẩu; cộng đồng hay dùng `7890`, chưa xác minh cho máy bạn).
2. Bật Gỡ lỗi USB. Nếu là Android 11 trở lên, bật Gỡ lỗi không dây và ghép đôi: `adb pair <ip>:<cổng>` rồi `adb connect <ip>:<cổng>` (máy tính và head unit cùng WiFi, ví dụ phát từ điện thoại).
3. Android 10 không có Gỡ lỗi không dây: cần cáp USB có hỗ trợ OTG/host, hoặc chép APK vào USB rồi cài bằng trình quản lý file.

### Cài đặt và cấp quyền

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell appops set <package> SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +<package>
adb shell pm grant <package> android.permission.RECORD_AUDIO
adb shell pm grant <package> android.permission.ACCESS_FINE_LOCATION
adb logcat -s DoorAlert:* SyuBridge:*
```

### Kiểm thử

- **Unit test trên máy tính:** bộ giải mã hồ sơ (mảng, bit, `openValue`), máy trạng thái cảnh báo (chống nhấp nháy, tắt tiếng 60 giây), thuật toán dò 3/3.
- **Nguồn giả ****`FakeSyuSource`****:** phát lại file CSV từ màn Debug, chạy được trên emulator. Giúp sửa lỗi mà không ra xe.
- **Trên xe, theo thứ tự:**
  - Bind được `com.syu.ms`, màn Debug có dữ liệu
  - Dò xong 4 cửa + cốp (+ capo nếu có)
  - Mở từng cửa: overlay đúng cửa, bíp lặp, đóng thì tắt
  - Overlay hiện trên bản đồ, camera lùi, radio
  - Âm báo nghe được khi đang mở radio, nhạc Bluetooth
  - Khởi động lại máy: service tự chạy
  - Tắt khóa 10 phút, bật lại: service còn sống hoặc tự chạy lại
  - Chạy 1 tuần: không cảnh báo giả

## Bản app đã làm (cập nhật 2026-12-04)

Người dùng chọn làm luôn bản đầy đủ thay vì dò trên xe trước. Thay đổi so với kế hoạch ban đầu:

- **Mã cửa:** không còn "không mặc định". App dùng mặc định từ app gốc FYT cho Raise Fiesta (bảng ở mục Bối cảnh),
  đánh dấu "chưa kiểm", và màn **Cửa & hiệu chỉnh** cho kiểm/sửa/Học từng cửa ngay trên xe. Wizard 3/3 vẫn có.
- **Kết nối:** không còn bước jadx bắt buộc. Thông số Binder khớp ba nguồn; app tự kiểm lúc chạy (service tồn
  tại, DESCRIPTOR toolkit và module) và chỉ gọi `getRemoteModule`/`register`/`unregister`.
- **Quét:** module 0–17 (danh sách module từ FYTCanbusMonitor). Học nhanh/Wizard nghe module 0–17 mã 0–255
  cộng module 7 mã 256–1199; Debug nghe đủ 0–2047.
- **Bản build:** GitHub Actions build APK và đăng ở release `latest`; khóa debug cố định trong repo.
- **0.10.0 Dò góc lái (2026-12-06):** mục tiêu sau cùng là app tự vẽ vạch lùi cong theo vô lăng khi màn FYT không
  có góc lái. Checklist log tách bước vô lăng thành hết trái / hết phải / về giữa. Màn "Dò góc lái" đo 4 vị trí,
  cùng lúc nghe hộp Raise và OBD (ATMA thụ động theo dải ID + ID ứng viên 0x010…, mode 22 quét 0x3200–0x33FF,
  0xDD00–0xDD1F ở PSCM 730 / ABS 760 / RCM 737), core/SteerProbe chọn kênh đứng yên trong vị trí, trái ≠ phải,
  giữa nằm giữa. Chưa vẽ vạch cho tới khi xác nhận được nguồn góc lái.
- **0.12.0 Launcher (2026-12-10):** người dùng duyệt bản nháp (canvas https://claude.ai/artifact/FbFWchiJkwJdCTB8Q26Wgf,
  kế hoạch https://claude.ai/artifact/K22cnWR9nLJNgQVoWLt8fU). MainActivity nhận intent HOME; màn chính = LauncherScreen
  vẽ theo khung 1280×720 (tự co mật độ): thanh trạng thái chỉ icon (điều hòa: bông tuyết xanh khi AC chạy, cam khi AC
  tắt; quạt 7 vạch; ngoài trời; nước làm mát; thanh xăng xanh→vàng→cam→đỏ có vạch 10 %; ắc quy; đồng hồ bên phải;
  nút màn tối; bánh răng = Cài đặt launcher), khối xe (tốc độ + cửa, không vòng tua), lưới widget 4×3 (AppWidgetHost,
  widget YouTube Music một dòng, lối tắt Về nhà/Công ty), dock 4 app + Xiaozhi + 4 app (giữ lâu để đổi, không Zalo,
  mặc định có Cài đặt màn FYT), ngăn Tất cả app có tìm kiếm. Màn tối: nền đen, đồng hồ lớn, độ sáng cửa sổ 5 %,
  cảnh báo cửa/xăng vẫn hiện; tự bật sau N phút (mặc định tắt) hoặc phím vô lăng NIGHT_MODE. Cảnh báo xăng:
  trung vị 30 s, nói khi < 10 % và < 5 %, chỉ reset khi > 15 % (FuelMonitor trong MonitorService, cần OBD).
- **0.13.0 Bố cục 2 + gán phím (2026-12-10, bản nháp 2 trên canvas, người dùng cho viết trước, thử trên xe sau):**
  khối xe 290 | vùng bản đồ (nút Về nhà / Công ty: chạm = chỉ đường tới địa chỉ đã nhập, chưa có thì hỏi; giữ lâu = đổi;
  lưu chung AssistantPrefs) + widget Google Maps "Giao thông lân cận" | vùng nhạc 440 (ô tìm bài mở
  music.youtube.com/search trong YT Music + widget YT Music cao nhất = "Đã phát gần đây"). Mỗi vùng giữ 1 widget
  (LauncherPrefs.zones), sửa: widget mặc định / chọn khác / bỏ. Lưới 4×3 cũ thôi dùng (giữ widget Maps cũ, bỏ cái khác).
  Cỡ widget tính theo dp hệ thống; Cài đặt launcher hiện DPI, cỡ vùng, widget có vừa không (core WidgetFit).
  Gán phím: mỗi phím có chức năng BẤM và GIỮ LÂU (600 ms, KeyMapper.flush khi thiếu khung nhả), chức năng chia nhóm
  (KeyGroup): trợ lý, media, launcher (màn tối, ngăn app, sửa màn chính, cài đặt), dẫn đường (nhà, công ty, cây xăng),
  mở app bất kỳ, xe.

- **0.14.0 Bản nháp 3b, bỏ widget (2026-12-13, người dùng duyệt):** khối xe | khung "Đang phát" tự vẽ (MediaSession của mọi app
  qua quyền đọc thông báo, launcher/NowPlaying + MediaListener; ảnh bìa, thanh thời gian, lùi/phát/tiếp) + 6 nút Phát nhanh
  (core QuickPlay: link/mã playlist YT Music hoặc từ khóa; sửa trong Cài đặt launcher; phím QUICK_1..6) | 4 ô dẫn đường
  (Về nhà, Công ty hỏi địa chỉ nếu chưa có, Cây xăng, Tìm đường) + thẻ Chuyến đi (core TripMeter, TripMonitor trong
  MonitorService; km còn đi được = % xăng × bình ÷ L/100). Không ô tìm bài (khó dùng khi lái): bài khác thì nói với Xiaozhi.
  Xiaozhi thêm công cụ: play_playlist, now_playing, mute, find_nearby, save_place, screen.control; "về nhà" chưa có địa chỉ
  thì mở ô nhập (nhãn Home của Google Maps không chạy trên màn). Bỏ osmdroid và vùng widget.

## Lộ trình giao cho Claude Code và CLAUDE.md gợi ý

Giao việc theo từng giai đoạn, mỗi giai đoạn kết thúc bằng một lần thử trên xe. Giai đoạn 1 và 2 phải xong trước vì mọi thứ sau đó dựa vào mã dò được.

1. **Khảo sát máy (bạn làm, Claude Code hướng dẫn):** kéo `com.syu.ms.apk`, chạy jadx, lưu các file `com/syu/ipc/*` và kết quả `dumpsys` vào thư mục `docs/device/`. Ghi Android, MCU, loại CAN vào `docs/device/README.md`.
2. **Cầu nối + màn Debug:** lớp `SyuBridge` (bind, `linkToDeath`, bind lại), `ReadOnlySyuModule`, màn Debug, ghi log CSV. Thử: thấy dữ liệu chạy khi mở cửa.
3. **Wizard dò cửa:** tạo `door_profile.json`. Thử: đủ 4 cửa + cốp đạt 3/3.
4. **Cảnh báo:** foreground service, máy trạng thái, overlay, âm báo. Thử theo danh sách kiểm trên xe.
5. **Sống sót:** khởi động cùng máy, sau khi ngủ, thử FET nếu cần.
6. **Chẩn đoán phần cứng:** các bài API chuẩn trước, bài qua `com.syu.ms` sau khi đã dò mã.
7. **Mở rộng:** dashboard phụ dùng các mã đã đặt tên trong `labels.json`.

Câu mở đầu gợi ý cho Claude Code: "Đọc CLAUDE.md và tài liệu đặc tả. Làm giai đoạn 2. Dùng đúng các file AIDL trong docs/device/, không tự đoán."

### CLAUDE.md gợi ý

```markdown
# DoorAlert cho FYT UIS7862 (Raise, Ford Fiesta 2014)

## Mục tiêu
Cảnh báo cửa/cốp/capo mở bằng overlay + âm báo lặp cho tới khi đóng.
Có màn Debug CAN và màn chẩn đoán phần cứng.

## Luật bắt buộc
- CHỈ ĐỌC. Không bao giờ gọi IRemoteModule.cmd, không ghi vào cổng serial.
  Mọi truy cập com.syu.ms đi qua ReadOnlySyuModule.
- Không viết cứng mã cửa. Mã lấy từ door_profile.json do wizard tạo.
- AIDL lấy nguyên văn từ docs/device/ (jadx của com.syu.ms.apk trên máy thật).
  Không đổi thứ tự hàm.
- Không sửa firmware, config.txt, không yêu cầu root cho tính năng chính.
- Callback Binder chỉ đẩy vào hàng đợi; không xử lý nặng trên luồng Binder.

## Máy
- Android: (điền), SDK: (điền), MCU: (điền), loại CAN: (điền)
- Bind: (điền action/package sau khi chạy dumpsys)

## Cấu trúc
- bridge/   SyuBridge, ReadOnlySyuModule, FakeSyuSource (phát lại CSV)
- profile/  DoorProfile, wizard dò 3/3
- alert/    DoorAlertService, AlertStateMachine, OverlayController, Beeper
- debug/    màn Debug, CanLogger, labels.json
- diag/     các bài chẩn đoán, mỗi bài trả về PASS/FAIL/CONFIRM/SKIP + lý do

## Lệnh
- Build: ./gradlew assembleDebug
- Test: ./gradlew testDebugUnitTest
- Cài: adb install -r app/build/outputs/apk/debug/app-debug.apk
- Log: adb logcat -s DoorAlert:* SyuBridge:*

## Ghi chú
- Mã từ xe khác (Focus/Hiworld, 308/Raise) chỉ để tham khảo, không dùng làm mặc định.
- Ghi mọi mã đã xác minh trên xe vào docs/device/codes.md.
```

## Nguồn tham khảo

| Nguồn | Dùng cho |
|---|---|
| [Dashwheel issue #181](https://github.com/deviloufr-ai/Dashwheel/issues/181) | App bên thứ ba bind `com.syu.ms` không root; tên hàm `getRemoteModule`, `register`; mã `module:code` của Ford Focus/Hiworld; cách dò 3/3 |
| [lanceur-308](https://github.com/kylianprebost075-maker/lanceur-308) | Mã module 0, 4, 7 trên Peugeot 308 với hộp Raise |
| [VwRaiseCanbox](https://github.com/icarome/VwRaiseCanbox) | Giao thức serial Raise bản VW: khung, checksum, bit cửa, 38400 baud |
| [FYT-Launcher-Mod](https://github.com/vasyl91/FYT-Launcher-Mod) | Cách app FYT dùng `DataCanbus` và Android 10 trên UIS7862 |
| [FET (Fyt Extra Tool), XDA](https://xdaforums.com/t/fet-fyt-extra-tool.4653315/) | Khởi động app sau khi FYT thức dậy (không tải được nội dung khi viết tài liệu; cần tự đọc) |
| [FYTCanbusMonitor](https://github.com/AxesOfEvil/FYTCanbusMonitor) | Giao diện `com.syu.ipc` dịch ngược (DESCRIPTOR, số transaction, component bind), danh sách module 0–17, mã cấu hình canbus 1000–1036. Repo không có giấy phép: chỉ dùng thông tin, không chép mã |
| [FYT-Launcher-Mod](https://github.com/vasyl91/FYT-Launcher-Mod) | `com.syu.canbus` dịch ngược: mã cửa/tốc độ theo từng loại CAN (Raise Fiesta dùng Callback_0334), xác nhận lần nữa số transaction `com.syu.ipc` |
| [can2din](https://github.com/andysu/can2din) | Công cụ mở cho module CAN FYT UIS7862 (chưa đọc được, nên xem) |

Các chủ đề XDA về `com.syu.ms` và cổng serial không tải được từ máy chủ của Claude; mọi điểm dựa trên chúng đều được ghi "Theo cộng đồng" hoặc "Giả định".

