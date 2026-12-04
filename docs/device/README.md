# Thông tin máy (điền sau khi khảo sát, GĐ0)

Claude Code đọc file này trước khi đụng vào `SyuIpcSpec.kt`. Điền bằng kết quả THẬT từ máy.

## Máy
| Mục | Giá trị | Lệnh lấy |
|---|---|---|
| Android | (điền) | `adb shell getprop ro.build.version.release` |
| SDK | (điền) | `adb shell getprop ro.build.version.sdk` |
| Bản MCU | (điền) | Cài đặt → Thông tin máy |
| Loại CAN đang chọn | (điền) | Cài đặt → Thông tin xe / Canbus |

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

Khi đủ, điền các giá trị này vào `app/src/main/java/com/fytcan/dooralert/bridge/SyuIpcSpec.kt`.
