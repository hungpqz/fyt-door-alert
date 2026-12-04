# Mã com.syu.ms đã xác minh trên xe (Ford Fiesta 2014, Raise)

Chỉ ghi mã đã kiểm trên CHÍNH xe này (qua màn Debug hoặc Wizard 3/3).
Mã từ xe khác (Focus/Hiworld, 308/Raise) xem SPEC.md, không chép vào đây.

| module:code | index / bit | Ý nghĩa | Giá trị | Ngày kiểm | Ghi chú |
|---|---|---|---|---|---|
| 7:0..7:5 | ints[0] | Capo, cửa lái, phụ, sau trái, sau phải, cốp | ≠0 = mở | 2026-12-04 | Người dùng xác nhận đúng hết các cửa (capo chưa chắc) |
| 0:114 | ints[0] | Điện áp ×0,1 V | 118–121 khi tắt máy | 2026-12-04 | "có vẻ đúng" |
| 0:12 | ints[0] | Số lùi | 1 = lùi | 2026-12-04 | 0:69 đổi cùng lúc |
| 7:1019 | mảng byte | Khung thô Raise: 0x2E, lệnh, độ dài, dữ liệu, checksum | 0x20 phím, 0x24 thân xe, 0x26 đồng hồ, 0x22 cảm biến lùi | 2026-12-04 | Giải mã trong core/RaiseFrames.kt |
| 7:1005 | chuỗi | Firmware hộp | FORD-RZ-10-0032-B1 | 2026-12-04 | |
| (đèn) | | Không thấy mã nào đổi khi bật đèn | | 2026-12-04 | Cần ghi log theo checklist để kiểm lại |
