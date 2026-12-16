# B1 · Email OTP và outbox

20 người đăng ký khi SMTP nhận thư rồi treo ở bước chào. Khôi phục SMTP và theo dõi hàng đợi tối đa 600 giây mỗi giai đoạn. Hạn mức đăng ký được nâng như nhau lên 1.000.000/phút.

- outbox · `25d7214` → `3c52abe`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

Hai chế độ SMTP dùng dữ liệu và worker riêng. Thời gian gửi tính từ lúc bắt đầu đăng ký tới khi SMTP thử nghiệm nhận thư. Sau tối đa 600 giây, queued_unreceived là thư chưa nhận còn trong hàng đợi, missing là thư chưa nhận và không còn trong hàng đợi. Chỉ đọc drain_seconds khi drain_completed là true. Bản đồng bộ có thể tạo tài khoản dù trả 503.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| outbox | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| outbox | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| outbox | bus-mixed-v1 | 20 | ALL | ok_rps | 53.1658 | 53.2198 | 0.0539 |
| outbox | bus-mixed-v1 | 20 | ALL | p95_ms | 36.91 | 39.87 | 2.96 |
| outbox | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 36.91 | 39.87 | 2.96 |
| outbox | bus-mixed-v1 | 20 | ALL | rps | 53.1658 | 53.2198 | 0.0539 |
| outbox | bus-mixed-v1 | 20 | ALL | selects_per_req | 2.8852 | 2.9941 | 0.1089 |
| outbox | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| outbox | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| outbox | bus-mixed-v1 | 100 | ALL | ok_rps | 251.8148 | 252.3418 | 0.5269 |
| outbox | bus-mixed-v1 | 100 | ALL | p95_ms | 121.47 | 117.6 | -3.87 |
| outbox | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 121.47 | 117.6 | -3.87 |
| outbox | bus-mixed-v1 | 100 | ALL | rps | 251.8148 | 252.3418 | 0.5269 |
| outbox | bus-mixed-v1 | 100 | ALL | selects_per_req | 2.8882 | 2.9806 | 0.0924 |
| outbox | bus-mixed-v1 | 400 | ALL | error_pct | 3.4977 | 3.6888 | 0.1911 |
| outbox | bus-mixed-v1 | 400 | ALL | http_503_pct | 3.4977 | 3.6888 | 0.1911 |
| outbox | bus-mixed-v1 | 400 | ALL | ok_rps | 248.7108 | 244.067 | -4.6438 |
| outbox | bus-mixed-v1 | 400 | ALL | p95_ms | 1900.6 | 1560.73 | -339.87 |
| outbox | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 1925.72 | 1543.54 | -382.18 |
| outbox | bus-mixed-v1 | 400 | ALL | rps | 257.7253 | 250.2284 | -7.4969 |
| outbox | bus-mixed-v1 | 400 | ALL | selects_per_req | 2.4759 | 2.4582 | -0.0178 |
| outbox | smtp_ok | 20 | ALL | error_pct | 0 | 0 | 0 |
| outbox | smtp_ok | 20 | ALL | http_201 | 1675 | 1706 | 31 |
| outbox | smtp_ok | 20 | ALL | http_503 | 0 | 0 | 0 |
| outbox | smtp_ok | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| outbox | smtp_ok | 20 | ALL | ok_rps | 27.841 | 28.3535 | 0.5125 |
| outbox | smtp_ok | 20 | ALL | p95_ms | 510.34 | 517.27 | 6.93 |
| outbox | smtp_ok | 20 | ALL | p95_ok_ms | 510.34 | 517.27 | 6.93 |
| outbox | smtp_hang | 20 | ALL | error_pct | 100 | 0 | -100 |
| outbox | smtp_hang | 20 | ALL | http_201 | 0 | 1766 | 1766 |
| outbox | smtp_hang | 20 | ALL | http_503 | 220 | 0 | -220 |
| outbox | smtp_hang | 20 | ALL | http_503_pct | 100 | 0 | -100 |
| outbox | smtp_hang | 20 | ALL | ok_rps | 0 | 29.3447 | 29.3447 |
| outbox | smtp_hang | 20 | ALL | p95_ms | 5720.46 | 462.28 | -5258.18 |
| outbox | smtp_hang | 20 | ALL | p95_ok_ms | — | 462.28 | — |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| outbox | common_20 | verified | true | true |
| outbox | common_20 | seat_mismatches | 0 | 0 |
| outbox | common_20 | pending | 0 | 0 |
| outbox | common_20 | created | 941 | 943 |
| outbox | common_20 | cancelled | 941 | 943 |
| outbox | common_20 | http_books | 941 | 943 |
| outbox | common_20 | http_cancels | 941 | 943 |
| outbox | common_20 | accounts | 471 | 473 |
| outbox | common_20 | http_accounts | 471 | 473 |
| outbox | common_20 | queued | 0 | 0 |
| outbox | common_20 | missing_receipts | 0 | 0 |
| outbox | common_20 | duplicate_receipts | 0 | 0 |
| outbox | common_100 | verified | true | true |
| outbox | common_100 | seat_mismatches | 0 | 0 |
| outbox | common_100 | pending | 0 | 0 |
| outbox | common_100 | created | 4009 | 4000 |
| outbox | common_100 | cancelled | 4009 | 4000 |
| outbox | common_100 | http_books | 4009 | 4000 |
| outbox | common_100 | http_cancels | 4009 | 4000 |
| outbox | common_100 | accounts | 2043 | 2041 |
| outbox | common_100 | http_accounts | 2043 | 2041 |
| outbox | common_100 | queued | 0 | 0 |
| outbox | common_100 | missing_receipts | 0 | 0 |
| outbox | common_100 | duplicate_receipts | 0 | 0 |
| outbox | common_400 | verified | false | false |
| outbox | common_400 | seat_mismatches | 0 | 0 |
| outbox | common_400 | pending | 75 | 55 |
| outbox | common_400 | created | 2808 | 2912 |
| outbox | common_400 | cancelled | 2733 | 2857 |
| outbox | common_400 | http_books | 2808 | 2912 |
| outbox | common_400 | http_cancels | 2733 | 2857 |
| outbox | common_400 | accounts | 2312 | 2356 |
| outbox | common_400 | http_accounts | 2312 | 2356 |
| outbox | common_400 | queued | 0 | 0 |
| outbox | common_400 | missing_receipts | 0 | 0 |
| outbox | common_400 | duplicate_receipts | 0 | 0 |
| outbox | ok | accounts | 5328 | 5370 |
| outbox | ok | http_201 | 5328 | 5370 |
| outbox | ok | accounts_minus_201 | 0 | 0 |
| outbox | ok | recipients | 5328 | 5370 |
| outbox | ok | duplicates | 0 | 0 |
| outbox | ok | unreceived | 0 | 0 |
| outbox | ok | queued_unreceived | 0 | 0 |
| outbox | ok | missing | 0 | 0 |
| outbox | ok | smtp_p95_ms | 538.1 | 79125.9 |
| outbox | ok | queued_before_recovery | — | 2252 |
| outbox | ok | attempted_in_queue | — | 1 |
| outbox | ok | queued_at_end | — | 0 |
| outbox | ok | drain_completed | — | true |
| outbox | ok | drain_seconds | — | 79.15 |
| outbox | ok | observation_seconds | — | 79.15 |
| outbox | ok | delivery_complete | true | true |
| outbox | hang | accounts | 720 | 5568 |
| outbox | hang | http_201 | 0 | 5568 |
| outbox | hang | accounts_minus_201 | 720 | 0 |
| outbox | hang | recipients | 0 | 5568 |
| outbox | hang | duplicates | 0 | 0 |
| outbox | hang | unreceived | 720 | 0 |
| outbox | hang | queued_unreceived | 0 | 0 |
| outbox | hang | missing | 720 | 0 |
| outbox | hang | smtp_p95_ms | — | 204645.33 |
| outbox | hang | queued_before_recovery | — | 5568 |
| outbox | hang | attempted_in_queue | — | 33 |
| outbox | hang | queued_at_end | — | 0 |
| outbox | hang | drain_completed | — | true |
| outbox | hang | drain_seconds | — | 205.41 |
| outbox | hang | observation_seconds | — | 205.41 |
| outbox | hang | delivery_complete | false | true |

## Lưu ý khi đọc kết quả

- Có lượt không nhận được phản hồi như kỳ vọng
- after · common_400 · verified chưa đạt
- before · common_400 · verified chưa đạt
- before · hang · delivery_complete chưa đạt

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
