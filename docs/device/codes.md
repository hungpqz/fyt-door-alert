# Mã com.syu.ms đã xác minh trên xe (Ford Fiesta 2014, Raise)

Chỉ ghi mã đã kiểm trên CHÍNH xe này (qua màn Debug hoặc Wizard 3/3).
Mã từ xe khác (Focus/Hiworld, 308/Raise) xem SPEC.md, không chép vào đây.

| module:code | index / bit | Ý nghĩa | Giá trị | Ngày kiểm | Ghi chú |
|---|---|---|---|---|---|
| 7:0..7:5 | ints[0] | Capo, cửa lái, phụ, sau trái, sau phải, cốp | ≠0 = mở | 2026-12-04 | Người dùng xác nhận đúng hết các cửa (capo chưa chắc) |
| 0:114 | ints[0] | Điện áp ×0,1 V | 12,5 V tắt máy, 14,0 V nổ máy | 2026-12-04 | ≥ 13,2 V = máy nổ |
| 0:12 | ints[0] | Số lùi | 1 = lùi | 2026-12-04 | 0:69 đổi cùng lúc |
| 7:1019 | mảng byte | Khung thô Raise: 0x2E, lệnh, độ dài, dữ liệu, checksum | 0x20 phím, 0x24 thân xe, 0x26 đồng hồ, 0x22 cảm biến lùi | 2026-12-04 | Giải mã trong core/RaiseFrames.kt |
| 7:1005 | chuỗi | Firmware hộp | FORD-RZ-10-0032-B1 | 2026-12-04 | |
| (đèn) | | Không thấy mã nào đổi khi bật đèn | | 2026-12-04 | Cần ghi log theo checklist để kiểm lại |
| 7:1019 lệnh 0x20 | byte0 | Phím vô lăng | 1 tăng âm, 2 giảm âm, 5 trợ lý giọng nói | 2026-12-04 | 82/83/84 chưa rõ |
| 7:114 | | Vòng tua | luôn 0 kể cả khi nổ máy | 2026-12-04 | Hộp Raise này không gửi: bỏ khỏi mặc định |
| (khác) | | Phanh tay, dây an toàn, đèn, xi nhan, phanh | không có mã nào đổi | 2026-12-04 | Log checklist |
| 7:1019 lệnh 0x21 | d0..d3 | Điều hòa: d0 0x80 bật hệ thống, 0x40 máy nén AC, 0x20 gió trong, 0x02 sấy kính; d1 0x80 kính, 0x40 mặt, 0x10 chân, 4 bit thấp quạt; d2/d3 nhiệt °C×2 | E0 52 2E 2E = bật, AC, gió trong, mặt+chân, quạt 2, 23 °C | 2026-12-06 | Bài Dò mã điều hòa, giải mã trong core/Climate.kt. Bit AC 0x40 xác minh lần dò 18:59 (A0 = bật, AC tắt). Người dùng xác nhận dashboard hiện đúng |
| 7:10 / 7:11 / 7:12 / 7:15 | ints[0] | Điều hòa bật / AC / gió trong / sấy kính trước | 1 = bật | 2026-12-06 | Trùng khung 0x21 |
| 7:18 / 7:19 | ints[0] | Thổi kính / thổi mặt | 1 = có | 2026-12-06 | Thổi chân chỉ có trong khung thô |
| 7:21 | ints[0] | Nấc quạt | 0..7 | 2026-12-06 | Sấy kính tự đẩy lên 7 |
| 7:27 / 7:28 | ints[0] | Nhiệt độ trái / phải | °C × 10, bước 5 (0,5 °C) | 2026-12-06 | 230 = 23 °C, người dùng xác nhận |
| (lệnh) 7 cmd 1 | [172, phím] rồi [172, 0] | Bấm phím điều hòa (theo app gốc, màn Raise Ford Mondeo) | xem AirKeys | chưa chạy (b24, cách A) | Thử thêm cách B/C/D trong Cài đặt; nhật ký canlog/air_test_*.txt |
