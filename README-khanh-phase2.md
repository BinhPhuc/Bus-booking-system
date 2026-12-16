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

## Giới hạn request xác thực qua nhiều backend

**Vấn đề trước cải tiến:** Mỗi backend có bộ đếm riêng nên hai instance có thể cho phép gần gấp đôi số request. Qua nginx, ứng dụng có thể chỉ thấy IP của proxy và gộp nhiều client thành một địa chỉ.

**Phương pháp:** nginx ghi đè `X-Forwarded-For` bằng IP client mà nó nhận được. Hai backend dùng Redis chung để đếm theo IP và endpoint. Lua script tăng bộ đếm và đặt TTL nguyên tử; Circuit Breaker ngăn backend tiếp tục chờ Redis khi Redis lỗi hoặc chậm liên tục.

**Kết quả chức năng:** Mặc định login cho phép 10 request mỗi IP trong 60 giây; request thứ 11 nhận `429`. Redis lỗi hoặc Circuit Breaker mở thì endpoint bị giới hạn trả `503` kèm `Retry-After: 5`.

## Sơ đồ hệ thống

![Sơ đồ tuần tự request qua nginx và bộ giới hạn Redis](docs/images/phase2-rate-limit-sequence.svg)

## Cơ sở của kết quả

Thư mục [`load-tests/results/improvement`](load-tests/results/improvement) hiện không có bộ benchmark riêng cho ba cải tiến trong báo cáo. Vì vậy kết quả ở trên là hành vi chức năng từ test/cấu hình và demo; báo cáo không gán số đo tải cho chúng.
