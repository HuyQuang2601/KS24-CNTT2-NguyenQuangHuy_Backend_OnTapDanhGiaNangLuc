# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/showtimes/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Mỗi lần đặt vé, service khóa dòng suất chiếu bằng PESSIMISTIC_WRITE trước khi đọc và trừ available_seats. Nhờ vậy các request cùng suất chiếu được xử lý lần lượt, còn các suất khác nhau vẫn có thể xử lý song song. Đã viết test đồng thời 5 request với 4 ghế và test đồng thời có một giao dịch thanh toán lỗi; chưa chạy được vì môi trường hiện không có Maven.

### Cách bạn hoàn tác khi thanh toán lỗi

Việc trừ ghế và tạo booking nằm trong một transaction. Nếu PaymentGateway ném PaymentFailedException, exception thoát khỏi service và transaction rollback; booking chỉ được lưu sau khi thanh toán thành công nên không phát sinh vé CONFIRMED khi thanh toán bị từ chối. Test paymentFailureRollsBackSeatsAndDoesNotCreateBooking kiểm tra ghế được giữ nguyên và không có booking mới; chưa chạy được do thiếu Maven.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Trong BookingServiceTest: paymentFailureRollsBackSeatsAndDoesNotCreateBooking kiểm tra thanh toán lỗi rollback số ghế và không tạo booking; goldCustomerGetsDiscountAndCancellationReturnsSeats kiểm tra giảm 10% cho GOLD, huỷ vé trả ghế và chặn huỷ lần hai; concurrentBookingsCannotSellMoreThanAvailableSeats kiểm tra 5 request đồng thời chỉ bán đúng 4 ghế; concurrentBookingsMixedWithPaymentFailureKeepSeatCountsConsistent kiểm tra 10 lượt đặt thành công cùng một giao dịch bị từ chối, số ghế và paymentRef vẫn đúng. Chưa chạy được các test này vì lệnh Maven không có trong môi trường.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Hoàn thiện 4.1 theo đề và khung Spring Boot. | AI gợi ý 3 câu SQL và cấu trúc controller–service–repository với DTO; truy vấn fetch join để lấy phim/phòng trong transaction. | Giữ sau khi đối chiếu từng cột, điều kiện lọc/sắp xếp và cấu trúc API với đề; cần tự chạy thử trước khi nộp. |
| 2 | Hoàn thiện 4.2: bảng reviews, truy vấn thống kê và API khách hàng. | AI gợi ý ràng buộc SQL, JOIN/GROUP BY và các lớp request/response, service, controller cùng ánh xạ lỗi/validation. | Giữ sau khi đối chiếu tên cột, điều kiện nghiệp vụ, phân trang và mã lỗi với đề; cần chạy thử build và API khi môi trường Maven sẵn sàng. |
| 3 | Hoàn thiện 4.3, xử lý đặt vé đồng thời, thanh toán lỗi và huỷ vé. | AI gợi ý khóa bi quan trên dòng suất chiếu, transaction cho thao tác đặt vé, rollback khi cổng thanh toán ném lỗi, cùng test song song. | Giữ khóa theo suất chiếu để tuần tự hoá các lượt đặt trên cùng suất; thêm test cạnh tranh, test rollback và test đồng thời có thanh toán lỗi để kiểm tra. Bổ sung CHECK ghế không âm và API huỷ theo phần nâng cao. Chưa chạy test vì thiếu Maven. |
