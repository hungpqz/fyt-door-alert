# Thông tin máy (điền sau khi khảo sát, GĐ0)

Ghi lại thông tin máy thật ở đây. Không bắt buộc để chạy app (app tự kiểm DESCRIPTOR lúc chạy), nhưng nên làm một lần.

## Máy
| Mục | Giá trị | Lệnh lấy |
|---|---|---|
| Android | (điền) | `adb shell getprop ro.build.version.release` |
| SDK | (điền) | `adb shell getprop ro.build.version.sdk` |
| Bản MCU | (điền) | Cài đặt → Thông tin máy |
| Loại CAN đang chọn | (điền) | Cài đặt → Thông tin xe / Canbus |

## Đối chiếu nhanh (đủ cho GĐ0)
`SyuIpcSpec.kt` đã điền sẵn giá trị khớp ba nguồn (FYTCanbusMonitor, FYT-Launcher-Mod, Dashwheel #181). Muốn xác nhận trên máy bạn:

```bash
# 1) Service và action: phải thấy com.syu.ms/app.ToolkitService với action com.syu.ms.toolkit
adb shell dumpsys package com.syu.ms | grep -B2 -A6 -i toolkit
```
2) Kéo APK, chạy jadx (lệnh ở mục dưới), rồi:
```bash
grep -rn "DESCRIPTOR =\|TRANSACTION_" docs/device/syu_ms_src | grep -i "com/syu/ipc"
```
Giá trị mong đợi:

| Interface | DESCRIPTOR | TRANSACTION |
|---|---|---|
| IRemoteToolkit | `com.syu.ipc.IRemoteToolkit` | getRemoteModule = 1 |
| IRemoteModule | `com.syu.ipc.IRemoteModule` | cmd = 1 (không bao giờ gọi), get = 2, register = 3, unregister = 4 |
| IModuleCallback | `com.syu.ipc.IModuleCallback` | update = 1 |

Khác ở đâu thì sửa số đó trong `SyuIpcSpec.kt` và build lại. Lúc chạy, app tự kiểm DESCRIPTOR của từng binder và từ chối nếu không khớp.

## Lấy giao diện com.syu.ms bằng jadx
```bash
adb shell pm path com.syu.ms                       # ví dụ package:/system/app/.../base.apk
adb pull <đường-dẫn> docs/device/com.syu.ms.apk    # (file .apk bị .gitignore bỏ qua)
jadx -d docs/device/syu_ms_src docs/device/com.syu.ms.apk
grep -rn "DESCRIPTOR\|TRANSACTION_" docs/device/syu_ms_src | grep -i ipc > docs/device/transactions.txt
adb shell dumpsys package com.syu.ms > docs/device/dumpsys_syu_ms.txt
```
Cài jadx: https://github.com/skylot/jadx/releases (hoặc `brew install jadx`).

Sau đó chép các file interface đã dịch ngược (thường trong `com/syu/ipc/`) vào
`docs/device/ipc/` để làm bằng chứng, và ghi lại bên dưới.

## Kết quả (điền)
- Action bind service: (điền, từ dumpsys)
- DESCRIPTOR IRemoteToolkit: (điền)
- DESCRIPTOR IRemoteModule: (điền)
- DESCRIPTOR IModuleCallback: (điền)
- TRANSACTION_getRemoteModule = (điền)
- TRANSACTION_register = (điền)
- TRANSACTION_unregister = (điền)
- TRANSACTION_cmd = (điền, để biết số nào TUYỆT ĐỐI không gọi)
- IModuleCallback TRANSACTION_update = (điền)

Nếu khác với `SyuIpcSpec.kt`, sửa ở đó.
