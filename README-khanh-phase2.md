# Cải tiến hệ thống đặt vé xe — Pha 2

Báo cáo này trình bày ba cải tiến của Khánh: chống đặt vé trùng, truy vết request và quan sát metric, giới hạn request xác thực dùng Redis.

## Chống đặt vé trùng khi gửi lại yêu cầu

**Vấn đề trước cải tiến:** Khi client mất kết nối sau khi server tạo booking nhưng trước khi nhận được phản hồi, client có thể gửi lại yêu cầu. Hệ thống có thể tạo thêm booking và trừ ghế lần nữa.

**Phương pháp:** Client gửi `Idempotency-Key` cho mỗi lần đặt vé và dùng lại khóa cùng nội dung khi retry. Backend lưu khóa theo người dùng; cùng khóa và cùng nội dung trả booking đã có. Cùng khóa nhưng khác nội dung bị từ chối.

**Kết quả chức năng:** Test tích hợp gửi hai request giống nhau và nhận cùng một booking; database chỉ có một booking và ghế chỉ bị trừ một lần. Tái sử dụng khóa với nội dung khác nhận `409`.

## Truy vết request và quan sát hệ thống

**Vấn đề trước cải tiến:** Khó tìm các dòng log thuộc cùng request và khó nhận biết hệ thống chậm ở endpoint nào hoặc pool database có đang chờ kết nối hay không.

**Phương pháp:** Mỗi request có `X-Correlation-ID` trong response và log JSON. Log che các trường nhạy cảm như mật khẩu, token và OTP. Prometheus thu metric từ backend; dashboard Grafana tổng hợp RPS, p95, lỗi 5xx và trạng thái connection pool.

**Kết quả chức năng:** Có thể tìm log request theo `correlationId`. Dashboard có năm panel: request rate theo route, p95, tỷ lệ 5xx, kết nối đang dùng/rảnh và kết nối đang chờ/giới hạn pool.

