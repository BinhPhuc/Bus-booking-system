# A2 · Cache đọc Redis

Đo lần đọc đầu, đọc lặp địa điểm có và không có từ khóa, tìm cùng khóa và tìm trên 500 bộ lọc. Sửa địa điểm rồi kiểm tra kết quả.

- cache · `3c52abe` → `079c111`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

So sánh với phiên bản cache 079c111. Ba ca *_cold chỉ ghi độ trễ của lần đọc đầu và TTL trong checks.csv. locations_q là đối chứng không dùng cache. Kiểm tra dữ liệu mới sau PUT và trạng thái vô hiệu hóa khóa. redis_keyspace_hit_pct tính trên toàn Redis.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| cache | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| cache | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | bus-mixed-v1 | 20 | ALL | ok_rps | 53.331 | 53.4322 | 0.1012 |
| cache | bus-mixed-v1 | 20 | ALL | p95_ms | 35.67 | 34.27 | -1.4 |
| cache | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 35.67 | 34.27 | -1.4 |
| cache | bus-mixed-v1 | 20 | ALL | rps | 53.331 | 53.4322 | 0.1012 |
| cache | bus-mixed-v1 | 20 | ALL | selects_per_req | 2.9962 | 2.4173 | -0.5789 |
| cache | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| cache | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | bus-mixed-v1 | 100 | ALL | ok_rps | 256.815 | 257.5454 | 0.7303 |
| cache | bus-mixed-v1 | 100 | ALL | p95_ms | 106.46 | 105.1 | -1.36 |
| cache | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 106.46 | 105.1 | -1.36 |
| cache | bus-mixed-v1 | 100 | ALL | rps | 256.815 | 257.5454 | 0.7303 |
| cache | bus-mixed-v1 | 100 | ALL | selects_per_req | 2.9776 | 2.3158 | -0.6619 |
| cache | bus-mixed-v1 | 400 | ALL | error_pct | 3.7082 | 3.5671 | -0.1411 |
| cache | bus-mixed-v1 | 400 | ALL | http_503_pct | 3.7082 | 3.5671 | -0.1411 |
| cache | bus-mixed-v1 | 400 | ALL | ok_rps | 265.3427 | 285.5446 | 20.2019 |
| cache | bus-mixed-v1 | 400 | ALL | p95_ms | 1560.74 | 1284.94 | -275.8 |
| cache | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 1530.78 | 1271.25 | -259.53 |
| cache | bus-mixed-v1 | 400 | ALL | rps | 273.5165 | 296.1069 | 22.5904 |
| cache | bus-mixed-v1 | 400 | ALL | selects_per_req | 2.4533 | 1.7691 | -0.6842 |
| cache | locations | 20 | ALL | error_pct | 0 | 0 | 0 |
| cache | locations | 20 | ALL | http_503 | 0 | 0 | 0 |
| cache | locations | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | locations | 20 | ALL | ok_rps | 49.7326 | 49.8327 | 0.1001 |
| cache | locations | 20 | ALL | p95_ms | 3.86 | 2.89 | -0.97 |
| cache | locations | 20 | ALL | p95_ok_ms | 3.86 | 2.89 | -0.97 |
| cache | locations | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| cache | locations | 20 | ALL | redis_keyspace_hit_pct | — | 100 | — |
| cache | locations | 20 | ALL | selects_per_req | 1.0201 | 0.0198 | -1.0003 |
| cache | locations_q | 20 | ALL | error_pct | 0 | 0 | 0 |
| cache | locations_q | 20 | ALL | http_503 | 0 | 0 | 0 |
| cache | locations_q | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | locations_q | 20 | ALL | ok_rps | 49.8324 | 49.7991 | -0.0333 |
| cache | locations_q | 20 | ALL | p95_ms | 3.09 | 3.31 | 0.22 |
| cache | locations_q | 20 | ALL | p95_ok_ms | 3.09 | 3.31 | 0.22 |
| cache | locations_q | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| cache | locations_q | 20 | ALL | selects_per_req | 1.0201 | 1.0201 | 0 |
| cache | same_search | 20 | ALL | error_pct | 0 | 0 | 0 |
| cache | same_search | 20 | ALL | http_503 | 0 | 0 | 0 |
| cache | same_search | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | same_search | 20 | ALL | ok_rps | 49.4323 | 49.8479 | 0.4155 |
| cache | same_search | 20 | ALL | p95_ms | 6.63 | 2.98 | -3.65 |
| cache | same_search | 20 | ALL | p95_ok_ms | 6.63 | 2.98 | -3.65 |
| cache | same_search | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| cache | same_search | 20 | ALL | redis_keyspace_hit_pct | — | 99.8997 | — |
| cache | same_search | 20 | ALL | selects_per_req | 2.0202 | 0.0221 | -1.9982 |
| cache | many_keys | 20 | ALL | error_pct | 0 | 0 | 0 |
| cache | many_keys | 20 | ALL | http_503 | 0 | 0 | 0 |
| cache | many_keys | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | many_keys | 20 | ALL | ok_rps | 49.6654 | 49.8319 | 0.1665 |
| cache | many_keys | 20 | ALL | p95_ms | 5.22 | 5.75 | 0.53 |
| cache | many_keys | 20 | ALL | p95_ok_ms | 5.22 | 5.75 | 0.53 |
| cache | many_keys | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| cache | many_keys | 20 | ALL | redis_keyspace_hit_pct | — | 83.2161 | — |
| cache | many_keys | 20 | ALL | selects_per_req | 1.1658 | 0.2107 | -0.9551 |
| cache | many_keys | 100 | ALL | error_pct | 0 | 0 | 0 |
| cache | many_keys | 100 | ALL | http_503 | 0 | 0 | 0 |
| cache | many_keys | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| cache | many_keys | 100 | ALL | ok_rps | 247.395 | 248.792 | 1.397 |
| cache | many_keys | 100 | ALL | p95_ms | 5.48 | 3.3 | -2.18 |
| cache | many_keys | 100 | ALL | p95_ok_ms | 5.48 | 3.3 | -2.18 |
| cache | many_keys | 100 | ALL | pool_pending_peak | 0 | 0 | 0 |
| cache | many_keys | 100 | ALL | redis_keyspace_hit_pct | — | 96.6174 | — |
| cache | many_keys | 100 | ALL | selects_per_req | 1.1417 | 0.0424 | -1.0993 |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| cache | common_20 | verified | true | true |
| cache | common_20 | seat_mismatches | 0 | 0 |
| cache | common_20 | pending | 0 | 0 |
| cache | common_20 | created | 947 | 948 |
| cache | common_20 | cancelled | 947 | 948 |
| cache | common_20 | http_books | 947 | 948 |
| cache | common_20 | http_cancels | 947 | 948 |
| cache | common_20 | accounts | 474 | 475 |
| cache | common_20 | http_accounts | 474 | 475 |
| cache | common_20 | queued | 0 | 0 |
| cache | common_20 | missing_receipts | 0 | 0 |
| cache | common_20 | duplicate_receipts | 0 | 0 |
| cache | common_100 | verified | true | true |
| cache | common_100 | seat_mismatches | 0 | 0 |
| cache | common_100 | pending | 0 | 0 |
| cache | common_100 | created | 4121 | 4092 |
| cache | common_100 | cancelled | 4121 | 4092 |
| cache | common_100 | http_books | 4121 | 4092 |
| cache | common_100 | http_cancels | 4121 | 4092 |
| cache | common_100 | accounts | 2101 | 2095 |
| cache | common_100 | http_accounts | 2101 | 2095 |
| cache | common_100 | queued | 0 | 0 |
| cache | common_100 | missing_receipts | 0 | 0 |
| cache | common_100 | duplicate_receipts | 0 | 0 |
| cache | common_400 | verified | false | false |
| cache | common_400 | seat_mismatches | 0 | 0 |
| cache | common_400 | pending | 61 | 79 |
| cache | common_400 | created | 3111 | 3243 |
| cache | common_400 | cancelled | 3050 | 3164 |
| cache | common_400 | http_books | 3111 | 3243 |
| cache | common_400 | http_cancels | 3050 | 3164 |
| cache | common_400 | accounts | 2489 | 2647 |
| cache | common_400 | http_accounts | 2489 | 2647 |
| cache | common_400 | queued | 0 | 0 |
| cache | common_400 | missing_receipts | 0 | 0 |
| cache | common_400 | duplicate_receipts | 0 | 0 |
| cache | locations_cold | status | 200 | 200 |
| cache | locations_cold | first_request_ms | 20.14 | 25.06 |
| cache | locations_cold | ttl_seconds | [] | [86400] |
| cache | locations_cold | correct | true | true |
| cache | locations_q_cold | status | 200 | 200 |
| cache | locations_q_cold | first_request_ms | 10.27 | 17.94 |
| cache | locations_q_cold | ttl_seconds | [] | [] |
| cache | locations_q_cold | correct | true | true |
| cache | same_search_cold | status | 200 | 200 |
| cache | same_search_cold | first_request_ms | 229.22 | 318.15 |
| cache | same_search_cold | ttl_seconds | [] | [45] |
| cache | same_search_cold | correct | true | true |
| cache | eviction | status | 200 | 200 |
| cache | eviction | fresh | true | true |
| cache | eviction | invalidated | — | true |
| cache | eviction | correct | true | true |

## Lưu ý khi đọc kết quả

- after · common_400 · verified chưa đạt
- before · common_400 · verified chưa đạt

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
