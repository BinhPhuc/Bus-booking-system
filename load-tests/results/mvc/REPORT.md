# Đo tải trước và sau khi chuyển sang Controller → Service → Repository

Ngày 13/12/2026, đo lại hai bản JAR trên cùng máy. Bản trước là `079c111` trên `dev`, bản sau là `7c1551f` trên `refactor/simplify-mvc-architecture`. Hai bản có cùng API phân trang, cache, giới hạn đặt vé và hàng đợi email. Bộ số liệu này dùng để kiểm tra ảnh hưởng của việc thay đổi cấu trúc mã, truy vấn tìm chuyến và cách ghi số ghế.

## Kết quả chính

- **Đọc chuyến** — Cả bốn mức tải đều không có lỗi. Với 100 người dùng tìm chuyến, p95 của cả hai bản là 2 ms. RPS tăng từ 230,33 lên 231,24.
- **Đặt cùng một chuyến** — Với 100 người dùng, p95 riêng của `POST /api/bookings` tăng từ 190 lên 210 ms. Với 400 người dùng, hơn một nửa yêu cầu đặt vé bị từ chối ở cả hai bản. Số ghế vẫn đúng trên toàn bộ dữ liệu sau mỗi mức tải.
- **Đăng ký** — Cả hai bản trả `201` cho mọi yêu cầu khi Mailpit hoạt động và khi SMTP treo. Số thư tồn đọng tăng ngay cả khi Mailpit hoạt động.

Ba lượt đo cho mỗi mức tải chỉ cho thấy kết quả trong môi trường này. Chênh lệch nhỏ giữa hai bản chưa đủ để kết luận refactor làm hệ thống nhanh hơn hay chậm hơn.

## So sánh theo mức tải

Mỗi ô là trung vị của ba lượt đo 60 giây, bỏ lượt làm nóng 15 giây. RPS tính tất cả phản hồi, gồm cả lỗi. p95 là thời gian phản hồi tính bằng mili giây. Tỷ lệ lỗi của mỗi lượt bằng số yêu cầu lỗi chia cho số yêu cầu hoàn thành. Dòng tổng `Aggregated` của Locust gồm cả đọc và ghi khi kịch bản có nhiều loại yêu cầu.

| Kịch bản | Người dùng | RPS trước | RPS sau | p95 trước | p95 sau | Lỗi trước (%) | Lỗi sau (%) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `read_unfiltered` | 1 | 2,49 | 2,48 | 4 | 4 | 0,00 | 0,00 |
| `read_unfiltered` | 5 | 12,54 | 12,41 | 3 | 3 | 0,00 | 0,00 |
| `read_search` | 20 | 48,51 | 48,57 | 3 | 3 | 0,00 | 0,00 |
| `read_search` | 100 | 230,33 | 231,24 | 2 | 2 | 0,00 | 0,00 |
| `hot_trip` | 20 | 48,22 | 48,11 | 10 | 10 | 0,00 | 0,00 |
| `hot_trip` | 100 | 191,76 | 192,76 | 180 | 190 | 0,15 | 0,16 |
| `hot_trip` | 400 | 508,43 | 508,33 | 540 | 540 | 34,33 | 34,22 |
| `register_smtp_ok` | 20 | 40,33 | 40,42 | 130 | 130 | 0,00 | 0,00 |
| `register_smtp_hang` | 20 | 40,70 | 40,79 | 130 | 120 | 0,00 | 0,00 |

### Chi tiết theo yêu cầu

Các cột có cùng cách tính như bảng trên. Mỗi chỉ số lấy trung vị riêng, nên tổng RPS các dòng có thể khác RPS toàn kịch bản. Hai kịch bản đăng ký chỉ gọi `POST /api/auth/register`.

| Kịch bản | Người dùng | Yêu cầu | RPS trước | RPS sau | p95 trước | p95 sau | Lỗi trước (%) | Lỗi sau (%) |
| --- | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `read_unfiltered` | 1 | `GET /api/trips` | 1,79 | 1,96 | 3 | 4 | 0,00 | 0,00 |
| `read_unfiltered` | 1 | `GET /api/trips/{id}` | 0,70 | 0,57 | 4 | 4 | 0,00 | 0,00 |
| `read_unfiltered` | 5 | `GET /api/trips` | 9,42 | 9,28 | 2 | 3 | 0,00 | 0,00 |
| `read_unfiltered` | 5 | `GET /api/trips/{id}` | 3,16 | 3,22 | 3 | 3 | 0,00 | 0,00 |
| `read_search` | 20 | `GET /api/trips/{id}` | 11,88 | 12,32 | 2 | 2 | 0,00 | 0,00 |
| `read_search` | 20 | `GET /api/trips?origin&destination&date` | 36,76 | 36,25 | 3 | 3 | 0,00 | 0,00 |
| `read_search` | 100 | `GET /api/trips/{id}` | 57,91 | 57,66 | 2 | 2 | 0,00 | 0,00 |
| `read_search` | 100 | `GET /api/trips?origin&destination&date` | 173,98 | 173,57 | 3 | 2 | 0,00 | 0,00 |
| `hot_trip` | 20 | `GET /api/trips/{id} (during hot trip)` | 9,75 | 9,72 | 2 | 2 | 0,00 | 0,00 |
| `hot_trip` | 20 | `POST /api/bookings (hot trip)` | 38,57 | 38,49 | 11 | 11 | 0,00 | 0,00 |
| `hot_trip` | 100 | `GET /api/trips/{id} (during hot trip)` | 45,95 | 45,87 | 2 | 2 | 0,00 | 0,00 |
| `hot_trip` | 100 | `POST /api/bookings (hot trip)` | 145,81 | 146,35 | 190 | 210 | 0,19 | 0,21 |
| `hot_trip` | 400 | `GET /api/trips/{id} (during hot trip)` | 183,21 | 183,16 | 4 | 4 | 0,00 | 0,00 |
| `hot_trip` | 400 | `POST /api/bookings (hot trip)` | 325,32 | 325,16 | 540 | 550 | 53,67 | 53,46 |

[Số liệu từng lượt](runs.csv) lấy từ bảng tổng kết cuối tiến trình Locust, gồm số yêu cầu, số lỗi, RPS và p95. `before` và `after` tương ứng hai bản JAR. `run=0` là lượt làm nóng, `run=1,2,3` là các lượt đo. Khi cộng số yêu cầu chỉ lấy dòng `Aggregated` hoặc các dòng chi tiết để tránh đếm hai lần.

## Kiểm tra tính đúng

### Ghế và vé

Mỗi mức tải đặt vé kết thúc bằng một truy vấn kiểm tra toàn bộ 100.005 chuyến. Điều kiện cần giữ là `available_seats >= 0` và `available_seats + SUM(quantity của vé CONFIRMED) = seat_capacity`. Một vé trong kịch bản này chiếm một ghế. Số vé dưới đây cộng dồn trên chuyến thử nghiệm, kể cả các lượt làm nóng.

| Sau mức tải | Vé trước | Vé sau | Chuyến lệch ghế trước | Chuyến lệch ghế sau |
| --- | ---: | ---: | ---: | ---: |
| 20 người dùng | 7.452 | 7.445 | 0 | 0 |
| 100 người dùng | 34.280 | 34.328 | 0 | 0 |
| 400 người dùng | 63.832 | 63.945 | 0 | 0 |

Đối chiếu số liệu từ `/actuator/prometheus` với Locust và PostgreSQL sau cả ba mức tải đặt vé, gồm cả lượt làm nóng.

| Chỉ số cộng dồn | Trước | Sau |
| --- | ---: | ---: |
| `POST /api/bookings` trả `201` | 63.832 | 63.945 |
| `POST /api/bookings` trả `503` | 33.510 | 33.403 |
| `booking_concurrency_rejected_total` | 33.510 | 33.403 |
| `hikaricp_connections_timeout_total` | 0 | 0 |
| Thời gian trung bình lấy khóa chuyến khi đặt vé (ms) | 28,03 | 27,60 |

Số phản hồi `201` khớp với số vé đã ghi. Cuối phép đo, không có vé `CONFIRMED` nào có số lượng không dương hoặc tổng tiền khác đơn giá nhân số lượng. Số `503` khớp với số yêu cầu bị [bộ giới hạn đồng thời](../../../src/main/java/com/example/busbooking/filter/BookingConcurrencyLimiter.java) từ chối sau khi chờ hết 500 ms. Đây là giới hạn đáng chú ý ở mức 400 người dùng. Tỷ lệ lỗi tổng thấp hơn tỷ lệ lỗi đặt vé vì các yêu cầu đọc chi tiết chuyến khác đều thành công. Thời gian lấy khóa tính từ tổng thời gian chia cho số lần gọi của `booking_trip_lock_wait_seconds` với `operation="create"`.

### Đăng ký và gửi email

Số liệu cộng dồn cả lượt làm nóng. Sau lượt Mailpit, giữ nguyên database và thay máy chủ SMTP bằng tiến trình nhận kết nối nhưng không phản hồi.

| Mốc kiểm tra | Trước | Sau |
| --- | ---: | ---: |
| Đăng ký thành công khi dùng Mailpit | 7.781 | 7.828 |
| Thư còn chờ tại thời điểm kiểm tra sau lượt Mailpit | 3.503 | 3.525 |
| Đăng ký thành công trong thời gian SMTP treo | 7.875 | 7.915 |
| Tổng tài khoản mới chờ xác minh cuối phép đo | 15.656 | 15.743 |
| Số dòng `email_verifications` cuối phép đo | 15.656 | 15.743 |
| Số dòng `email_outbox` cuối phép đo | 11.337 | 11.431 |

Ở cả hai bản, số tài khoản chờ xác minh bằng số HTTP `201` khi đăng ký. Mỗi tài khoản có một dòng xác minh. Truy vấn cuối không tìm thấy tài khoản nào vừa thiếu mã băm OTP vừa thiếu yêu cầu gửi trong outbox. Bộ đếm `email_outbox_deliveries_total` ghi nhận lần lượt 4.319 và 4.312 lượt gửi thành công tính đến thời điểm đọc bộ đếm trong kịch bản SMTP treo. Worker vẫn xử lý một số thư trong khoảng từ lúc kiểm tra database đến khi dừng Mailpit.

Mailpit báo đang giữ 1.131 và 1.150 thư lúc chuyển kịch bản. Không có đối chiếu từng thư với từng địa chỉ. Số lần worker báo gửi thành công chỉ cho biết kết quả gọi SMTP.

## Cách đo và giới hạn

1. Build hai bản bằng `./mvnw -DskipTests clean package` trên Java 21.0.11. Chạy một JVM cho mỗi bản với `-Xms256m -Xmx1024m -Duser.timezone=UTC`. Mỗi bên dùng riêng PostgreSQL 16.16, Redis 8.4.10 và Mailpit 1.35.0 trong Podman. Máy có Intel Core i5-12400F, 6 nhân vật lý, 12 CPU logic và 31 GiB RAM. JVM và Locust của bản trước dùng CPU 0–3, bản sau dùng CPU 4–7. Hai bên chạy song song, chia sẻ máy chủ và ổ đĩa. Các container hạ tầng không bị giới hạn CPU riêng.
2. Áp dụng Flyway, chạy [script tạo dữ liệu](../../datasets/seed_large_dataset.sh) với [SQL mặc định](../../datasets/large_dataset.sql), sao chép bằng `pg_dump` và `pg_restore` sang database thứ hai rồi chạy `ANALYZE` ở cả hai bên. Mỗi bản bắt đầu với 500 tài khoản, 300 tuyến, 100.005 chuyến và 284.940 vé. Dùng [token thử nghiệm](../../scripts/make_tokens.py) cho luồng đặt vé. Giữ nguyên dữ liệu và JVM giữa các lượt, không khởi động lại ứng dụng.
3. Giữ pool 10 kết nối, giới hạn 6 thao tác ghi vé đồng thời, chờ tối đa 500 ms. Bật worker gửi email, nâng giới hạn đăng ký lên 1.000.000 yêu cầu/phút cho phép đo. Locust 2.47.0 chạy trên Python 3.13.11, tăng số người dùng mỗi giây theo `min(users, max(5, users // 10))`, chờ 0,2–0,6 giây giữa hai tác vụ và dùng `--stop-timeout 5`. Thứ tự chạy theo bảng trên.
4. [Đọc không lọc](../../scripts/get_trip_locust.py) và [tìm theo điểm đi, điểm đến, ngày](../../scripts/search_trips_locust.py) chọn danh sách và chi tiết theo trọng số 3:1. [Kiểm tra phân trang](../../scripts/trip_page.py) dùng `page=0&limit=20`. [Kịch bản đặt vé](../../scripts/hot_trip_booking_locust.py) dùng 80% người dùng đặt cùng một chuyến và 20% đọc chi tiết chuyến khác. [Kịch bản đăng ký](../../scripts/register_locust.py) dùng Mailpit trước, sau đó thay bằng [SMTP nhận kết nối nhưng không trả lời](../../scripts/smtp_blackhole.py).
5. Các mức tải theo [baseline pha 2](../phase2_baseline/REPORT.md) và [notebook](../../notebook/busbooking-kaggle-cpu-test-phase2.ipynb). Baseline Kaggle dùng phần cứng khác và API cũ chưa phân trang. Vì vậy các cột trước và sau đều lấy từ lần chạy cục bộ này. Dữ liệu đầu vào và cấu hình giống nhau, thứ tự các yêu cầu ngẫu nhiên có thể khác.

**Chưa đo** — CPU và RAM theo từng lượt, phân vị thời gian chờ khóa, độ trễ đến khi người dùng nhận thư, tải hủy vé, tác động của nginx và hai backend cùng phục vụ một database. RPS đăng ký phản ánh tốc độ nhận yêu cầu và ghi hàng đợi. Phép đo này không xác định công suất gửi email thực tế.
