# Chỗ đặt AIDL thật của com.syu.ms (tùy chọn)

Mặc định app KHÔNG dùng AIDL: nó gọi `IBinder.transact` tay, với mọi số transaction
nằm trong `app/src/main/java/com/fytcan/dooralert/bridge/SyuIpcSpec.kt`
(đã điền theo FYTCanbusMonitor, chờ đối chiếu trên máy).

Nếu muốn dùng AIDL sinh code, chép NGUYÊN VĂN các interface lấy bằng jadx từ
`com.syu.ms.apk` trên chính máy của bạn vào thư mục này (giữ đúng package
`com.syu.ipc`, đúng thứ tự hàm). Thứ tự hàm quyết định số transaction: sai thứ tự
có thể gọi nhầm `cmd` (ghi lệnh).

Bản cộng đồng để tham khảo nằm ở `docs/device/aidl-community/` (đuôi .txt để không
bị build). Đừng chép bản cộng đồng vào đây khi chưa đối chiếu với jadx.

Dù dùng cách nào, mọi truy cập vẫn phải đi qua `ReadOnlySyuModule`.
