# A1 · Phân trang và index

Đo danh sách chuyến ở 1/5 người, tìm theo tuyến và ngày ở 20/100 người, 6 danh sách quản trị ở 5 người và lịch sử cá nhân với 20 tài khoản. Quản trị chuyến lọc theo tuyến, quản trị vé lọc theo người dùng. Mỗi cặp tách đúng mốc tích hợp.

- catalog · `f163cc6` → `25d7214`
- history · `6b84990` → `ddc6917`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

Hai vế catalog khác cả phân trang, index và bộ lọc chuyến. Lịch sử dùng 20 tài khoản riêng. Các file JSON lưu EXPLAIN của mẫu SQL Hibernate lấy từ pg_stat_statements và chạy lại ngoài cửa sổ đo với tham số tương ứng theo giờ Việt Nam. Xem riêng SELECT lấy dữ liệu và SELECT đếm.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| catalog | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| catalog | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | bus-mixed-v1 | 20 | ALL | ok_rps | 51.3479 | 53.2492 | 1.9013 |
| catalog | bus-mixed-v1 | 20 | ALL | p95_ms | 101.77 | 33.06 | -68.71 |
| catalog | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 101.77 | 33.06 | -68.71 |
| catalog | bus-mixed-v1 | 20 | ALL | rps | 51.3479 | 53.2492 | 1.9013 |
| catalog | bus-mixed-v1 | 20 | ALL | selects_per_req | 2.6832 | 2.8864 | 0.2032 |
| catalog | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| catalog | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | bus-mixed-v1 | 100 | ALL | ok_rps | 114.016 | 254.3219 | 140.3059 |
| catalog | bus-mixed-v1 | 100 | ALL | p95_ms | 1196.7 | 114.52 | -1082.18 |
| catalog | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 1196.7 | 114.52 | -1082.18 |
| catalog | bus-mixed-v1 | 100 | ALL | rps | 114.016 | 254.3219 | 140.3059 |
| catalog | bus-mixed-v1 | 100 | ALL | selects_per_req | 2.6804 | 2.8864 | 0.206 |
| catalog | bus-mixed-v1 | 400 | ALL | error_pct | 19.7035 | 3.1133 | -16.5901 |
| catalog | bus-mixed-v1 | 400 | ALL | http_503_pct | 15.0692 | 3.1133 | -11.9559 |
| catalog | bus-mixed-v1 | 400 | ALL | ok_rps | 99.2733 | 251.8587 | 152.5854 |
| catalog | bus-mixed-v1 | 400 | ALL | p95_ms | 4569.51 | 1870.76 | -2698.75 |
| catalog | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 4390.88 | 1883.97 | -2506.91 |
| catalog | bus-mixed-v1 | 400 | ALL | rps | 124.6346 | 259.4005 | 134.7659 |
| catalog | bus-mixed-v1 | 400 | ALL | selects_per_req | 1.5917 | 2.5064 | 0.9147 |
| catalog | unfiltered | 1 | ALL | avg_ok_bytes | 46569687 | 9384 | -46560303 |
| catalog | unfiltered | 1 | ALL | error_pct | 0 | 0 | 0 |
| catalog | unfiltered | 1 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | unfiltered | 1 | ALL | ok_rps | 0.4453 | 2.2166 | 1.7713 |
| catalog | unfiltered | 1 | ALL | p95_ms | 1997.59 | 45.04 | -1952.55 |
| catalog | unfiltered | 1 | ALL | p95_ok_ms | 1997.59 | 45.04 | -1952.55 |
| catalog | unfiltered | 1 | ALL | select_ms_per_req | 543.2473 | 26.9854 | -516.2619 |
| catalog | unfiltered | 5 | ALL | avg_ok_bytes | 46569687 | 9384 | -46560303 |
| catalog | unfiltered | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | unfiltered | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | unfiltered | 5 | ALL | ok_rps | 0.6396 | 11.4645 | 10.8249 |
| catalog | unfiltered | 5 | ALL | p95_ms | 8225.62 | 46.96 | -8178.66 |
| catalog | unfiltered | 5 | ALL | p95_ok_ms | 8225.62 | 46.96 | -8178.66 |
| catalog | unfiltered | 5 | ALL | select_ms_per_req | 2362.1515 | 27.8123 | -2334.3391 |
| catalog | search | 20 | ALL | avg_ok_bytes | 6899.676 | 5499.5941 | -1400.0819 |
| catalog | search | 20 | ALL | error_pct | 0 | 0 | 0 |
| catalog | search | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | search | 20 | ALL | ok_rps | 46.8501 | 49.2981 | 2.4481 |
| catalog | search | 20 | ALL | p95_ms | 51.37 | 25.19 | -26.18 |
| catalog | search | 20 | ALL | p95_ok_ms | 51.37 | 25.19 | -26.18 |
| catalog | search | 20 | ALL | select_ms_per_req | 21.9228 | 2.3544 | -19.5684 |
| catalog | search | 100 | ALL | avg_ok_bytes | 6908.5481 | 5456.015 | -1452.5331 |
| catalog | search | 100 | ALL | error_pct | 0 | 0 | 0 |
| catalog | search | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | search | 100 | ALL | ok_rps | 116.9162 | 245.3693 | 128.4531 |
| catalog | search | 100 | ALL | p95_ms | 881.04 | 29.92 | -851.12 |
| catalog | search | 100 | ALL | p95_ok_ms | 881.04 | 29.92 | -851.12 |
| catalog | search | 100 | ALL | select_ms_per_req | 79.1416 | 2.4501 | -76.6915 |
| catalog | admin_locations | 5 | ALL | avg_ok_bytes | 3543 | 1829 | -1714 |
| catalog | admin_locations | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_locations | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_locations | 5 | ALL | ok_rps | 12.3331 | 12.2831 | -0.05 |
| catalog | admin_locations | 5 | ALL | p95_ms | 5.85 | 7.44 | 1.59 |
| catalog | admin_locations | 5 | ALL | p95_ok_ms | 5.85 | 7.44 | 1.59 |
| catalog | admin_locations | 5 | ALL | select_ms_per_req | 0.1395 | 0.1628 | 0.0233 |
| catalog | admin_operators | 5 | ALL | avg_ok_bytes | 3663 | 3729 | 66 |
| catalog | admin_operators | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_operators | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_operators | 5 | ALL | ok_rps | 12.3331 | 12.2831 | -0.05 |
| catalog | admin_operators | 5 | ALL | p95_ms | 5.25 | 7.41 | 2.16 |
| catalog | admin_operators | 5 | ALL | p95_ok_ms | 5.25 | 7.41 | 2.16 |
| catalog | admin_operators | 5 | ALL | select_ms_per_req | 0.1166 | 0.1536 | 0.037 |
| catalog | admin_routes | 5 | ALL | avg_ok_bytes | 77915 | 5227 | -72688 |
| catalog | admin_routes | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_routes | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_routes | 5 | ALL | ok_rps | 12.2831 | 12.283 | -0.0001 |
| catalog | admin_routes | 5 | ALL | p95_ms | 8.39 | 7.91 | -0.48 |
| catalog | admin_routes | 5 | ALL | p95_ok_ms | 8.39 | 7.91 | -0.48 |
| catalog | admin_routes | 5 | ALL | select_ms_per_req | 1.6537 | 0.9277 | -0.726 |
| catalog | admin_vehicles | 5 | ALL | avg_ok_bytes | 90558 | 3638 | -86920 |
| catalog | admin_vehicles | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_vehicles | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_vehicles | 5 | ALL | ok_rps | 12.1832 | 12.3331 | 0.1499 |
| catalog | admin_vehicles | 5 | ALL | p95_ms | 12.29 | 5.93 | -6.36 |
| catalog | admin_vehicles | 5 | ALL | p95_ok_ms | 12.29 | 5.93 | -6.36 |
| catalog | admin_vehicles | 5 | ALL | select_ms_per_req | 3.3785 | 0.5441 | -2.8344 |
| catalog | admin_trips | 5 | ALL | avg_ok_bytes | 2615290 | 9340 | -2605950 |
| catalog | admin_trips | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_trips | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_trips | 5 | ALL | ok_rps | 9.3571 | 12.1329 | 2.7758 |
| catalog | admin_trips | 5 | ALL | p95_ms | 185.58 | 13.32 | -172.26 |
| catalog | admin_trips | 5 | ALL | p95_ok_ms | 185.58 | 13.32 | -172.26 |
| catalog | admin_trips | 5 | ALL | select_ms_per_req | 54.951 | 4.7889 | -50.1621 |
| catalog | admin_bookings | 5 | ALL | avg_ok_bytes | 135179 | 4795 | -130384 |
| catalog | admin_bookings | 5 | ALL | error_pct | 0 | 0 | 0 |
| catalog | admin_bookings | 5 | ALL | http_503_pct | 0 | 0 | 0 |
| catalog | admin_bookings | 5 | ALL | ok_rps | 11.514 | 12.283 | 0.769 |
| catalog | admin_bookings | 5 | ALL | p95_ms | 50.4 | 7.7 | -42.7 |
| catalog | admin_bookings | 5 | ALL | p95_ok_ms | 50.4 | 7.7 | -42.7 |
| catalog | admin_bookings | 5 | ALL | select_ms_per_req | 26.8525 | 1.9973 | -24.8552 |
| history | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| history | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| history | bus-mixed-v1 | 20 | ALL | ok_rps | 53.3777 | 53.4723 | 0.0945 |
| history | bus-mixed-v1 | 20 | ALL | p95_ms | 29.47 | 32.44 | 2.97 |
| history | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 29.47 | 32.44 | 2.97 |
| history | bus-mixed-v1 | 20 | ALL | rps | 53.3777 | 53.4723 | 0.0945 |
| history | bus-mixed-v1 | 20 | ALL | selects_per_req | 1.01 | 1.1474 | 0.1374 |
| history | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| history | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| history | bus-mixed-v1 | 100 | ALL | ok_rps | 258.9206 | 263.8183 | 4.8977 |
| history | bus-mixed-v1 | 100 | ALL | p95_ms | 103.69 | 100.35 | -3.34 |
| history | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 103.69 | 100.35 | -3.34 |
| history | bus-mixed-v1 | 100 | ALL | rps | 258.9206 | 263.8183 | 4.8977 |
| history | bus-mixed-v1 | 100 | ALL | selects_per_req | 0.8821 | 1.0193 | 0.1372 |
| history | bus-mixed-v1 | 400 | ALL | error_pct | 1.9692 | 3.612 | 1.6428 |
| history | bus-mixed-v1 | 400 | ALL | http_503_pct | 1.9692 | 3.612 | 1.6428 |
| history | bus-mixed-v1 | 400 | ALL | ok_rps | 300.4516 | 345.3705 | 44.9189 |
| history | bus-mixed-v1 | 400 | ALL | p95_ms | 1167.51 | 1097.82 | -69.69 |
| history | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 1125.64 | 1082.03 | -43.61 |
| history | bus-mixed-v1 | 400 | ALL | rps | 306.4868 | 358.3128 | 51.826 |
| history | bus-mixed-v1 | 400 | ALL | selects_per_req | 0.7233 | 0.8047 | 0.0814 |
| history | history | 20 | ALL | avg_ok_bytes | 123023.011 | 4369.1097 | -118653.9013 |
| history | history | 20 | ALL | error_pct | 0 | 0 | 0 |
| history | history | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| history | history | 20 | ALL | ok_rps | 48.4936 | 49.266 | 0.7724 |
| history | history | 20 | ALL | p95_ms | 16.61 | 8.24 | -8.37 |
| history | history | 20 | ALL | p95_ok_ms | 16.61 | 8.24 | -8.37 |
| history | history | 20 | ALL | select_ms_per_req | 2.392 | 1.4521 | -0.9399 |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| catalog | common_20 | verified | true | true |
| catalog | common_20 | seat_mismatches | 0 | 0 |
| catalog | common_20 | pending | 0 | 0 |
| catalog | common_20 | created | 905 | 945 |
| catalog | common_20 | cancelled | 905 | 945 |
| catalog | common_20 | http_books | 905 | 945 |
| catalog | common_20 | http_cancels | 905 | 945 |
| catalog | common_20 | accounts | 456 | 474 |
| catalog | common_20 | http_accounts | 456 | 474 |
| catalog | common_20 | queued | 0 | 0 |
| catalog | common_20 | missing_receipts | 0 | 0 |
| catalog | common_20 | duplicate_receipts | 0 | 0 |
| catalog | common_100 | verified | true | true |
| catalog | common_100 | seat_mismatches | 0 | 0 |
| catalog | common_100 | pending | 0 | 0 |
| catalog | common_100 | created | 1898 | 4090 |
| catalog | common_100 | cancelled | 1898 | 4090 |
| catalog | common_100 | http_books | 1898 | 4090 |
| catalog | common_100 | http_cancels | 1898 | 4090 |
| catalog | common_100 | accounts | 970 | 2091 |
| catalog | common_100 | http_accounts | 970 | 2091 |
| catalog | common_100 | queued | 0 | 0 |
| catalog | common_100 | missing_receipts | 0 | 0 |
| catalog | common_100 | duplicate_receipts | 0 | 0 |
| catalog | common_400 | verified | false | false |
| catalog | common_400 | seat_mismatches | 0 | 0 |
| catalog | common_400 | pending | 146 | 65 |
| catalog | common_400 | created | 707 | 3037 |
| catalog | common_400 | cancelled | 561 | 2972 |
| catalog | common_400 | http_books | 707 | 3037 |
| catalog | common_400 | http_cancels | 561 | 2972 |
| catalog | common_400 | accounts | 885 | 2411 |
| catalog | common_400 | http_accounts | 885 | 2411 |
| catalog | common_400 | queued | 0 | 0 |
| catalog | common_400 | missing_receipts | 0 | 0 |
| catalog | common_400 | duplicate_receipts | 0 | 0 |
| catalog | unfiltered_1 | returned | 100005 | 20 |
| catalog | unfiltered_1 | total | 100005 | 62803 |
| catalog | unfiltered_5 | returned | 100005 | 20 |
| catalog | unfiltered_5 | total | 100005 | 62803 |
| catalog | admin_locations_5 | returned | 40 | 20 |
| catalog | admin_locations_5 | total | 40 | 40 |
| catalog | admin_operators_5 | returned | 20 | 20 |
| catalog | admin_operators_5 | total | 20 | 20 |
| catalog | admin_routes_5 | returned | 300 | 20 |
| catalog | admin_routes_5 | total | 300 | 300 |
| catalog | admin_vehicles_5 | returned | 505 | 20 |
| catalog | admin_vehicles_5 | total | 505 | 505 |
| catalog | admin_trips_5 | returned | 5642 | 20 |
| catalog | admin_trips_5 | total | 5642 | 5642 |
| catalog | admin_bookings_5 | returned | 572 | 20 |
| catalog | admin_bookings_5 | total | 572 | 572 |
| catalog | plan_route_data | ms | 19.316 | 0.732 |
| catalog | plan_route_data | rows | 82 | 20 |
| catalog | capture_route | correct | true | true |
| catalog | plan_user_unsupported | correct | false | false |
| catalog | plan_user_unsupported | reason | "unexpected SQL parameters" | "unexpected SQL parameters" |
| catalog | capture_user | correct | false | false |
| catalog | plan_trip_unsupported | correct | false | false |
| catalog | plan_trip_unsupported | reason | "unexpected SQL parameters" | "unexpected SQL parameters" |
| catalog | capture_trip | correct | false | false |
| catalog | plan_route_count | ms | — | 0.265 |
| catalog | plan_route_count | rows | — | 1 |
| history | common_20 | verified | true | true |
| history | common_20 | seat_mismatches | 0 | 0 |
| history | common_20 | pending | 0 | 0 |
| history | common_20 | created | 942 | 948 |
| history | common_20 | cancelled | 942 | 948 |
| history | common_20 | http_books | 942 | 948 |
| history | common_20 | http_cancels | 942 | 948 |
| history | common_20 | accounts | 474 | 476 |
| history | common_20 | http_accounts | 474 | 476 |
| history | common_20 | queued | 0 | 0 |
| history | common_20 | missing_receipts | 0 | 0 |
| history | common_20 | duplicate_receipts | 0 | 0 |
| history | common_100 | verified | true | true |
| history | common_100 | seat_mismatches | 0 | 0 |
| history | common_100 | pending | 0 | 0 |
| history | common_100 | created | 4247 | 4400 |
| history | common_100 | cancelled | 4247 | 4400 |
| history | common_100 | http_books | 4247 | 4400 |
| history | common_100 | http_cancels | 4247 | 4400 |
| history | common_100 | accounts | 2133 | 2227 |
| history | common_100 | http_accounts | 2133 | 2227 |
| history | common_100 | queued | 0 | 0 |
| history | common_100 | missing_receipts | 0 | 0 |
| history | common_100 | duplicate_receipts | 0 | 0 |
| history | common_400 | verified | false | false |
| history | common_400 | seat_mismatches | 0 | 0 |
| history | common_400 | pending | 65 | 35 |
| history | common_400 | created | 4284 | 3879 |
| history | common_400 | cancelled | 4219 | 3844 |
| history | common_400 | http_books | 4284 | 3879 |
| history | common_400 | http_cancels | 4219 | 3844 |
| history | common_400 | accounts | 2734 | 3172 |
| history | common_400 | http_accounts | 2734 | 3172 |
| history | common_400 | queued | 0 | 0 |
| history | common_400 | missing_receipts | 0 | 0 |
| history | common_400 | duplicate_receipts | 0 | 0 |
| history | verified_histories | users | 20 | 20 |
| history | verified_histories | correct | true | true |
| history | plan_history_data | ms | 1.344 | 1.362 |
| history | plan_history_data | rows | 572 | 20 |
| history | capture_history | correct | true | true |
| history | plan_history_count | ms | — | 0.177 |
| history | plan_history_count | rows | — | 1 |

## Lưu ý khi đọc kết quả

- after · capture_trip · correct chưa đạt
- after · capture_user · correct chưa đạt
- after · common_400 · verified chưa đạt
- after · plan_trip_unsupported · correct chưa đạt
- after · plan_user_unsupported · correct chưa đạt
- before · capture_trip · correct chưa đạt
- before · capture_user · correct chưa đạt
- before · common_400 · verified chưa đạt
- before · plan_trip_unsupported · correct chưa đạt
- before · plan_user_unsupported · correct chưa đạt

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
