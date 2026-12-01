# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/movies/{id}/showtimes
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Tôi dùng khoá bi quan (PESSIMISTIC_WRITE / `SELECT ... FOR UPDATE`) trên đúng dòng suất chiếu
(`ShowtimeRepository.findByIdForUpdate`) trong một transaction. Nhờ vậy các request đặt cùng một suất
bị tuần tự hoá: mỗi request đọc `available_seats`, so với `quantity` rồi mới trừ ghế, nên không thể hai
request cùng thấy còn ghế và cùng trừ. Tôi chọn khoá bi quan thay vì kiểm tra rồi update thường vì cách
kia vẫn có khe hở tranh chấp (lost update). Ngoài ra `schema.sql` có thêm ràng buộc
`CHECK (available_seats >= 0)` để cơ sở dữ liệu tự chặn ghế âm như một lớp bảo hiểm cuối.
Đã kiểm chứng bằng `BookingConcurrencyTest`: 20 luồng tranh 10 ghế thì đúng 10 thành công, 10 nhận 409,
ghế còn lại bằng 0; test cũng kiểm tra bất biến "ghế ban đầu = ghế còn lại + số vé CONFIRMED mới".

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ thao tác đặt vé nằm trong một `@Transactional` đang giữ khoá dòng suất chiếu. Service kiểm tra
đủ ghế, gọi `PaymentGateway.charge(...)`; chỉ khi charge thành công mới trừ `available_seats` và lưu vé
CONFIRMED. Nếu cổng ném `PaymentFailedException`, exception lan ra ngoài và transaction rollback nên
không có thay đổi nào được ghi (không trừ ghế, không có vé CONFIRMED), `available_seats` giữ nguyên.
`GlobalExceptionHandler` bắt `PaymentFailedException` và trả 402 PAYMENT_FAILED. Đã kiểm chứng bằng
`BookingApiTest.thanhToanBiTuChoiThiHoanTacDuLieu` (đặt 5 vé giá 250.000 = 1.250.000 đồng vượt hạn mức
1.000.000): nhận 402, số ghế và số vé CONFIRMED không đổi.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

`BookingApiTest` (MockMvc, gọi API thật):
- `datVeHopLeGhiDungDuLieu`: đặt 2 vé trả 201, totalAmount = 160.000, status CONFIRMED, có paymentRef, trừ đúng 2 ghế.
- `khachGoldDuocGiam5PhanTram`: khách GOLD được giảm 5% làm tròn xuống (75.000 -> 71.250).
- `duLieuDatVeSaiTra400`: quantity 0 và 6, thiếu customerId đều trả 400 VALIDATION_FAILED đúng trường.
- `khachHoacSuatChieuKhongTonTaiTra404`: customer/showtime không tồn tại trả 404 NOT_FOUND.
- `khongDuGheTra409`: suất hết ghế trả 409 NOT_ENOUGH_SEATS, dữ liệu không đổi.
- `thanhToanBiTuChoiThiHoanTacDuLieu`: thanh toán bị từ chối trả 402 PAYMENT_FAILED và hoàn tác ghế/vé.
- `datDungBangSoGheConLai`: đặt đúng bằng số ghế còn lại thành công; đặt thêm trả 409.
- `huyVeTraLaiGhe`: huỷ vé CONFIRMED trả 200, status CANCELLED và trả lại ghế.
- `huyVeSaiTrangThai`: huỷ vé không CONFIRMED trả 409 INVALID_STATE, vé không tồn tại trả 404.

`BookingConcurrencyTest` (gọi service từ nhiều luồng, có CountDownLatch để cùng xuất phát):
- `nhieuLuongCungDatMotSuatKhongBanVuot`: 20 luồng tranh 10 ghế -> đúng 10 thành công, 10 bị 409, không bán vượt, ghế không âm.
- `nhieuLuongLanThanhToanLoiDuLieuVanDung`: trộn request 1 vé (thành công) và 5 vé (bị cổng từ chối); mã kết quả đúng, dữ liệu vé/ghế vẫn khớp và mọi vé CONFIRMED đều có paymentRef.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách chống bán vượt ghế khi đặt đồng thời | Gợi ý nhiều cách: khoá lạc quan `@Version`, khoá bi quan `SELECT ... FOR UPDATE`, hay `UPDATE ... WHERE available_seats >= :q` | Giữ khoá bi quan trên dòng suất chiếu; bỏ khoá lạc quan vì với đặt vé cần chặn hẳn tại thời điểm đọc, và đã kiểm chứng bằng test đồng thời 20 luồng |
| 2 | Hoàn tác khi thanh toán lỗi | Đặt toàn bộ trong `@Transactional`, để `PaymentFailedException` rollback, handler trả 402 | Giữ; bổ sung test đặt 5 vé vượt hạn mức để chứng minh ghế và vé không đổi |
| 3 | Khi nào nên trừ ghế so với lúc gọi thanh toán | Có thể trừ trước hoặc sau khi charge miễn giữ khoá | Giữ hướng kiểm tra đủ ghế -> charge -> trừ ghế trong cùng transaction đang giữ khoá; kiểm chứng lại bằng cả test đồng thời lẫn thanh toán lỗi |
