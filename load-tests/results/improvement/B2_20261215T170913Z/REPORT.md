# B2 · Cache người dùng sau xác thực JWT

Cùng JAR, bản trước đặt AUTH_PRINCIPAL_CACHE_TTL=0 và bản sau 60s. Gọi chi tiết chuyến kèm JWT với một hoặc 480 tài khoản ở 100 người. Cấp và thu hồi quyền qua API. Đo lịch sử cá nhân ở 20 người trước, trong và sau sự cố Redis.

- principal · `cc906c9` → `cc906c9`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

Dùng user_selects_per_req ở single_user và many_users để đánh giá số lần tra tài khoản. Kiểm tra TTL, chuỗi 403 → 200 → 403 và lịch sử khi Redis ngừng rồi phục hồi. redis_keyspace_hit_pct trong runs.csv gồm cả thao tác trên khóa đồng bộ nên không đại diện cho tỷ lệ trúng cache người dùng.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| principal | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| principal | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | bus-mixed-v1 | 20 | ALL | ok_rps | 53.466 | 53.3821 | -0.0839 |
| principal | bus-mixed-v1 | 20 | ALL | p95_ms | 32.06 | 36.95 | 4.89 |
| principal | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 32.06 | 36.95 | 4.89 |
| principal | bus-mixed-v1 | 20 | ALL | rps | 53.466 | 53.3821 | -0.0839 |
| principal | bus-mixed-v1 | 20 | ALL | selects_per_req | 1.5539 | 1.147 | -0.4069 |
| principal | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| principal | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | bus-mixed-v1 | 100 | ALL | ok_rps | 261.0004 | 262.2567 | 1.2563 |
| principal | bus-mixed-v1 | 100 | ALL | p95_ms | 103.42 | 89.87 | -13.55 |
| principal | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 103.42 | 89.87 | -13.55 |
| principal | bus-mixed-v1 | 100 | ALL | rps | 261.0004 | 262.2567 | 1.2563 |
| principal | bus-mixed-v1 | 100 | ALL | selects_per_req | 1.4549 | 1.0178 | -0.4371 |
| principal | bus-mixed-v1 | 400 | ALL | error_pct | 3.4012 | 3.2421 | -0.1591 |
| principal | bus-mixed-v1 | 400 | ALL | http_503_pct | 3.4012 | 3.2421 | -0.1591 |
| principal | bus-mixed-v1 | 400 | ALL | ok_rps | 302.8563 | 321.3172 | 18.4609 |
| principal | bus-mixed-v1 | 400 | ALL | p95_ms | 1478.27 | 1084.54 | -393.73 |
| principal | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 1428.71 | 1063.17 | -365.54 |
| principal | bus-mixed-v1 | 400 | ALL | rps | 313.5197 | 330.8868 | 17.3671 |
| principal | bus-mixed-v1 | 400 | ALL | selects_per_req | 1.2322 | 0.8179 | -0.4143 |
| principal | single_user | 100 | ALL | error_pct | 0 | 0 | 0 |
| principal | single_user | 100 | ALL | http_503 | 0 | 0 | 0 |
| principal | single_user | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | single_user | 100 | ALL | ok_rps | 246.6408 | 247.0691 | 0.4283 |
| principal | single_user | 100 | ALL | p95_ms | 4.98 | 4.66 | -0.32 |
| principal | single_user | 100 | ALL | p95_ok_ms | 4.98 | 4.66 | -0.32 |
| principal | single_user | 100 | ALL | user_selects_per_req | 1 | 0.0001 | -0.9999 |
| principal | many_users | 100 | ALL | error_pct | 0 | 0 | 0 |
| principal | many_users | 100 | ALL | http_503 | 0 | 0 | 0 |
| principal | many_users | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | many_users | 100 | ALL | ok_rps | 247.6109 | 247.5243 | -0.0866 |
| principal | many_users | 100 | ALL | p95_ms | 4.85 | 5.27 | 0.42 |
| principal | many_users | 100 | ALL | p95_ok_ms | 4.85 | 5.27 | 0.42 |
| principal | many_users | 100 | ALL | user_selects_per_req | 1 | 0.0323 | -0.9677 |
| principal | online | 20 | ALL | error_pct | 0 | 0 | 0 |
| principal | online | 20 | ALL | http_503 | 0 | 0 | 0 |
| principal | online | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | online | 20 | ALL | ok_rps | 49.331 | 49.3161 | -0.0149 |
| principal | online | 20 | ALL | p95_ms | 7.23 | 7.3 | 0.07 |
| principal | online | 20 | ALL | p95_ok_ms | 7.23 | 7.3 | 0.07 |
| principal | online | 20 | ALL | user_selects_per_req | 1 | 0.0068 | -0.9932 |
| principal | offline | 20 | history | error_pct | 0 | 0 | 0 |
| principal | offline | 20 | history | http_503 | 0 | 0 | 0 |
| principal | offline | 20 | history | http_503_pct | 0 | 0 | 0 |
| principal | offline | 20 | history | ok_rps | 49.4155 | 8.1694 | -41.2461 |
| principal | offline | 20 | history | p95_ms | 6.95 | 2009.19 | 2002.24 |
| principal | offline | 20 | history | p95_ok_ms | 6.95 | 2009.19 | 2002.24 |
| principal | offline | 20 | ALL | error_pct | 0 | 0 | 0 |
| principal | offline | 20 | ALL | http_503 | 0 | 0 | 0 |
| principal | offline | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | offline | 20 | ALL | ok_rps | 49.4155 | 8.1694 | -41.2461 |
| principal | offline | 20 | ALL | p95_ms | 6.95 | 2009.19 | 2002.24 |
| principal | offline | 20 | ALL | p95_ok_ms | 6.95 | 2009.19 | 2002.24 |
| principal | offline | 20 | ALL | user_selects_per_req | 1 | 1 | 0 |
| principal | recovery | 20 | history | error_pct | 0 | 0 | 0 |
| principal | recovery | 20 | history | http_503 | 0 | 0 | 0 |
| principal | recovery | 20 | history | http_503_pct | 0 | 0 | 0 |
| principal | recovery | 20 | history | ok_rps | 49.3825 | 49.4122 | 0.0296 |
| principal | recovery | 20 | history | p95_ms | 7 | 7.29 | 0.29 |
| principal | recovery | 20 | history | p95_ok_ms | 7 | 7.29 | 0.29 |
| principal | recovery | 20 | ALL | error_pct | 0 | 0 | 0 |
| principal | recovery | 20 | ALL | http_503 | 0 | 0 | 0 |
| principal | recovery | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| principal | recovery | 20 | ALL | ok_rps | 49.3825 | 49.4122 | 0.0296 |
| principal | recovery | 20 | ALL | p95_ms | 7 | 7.29 | 0.29 |
| principal | recovery | 20 | ALL | p95_ok_ms | 7 | 7.29 | 0.29 |
| principal | recovery | 20 | ALL | user_selects_per_req | 1 | 0.0067 | -0.9933 |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| principal | common_20 | verified | true | true |
| principal | common_20 | seat_mismatches | 0 | 0 |
| principal | common_20 | pending | 0 | 0 |
| principal | common_20 | created | 948 | 947 |
| principal | common_20 | cancelled | 948 | 947 |
| principal | common_20 | http_books | 948 | 947 |
| principal | common_20 | http_cancels | 948 | 947 |
| principal | common_20 | accounts | 476 | 475 |
| principal | common_20 | http_accounts | 476 | 475 |
| principal | common_20 | queued | 0 | 0 |
| principal | common_20 | missing_receipts | 0 | 0 |
| principal | common_20 | duplicate_receipts | 0 | 0 |
| principal | common_100 | verified | true | true |
| principal | common_100 | seat_mismatches | 0 | 0 |
| principal | common_100 | pending | 0 | 0 |
| principal | common_100 | created | 4310 | 4358 |
| principal | common_100 | cancelled | 4310 | 4358 |
| principal | common_100 | http_books | 4310 | 4358 |
| principal | common_100 | http_cancels | 4310 | 4358 |
| principal | common_100 | accounts | 2172 | 2202 |
| principal | common_100 | http_accounts | 2172 | 2202 |
| principal | common_100 | queued | 0 | 0 |
| principal | common_100 | missing_receipts | 0 | 0 |
| principal | common_100 | duplicate_receipts | 0 | 0 |
| principal | common_400 | verified | false | false |
| principal | common_400 | seat_mismatches | 0 | 0 |
| principal | common_400 | pending | 56 | 55 |
| principal | common_400 | created | 3552 | 3692 |
| principal | common_400 | cancelled | 3496 | 3637 |
| principal | common_400 | http_books | 3552 | 3692 |
| principal | common_400 | http_cancels | 3496 | 3637 |
| principal | common_400 | accounts | 2797 | 2987 |
| principal | common_400 | http_accounts | 2797 | 2987 |
| principal | common_400 | queued | 0 | 0 |
| principal | common_400 | missing_receipts | 0 | 0 |
| principal | common_400 | duplicate_receipts | 0 | 0 |
| principal | principal_ttl | first_ttl | -2 | 60 |
| principal | principal_ttl | absent_before_reload | true | true |
| principal | principal_ttl | reloaded_ttl | -2 | 60 |
| principal | principal_ttl | correct | true | true |
| principal | role_change | codes | [403, 200, 403] | [403, 200, 403] |
| principal | role_change | correct | true | true |
| principal | history_online | requests | 8916 | 8915 |
| principal | history_online | successful | 8916 | 8915 |
| principal | history_online | correct | true | true |
| principal | history_offline | requests | 8922 | 1521 |
| principal | history_offline | successful | 8922 | 1521 |
| principal | history_offline | correct | true | true |
| principal | history_recovery | requests | 8919 | 8914 |
| principal | history_recovery | successful | 8919 | 8914 |
| principal | history_recovery | correct | true | true |

## Lưu ý khi đọc kết quả

- after · common_400 · verified chưa đạt
- before · common_400 · verified chưa đạt

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
