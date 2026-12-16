# A3 · Tranh chấp đặt và hủy vé

20/100/400 người, 80% đặt chuyến A và 20% xem chuyến khác. Tiếp theo 4 người đặt/hủy B khi có 0 hoặc 400 người đặt A. Cuối cùng 3 đợt độc lập, mỗi đợt 1.000 yêu cầu tranh 40 ghế.

- contention · `9cda8b2` → `f163cc6`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

ok_rps và p95_ok_ms chỉ tính thao tác thành công. Riêng burst, 409 có mã INSUFFICIENT_SEATS là từ chối nghiệp vụ dự kiến. error_pct loại các lượt hết ghế này và gồm 503. other_error_pct loại thêm 503. Đối soát ghế độc lập với việc bán hết. Cặp này đo chung Semaphore, timeout và pool.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| contention | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| contention | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| contention | bus-mixed-v1 | 20 | ALL | ok_rps | 51.1498 | 51.0317 | -0.1181 |
| contention | bus-mixed-v1 | 20 | ALL | p95_ms | 110.59 | 107.35 | -3.24 |
| contention | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 110.59 | 107.35 | -3.24 |
| contention | bus-mixed-v1 | 20 | ALL | rps | 51.1498 | 51.0317 | -0.1181 |
| contention | bus-mixed-v1 | 20 | ALL | selects_per_req | 2.6846 | 2.6852 | 0.0006 |
| contention | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| contention | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| contention | bus-mixed-v1 | 100 | ALL | ok_rps | 109.8033 | 105.5249 | -4.2785 |
| contention | bus-mixed-v1 | 100 | ALL | p95_ms | 1250.32 | 1322.99 | 72.67 |
| contention | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 1250.32 | 1322.99 | 72.67 |
| contention | bus-mixed-v1 | 100 | ALL | rps | 109.8033 | 105.5249 | -4.2785 |
| contention | bus-mixed-v1 | 100 | ALL | selects_per_req | 2.68 | 2.6718 | -0.0082 |
| contention | bus-mixed-v1 | 400 | ALL | error_pct | 0 | 20.2246 | 20.2246 |
| contention | bus-mixed-v1 | 400 | ALL | http_503_pct | 0 | 15.2761 | 15.2761 |
| contention | bus-mixed-v1 | 400 | ALL | ok_rps | 109.981 | 97.8089 | -12.1721 |
| contention | bus-mixed-v1 | 400 | ALL | p95_ms | 6668.86 | 4667.23 | -2001.63 |
| contention | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 6668.86 | 4494.68 | -2174.18 |
| contention | bus-mixed-v1 | 400 | ALL | rps | 109.981 | 122.6053 | 12.6243 |
| contention | bus-mixed-v1 | 400 | ALL | selects_per_req | 2.7124 | 1.5761 | -1.1363 |
| contention | hot_trip | 20 | read_other | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | http_201 | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | ok_rps | 9.931 | 9.9331 | 0.0021 |
| contention | hot_trip | 20 | read_other | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | p95_ms | 3.69 | 3.78 | 0.09 |
| contention | hot_trip | 20 | read_other | p95_ok_ms | 3.69 | 3.78 | 0.09 |
| contention | hot_trip | 20 | read_other | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | read_other | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | http_201 | 2332 | 2332 | 0 |
| contention | hot_trip | 20 | book_A | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | ok_rps | 38.8575 | 38.8658 | 0.0083 |
| contention | hot_trip | 20 | book_A | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | p95_ms | 18.75 | 18.01 | -0.74 |
| contention | hot_trip | 20 | book_A | p95_ok_ms | 18.75 | 18.01 | -0.74 |
| contention | hot_trip | 20 | book_A | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | book_A | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | db_locks_peak | 2 | 1 | -1 |
| contention | hot_trip | 20 | ALL | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | http_201 | 2332 | 2332 | 0 |
| contention | hot_trip | 20 | ALL | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | ok_rps | 48.7884 | 48.7989 | 0.0104 |
| contention | hot_trip | 20 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | p95_ms | 18.12 | 17.46 | -0.66 |
| contention | hot_trip | 20 | ALL | p95_ok_ms | 18.12 | 17.46 | -0.66 |
| contention | hot_trip | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 20 | ALL | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | http_201 | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | ok_rps | 47.5755 | 49.4071 | 1.8316 |
| contention | hot_trip | 100 | read_other | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | p95_ms | 61.23 | 3.53 | -57.7 |
| contention | hot_trip | 100 | read_other | p95_ok_ms | 61.23 | 3.53 | -57.7 |
| contention | hot_trip | 100 | read_other | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | read_other | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | http_201 | 9971 | 9461 | -510 |
| contention | hot_trip | 100 | book_A | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | ok_rps | 166.0977 | 157.3837 | -8.714 |
| contention | hot_trip | 100 | book_A | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | p95_ms | 179.09 | 198.78 | 19.69 |
| contention | hot_trip | 100 | book_A | p95_ok_ms | 179.09 | 198.78 | 19.69 |
| contention | hot_trip | 100 | book_A | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | book_A | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | db_locks_peak | 9 | 5 | -4 |
| contention | hot_trip | 100 | ALL | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | http_201 | 9971 | 9461 | -510 |
| contention | hot_trip | 100 | ALL | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | ok_rps | 213.6732 | 206.773 | -6.9001 |
| contention | hot_trip | 100 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | p95_ms | 168.25 | 186.95 | 18.7 |
| contention | hot_trip | 100 | ALL | p95_ok_ms | 168.25 | 186.95 | 18.7 |
| contention | hot_trip | 100 | ALL | pool_pending_peak | 18 | 0 | -18 |
| contention | hot_trip | 100 | ALL | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 100 | ALL | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | error_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | http_201 | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | http_503 | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | http_503_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | ok_rps | 58.8972 | 194.4069 | 135.5097 |
| contention | hot_trip | 400 | read_other | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | p95_ms | 1393.05 | 8.12 | -1384.93 |
| contention | hot_trip | 400 | read_other | p95_ok_ms | 1393.05 | 8.12 | -1384.93 |
| contention | hot_trip | 400 | read_other | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | read_other | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | book_A | error_pct | 0 | 58.0901 | 58.0901 |
| contention | hot_trip | 400 | book_A | http_201 | 10280 | 8747 | -1533 |
| contention | hot_trip | 400 | book_A | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | book_A | http_503 | 0 | 12142 | 12142 |
| contention | hot_trip | 400 | book_A | http_503_pct | 0 | 58.0901 | 58.0901 |
| contention | hot_trip | 400 | book_A | ok_rps | 167.5328 | 144.4633 | -23.0696 |
| contention | hot_trip | 400 | book_A | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | book_A | p95_ms | 1993.11 | 558.95 | -1434.16 |
| contention | hot_trip | 400 | book_A | p95_ok_ms | 1993.11 | 568.43 | -1424.68 |
| contention | hot_trip | 400 | book_A | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | book_A | sold_out_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | ALL | db_locks_peak | 9 | 5 | -4 |
| contention | hot_trip | 400 | ALL | error_pct | 0 | 37.1622 | 37.1622 |
| contention | hot_trip | 400 | ALL | http_201 | 10280 | 8747 | -1533 |
| contention | hot_trip | 400 | ALL | http_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | ALL | http_503 | 0 | 12142 | 12142 |
| contention | hot_trip | 400 | ALL | http_503_pct | 0 | 37.1622 | 37.1622 |
| contention | hot_trip | 400 | ALL | ok_rps | 226.4301 | 338.8702 | 112.4401 |
| contention | hot_trip | 400 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | hot_trip | 400 | ALL | p95_ms | 1955.55 | 552.99 | -1402.56 |
| contention | hot_trip | 400 | ALL | p95_ok_ms | 1955.55 | 556.99 | -1398.56 |
| contention | hot_trip | 400 | ALL | pool_pending_peak | 190 | 0 | -190 |
| contention | hot_trip | 400 | ALL | sold_out_409 | 0 | 0 | 0 |
| contention | hot_trip | 400 | ALL | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | http_201 | 568 | 568 | 0 |
| contention | trip_isolation | 4 | book_B | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | http_503 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | http_503_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | ok_rps | 9.4665 | 9.4665 | -0 |
| contention | trip_isolation | 4 | book_B | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | p95_ms | 13.9 | 14.06 | 0.16 |
| contention | trip_isolation | 4 | book_B | p95_ok_ms | 13.9 | 14.06 | 0.16 |
| contention | trip_isolation | 4 | book_B | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | book_B | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | http_201 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | http_503 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | http_503_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | ok_rps | 9.4665 | 9.4665 | -0 |
| contention | trip_isolation | 4 | cancel_B | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | p95_ms | 14.3 | 15.08 | 0.78 |
| contention | trip_isolation | 4 | cancel_B | p95_ok_ms | 14.3 | 15.08 | 0.78 |
| contention | trip_isolation | 4 | cancel_B | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | cancel_B | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | db_locks_peak | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | http_201 | 568 | 568 | 0 |
| contention | trip_isolation | 4 | ALL | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | http_503 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | http_503_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | ok_rps | 18.9331 | 18.933 | -0.0001 |
| contention | trip_isolation | 4 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | p95_ms | 14.24 | 14.5 | 0.26 |
| contention | trip_isolation | 4 | ALL | p95_ok_ms | 14.24 | 14.5 | 0.26 |
| contention | trip_isolation | 4 | ALL | pool_pending_peak | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 4 | ALL | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_B | error_pct | 0 | 60.1562 | 60.1562 |
| contention | trip_isolation | 404 | book_B | http_201 | 58 | 47 | -11 |
| contention | trip_isolation | 404 | book_B | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_B | http_503 | 0 | 74 | 74 |
| contention | trip_isolation | 404 | book_B | http_503_pct | 0 | 60.1562 | 60.1562 |
| contention | trip_isolation | 404 | book_B | ok_rps | 0.9339 | 0.774 | -0.1599 |
| contention | trip_isolation | 404 | book_B | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_B | p95_ms | 2598.73 | 692.9 | -1905.83 |
| contention | trip_isolation | 404 | book_B | p95_ok_ms | 2598.73 | 692.83 | -1905.9 |
| contention | trip_isolation | 404 | book_B | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_B | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_A | error_pct | 0 | 61.0129 | 61.0129 |
| contention | trip_isolation | 404 | book_A | http_201 | 10210 | 8999 | -1211 |
| contention | trip_isolation | 404 | book_A | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_A | http_503 | 0 | 14083 | 14083 |
| contention | trip_isolation | 404 | book_A | http_503_pct | 0 | 61.0129 | 61.0129 |
| contention | trip_isolation | 404 | book_A | ok_rps | 164.6643 | 148.2715 | -16.3928 |
| contention | trip_isolation | 404 | book_A | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_A | p95_ms | 2547.04 | 718.07 | -1828.97 |
| contention | trip_isolation | 404 | book_A | p95_ok_ms | 2547.04 | 735.31 | -1811.73 |
| contention | trip_isolation | 404 | book_A | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | book_A | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | cancel_B | error_pct | 0 | 67.1642 | 67.1642 |
| contention | trip_isolation | 404 | cancel_B | http_201 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | cancel_B | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | cancel_B | http_503 | 0 | 90 | 90 |
| contention | trip_isolation | 404 | cancel_B | http_503_pct | 0 | 67.1642 | 67.1642 |
| contention | trip_isolation | 404 | cancel_B | ok_rps | 0.9339 | 0.774 | -0.1599 |
| contention | trip_isolation | 404 | cancel_B | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | cancel_B | p95_ms | 2677.11 | 685.52 | -1991.59 |
| contention | trip_isolation | 404 | cancel_B | p95_ok_ms | 2677.11 | 688.38 | -1988.73 |
| contention | trip_isolation | 404 | cancel_B | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | cancel_B | sold_out_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | ALL | db_locks_peak | 9 | 5 | -4 |
| contention | trip_isolation | 404 | ALL | error_pct | 0 | 61.0516 | 61.0516 |
| contention | trip_isolation | 404 | ALL | http_201 | 10266 | 9045 | -1221 |
| contention | trip_isolation | 404 | ALL | http_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | ALL | http_503 | 0 | 14247 | 14247 |
| contention | trip_isolation | 404 | ALL | http_503_pct | 0 | 61.0516 | 61.0516 |
| contention | trip_isolation | 404 | ALL | ok_rps | 166.5322 | 149.7544 | -16.7778 |
| contention | trip_isolation | 404 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | trip_isolation | 404 | ALL | p95_ms | 2545.74 | 717.86 | -1827.88 |
| contention | trip_isolation | 404 | ALL | p95_ok_ms | 2545.74 | 734.83 | -1810.91 |
| contention | trip_isolation | 404 | ALL | pool_pending_peak | 153 | 3 | -150 |
| contention | trip_isolation | 404 | ALL | sold_out_409 | 0 | 0 | 0 |
| contention | trip_isolation | 404 | ALL | sold_out_pct | 0 | 0 | 0 |
| contention | seat_burst | 1000 | ALL | error_pct | 0 | 0.8 | 0.8 |
| contention | seat_burst | 1000 | ALL | http_201 | 40 | 40 | 0 |
| contention | seat_burst | 1000 | ALL | http_409 | 960 | 952 | -8 |
| contention | seat_burst | 1000 | ALL | http_503 | 0 | 8 | 8 |
| contention | seat_burst | 1000 | ALL | http_503_pct | 0 | 0.8 | 0.8 |
| contention | seat_burst | 1000 | ALL | ok_rps | 14.9839 | 16.6705 | 1.6866 |
| contention | seat_burst | 1000 | ALL | other_error_pct | 0 | 0 | 0 |
| contention | seat_burst | 1000 | ALL | p95_ms | 2154.32 | 1956.15 | -198.17 |
| contention | seat_burst | 1000 | ALL | p95_ok_ms | 389.53 | 406.93 | 17.4 |
| contention | seat_burst | 1000 | ALL | sold_out_409 | 960 | 952 | -8 |
| contention | seat_burst | 1000 | ALL | sold_out_pct | 96 | 95.2 | -0.8 |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| contention | common_20 | verified | true | true |
| contention | common_20 | seat_mismatches | 0 | 0 |
| contention | common_20 | pending | 0 | 0 |
| contention | common_20 | created | 897 | 898 |
| contention | common_20 | cancelled | 897 | 898 |
| contention | common_20 | http_books | 897 | 898 |
| contention | common_20 | http_cancels | 897 | 898 |
| contention | common_20 | accounts | 447 | 450 |
| contention | common_20 | http_accounts | 447 | 450 |
| contention | common_20 | queued | 0 | 0 |
| contention | common_20 | missing_receipts | 0 | 0 |
| contention | common_20 | duplicate_receipts | 0 | 0 |
| contention | common_100 | verified | true | true |
| contention | common_100 | seat_mismatches | 0 | 0 |
| contention | common_100 | pending | 0 | 0 |
| contention | common_100 | created | 1869 | 1806 |
| contention | common_100 | cancelled | 1869 | 1806 |
| contention | common_100 | http_books | 1869 | 1806 |
| contention | common_100 | http_cancels | 1869 | 1806 |
| contention | common_100 | accounts | 937 | 930 |
| contention | common_100 | http_accounts | 937 | 930 |
| contention | common_100 | queued | 0 | 0 |
| contention | common_100 | missing_receipts | 0 | 0 |
| contention | common_100 | duplicate_receipts | 0 | 0 |
| contention | common_400 | verified | true | false |
| contention | common_400 | seat_mismatches | 0 | 0 |
| contention | common_400 | pending | 0 | 156 |
| contention | common_400 | created | 2039 | 652 |
| contention | common_400 | cancelled | 2039 | 496 |
| contention | common_400 | http_books | 2039 | 652 |
| contention | common_400 | http_cancels | 2039 | 496 |
| contention | common_400 | accounts | 1035 | 869 |
| contention | common_400 | http_accounts | 1035 | 869 |
| contention | common_400 | queued | 0 | 0 |
| contention | common_400 | missing_receipts | 0 | 0 |
| contention | common_400 | duplicate_receipts | 0 | 0 |
| contention | hot_trip_20 | seat_mismatches | 0 | 0 |
| contention | hot_trip_20 | db_created_A | 7568 | 7578 |
| contention | hot_trip_20 | http_201_A | 7568 | 7578 |
| contention | hot_trip_20 | pending_cancellations | 0 | 0 |
| contention | hot_trip_20 | matching | true | true |
| contention | hot_trip_100 | seat_mismatches | 0 | 0 |
| contention | hot_trip_100 | db_created_A | 32293 | 30267 |
| contention | hot_trip_100 | http_201_A | 32293 | 30267 |
| contention | hot_trip_100 | pending_cancellations | 0 | 0 |
| contention | hot_trip_100 | matching | true | true |
| contention | hot_trip_400 | seat_mismatches | 0 | 0 |
| contention | hot_trip_400 | db_created_A | 33708 | 28261 |
| contention | hot_trip_400 | http_201_A | 33708 | 28261 |
| contention | hot_trip_400 | pending_cancellations | 0 | 0 |
| contention | hot_trip_400 | matching | true | true |
| contention | trip_isolation_4 | seat_mismatches | 0 | 0 |
| contention | trip_isolation_4 | db_created_A | 0 | 0 |
| contention | trip_isolation_4 | http_201_A | 0 | 0 |
| contention | trip_isolation_4 | pending_cancellations | 0 | 0 |
| contention | trip_isolation_4 | matching | true | true |
| contention | trip_isolation_404 | seat_mismatches | 0 | 0 |
| contention | trip_isolation_404 | db_created_A | 33334 | 28985 |
| contention | trip_isolation_404 | http_201_A | 33334 | 28985 |
| contention | trip_isolation_404 | pending_cancellations | 0 | 2 |
| contention | trip_isolation_404 | matching | true | true |
| contention | burst_1 | created | 40 | 40 |
| contention | burst_1 | seats_left | 0 | 0 |
| contention | burst_1 | seat_mismatches | 0 | 0 |
| contention | burst_1 | sold_out | true | true |
| contention | burst_1 | seat_balance_correct | true | true |
| contention | burst_1 | expected_409 | 960 | 960 |
| contention | burst_1 | other_409 | 0 | 0 |
| contention | burst_1 | overloaded | 0 | 0 |
| contention | burst_1 | responses | 1000 | 1000 |
| contention | burst_1 | correct | true | true |
| contention | burst_2 | created | 40 | 40 |
| contention | burst_2 | seats_left | 0 | 0 |
| contention | burst_2 | seat_mismatches | 0 | 0 |
| contention | burst_2 | sold_out | true | true |
| contention | burst_2 | seat_balance_correct | true | true |
| contention | burst_2 | expected_409 | 960 | 952 |
| contention | burst_2 | other_409 | 0 | 0 |
| contention | burst_2 | overloaded | 0 | 8 |
| contention | burst_2 | responses | 1000 | 1000 |
| contention | burst_2 | correct | true | true |
| contention | burst_3 | created | 40 | 40 |
| contention | burst_3 | seats_left | 0 | 0 |
| contention | burst_3 | seat_mismatches | 0 | 0 |
| contention | burst_3 | sold_out | true | true |
| contention | burst_3 | seat_balance_correct | true | true |
| contention | burst_3 | expected_409 | 960 | 932 |
| contention | burst_3 | other_409 | 0 | 0 |
| contention | burst_3 | overloaded | 0 | 28 |
| contention | burst_3 | responses | 1000 | 1000 |
| contention | burst_3 | correct | true | true |

## Lưu ý khi đọc kết quả

- after · common_400 · verified chưa đạt
- after · trip_isolation_404 · kiểm tra ghế và lượt hủy còn chờ

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
