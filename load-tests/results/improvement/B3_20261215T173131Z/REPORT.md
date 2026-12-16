# B3 · Circuit Breaker cho Redis đọc

Đo 20, 100 và 400 VU khi Redis hoạt động, treo, mất kết nối và phục hồi. Trong mỗi nhóm 6 VU, 3 người tìm chuyến, 1 người xem địa điểm, 1 người xem lịch sử và 1 người đặt rồi hủy vé.

- redis_read_breaker · `cc906c9` → `cc906c9 + B3 a603fa5e7664`

Trung vị từng chỉ số sau khi bỏ lượt làm nóng. RPS tính cả thời gian hoàn tất yêu cầu cuối. Δ là sau trừ trước. Tỷ lệ thay đổi tuyệt đối tính theo điểm phần trăm. Dấu — là thiếu mẫu.

## Tải chung · bus-mixed-v1

20, 100 và 400 VU, Redis và SMTP hoạt động bình thường. Mỗi mức dùng dữ liệu mới. Xem common.csv và kiểm tra verified cùng warnings trước khi ghép bảng. Các ca riêng bên dưới dùng để giải thích từng thay đổi.

So sánh từng trạng thái Redis ở cùng mức VU. Xem lượt đầu trong runs.csv, đối soát ghế, tỷ lệ 503, fallback_count và fallback_rejected. fallback_active_peak là đỉnh quan sát khi lấy mẫu mỗi giây. circuit.csv ghi các lần chuyển trạng thái ở bản sau. Chỉ số chưa có ở bản trước được để trống.

| Cặp | Kịch bản | VU | Thao tác | Chỉ số | Trước | Sau | Δ |
|---|---|---:|---|---|---:|---:|---:|
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | ok_rps | 53.8826 | 53.8324 | -0.0502 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | p95_ms | 21.35 | 20.88 | -0.47 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | p95_ok_ms | 21.35 | 20.88 | -0.47 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | rps | 53.8826 | 53.8324 | -0.0502 |
| redis_read_breaker | bus-mixed-v1 | 20 | ALL | selects_per_req | 1.1469 | 1.147 | 0.0001 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | ok_rps | 267.8087 | 267.7814 | -0.0273 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | p95_ms | 69.93 | 44.9 | -25.03 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | p95_ok_ms | 69.93 | 44.9 | -25.03 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | rps | 267.8087 | 267.7814 | -0.0273 |
| redis_read_breaker | bus-mixed-v1 | 100 | ALL | selects_per_req | 1.0159 | 1.0149 | -0.0011 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | error_pct | 2.446 | 2.6331 | 0.1872 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | http_503_pct | 2.446 | 2.6331 | 0.1872 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | ok_rps | 525.7031 | 514.1677 | -11.5354 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | p95_ms | 746.18 | 772.26 | 26.08 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | p95_ok_ms | 732.03 | 755.84 | 23.81 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | rps | 538.6462 | 528.0726 | -10.5736 |
| redis_read_breaker | bus-mixed-v1 | 400 | ALL | selects_per_req | 0.8353 | 0.8291 | -0.0062 |
| redis_read_breaker | healthy | 20 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | search | ok_rps | 27.4158 | 27.4161 | 0.0003 |
| redis_read_breaker | healthy | 20 | search | p95_ms | 3.14 | 3.07 | -0.07 |
| redis_read_breaker | healthy | 20 | search | p95_ok_ms | 3.14 | 3.07 | -0.07 |
| redis_read_breaker | healthy | 20 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | locations | ok_rps | 7.4998 | 7.4999 | 0.0001 |
| redis_read_breaker | healthy | 20 | locations | p95_ms | 3.17 | 3.11 | -0.06 |
| redis_read_breaker | healthy | 20 | locations | p95_ok_ms | 3.17 | 3.11 | -0.06 |
| redis_read_breaker | healthy | 20 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | history | ok_rps | 7.5331 | 7.5333 | 0.0001 |
| redis_read_breaker | healthy | 20 | history | p95_ms | 6.97 | 6.79 | -0.18 |
| redis_read_breaker | healthy | 20 | history | p95_ok_ms | 6.97 | 6.79 | -0.18 |
| redis_read_breaker | healthy | 20 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | book | ok_rps | 7.2331 | 7.2333 | 0.0001 |
| redis_read_breaker | healthy | 20 | book | p95_ms | 11.05 | 10.6 | -0.45 |
| redis_read_breaker | healthy | 20 | book | p95_ok_ms | 11.05 | 10.6 | -0.45 |
| redis_read_breaker | healthy | 20 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | cancel | ok_rps | 7.2331 | 7.2333 | 0.0001 |
| redis_read_breaker | healthy | 20 | cancel | p95_ms | 9.87 | 9.89 | 0.02 |
| redis_read_breaker | healthy | 20 | cancel | p95_ok_ms | 9.87 | 9.89 | 0.02 |
| redis_read_breaker | healthy | 20 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | healthy | 20 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | healthy | 20 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | healthy | 20 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | ALL | ok_rps | 56.6984 | 56.7161 | 0.0177 |
| redis_read_breaker | healthy | 20 | ALL | p95_ms | 9.08 | 8.82 | -0.26 |
| redis_read_breaker | healthy | 20 | ALL | p95_ok_ms | 9.08 | 8.82 | -0.26 |
| redis_read_breaker | healthy | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | healthy | 20 | ALL | selects_per_req | 0.7972 | 0.7969 | -0.0002 |
| redis_read_breaker | healthy | 20 | ALL | user_selects_per_req | 0.0018 | 0.0018 | -0 |
| redis_read_breaker | timeout | 20 | book | error_pct | 0 | 0.5155 | 0.5155 |
| redis_read_breaker | timeout | 20 | book | http_503 | 0 | 2 | 2 |
| redis_read_breaker | timeout | 20 | book | http_503_pct | 0 | 0.5155 | 0.5155 |
| redis_read_breaker | timeout | 20 | book | ok_rps | 0.676 | 6.7818 | 6.1058 |
| redis_read_breaker | timeout | 20 | book | p95_ms | 2039.26 | 9.56 | -2029.7 |
| redis_read_breaker | timeout | 20 | book | p95_ok_ms | 2039.26 | 9.47 | -2029.79 |
| redis_read_breaker | timeout | 20 | history | error_pct | 0 | 0.6623 | 0.6623 |
| redis_read_breaker | timeout | 20 | history | http_503 | 0 | 3 | 3 |
| redis_read_breaker | timeout | 20 | history | http_503_pct | 0 | 0.6623 | 0.6623 |
| redis_read_breaker | timeout | 20 | history | ok_rps | 1.2394 | 7.2026 | 5.9632 |
| redis_read_breaker | timeout | 20 | history | p95_ms | 2008.32 | 6.03 | -2002.29 |
| redis_read_breaker | timeout | 20 | history | p95_ok_ms | 2008.32 | 5.92 | -2002.4 |
| redis_read_breaker | timeout | 20 | locations | error_pct | 0 | 0.6961 | 0.6961 |
| redis_read_breaker | timeout | 20 | locations | http_503 | 0 | 3 | 3 |
| redis_read_breaker | timeout | 20 | locations | http_503_pct | 0 | 0.6961 | 0.6961 |
| redis_read_breaker | timeout | 20 | locations | ok_rps | 1.2373 | 7.1217 | 5.8844 |
| redis_read_breaker | timeout | 20 | locations | p95_ms | 2005.83 | 2.97 | -2002.86 |
| redis_read_breaker | timeout | 20 | locations | p95_ok_ms | 2005.83 | 2.96 | -2002.87 |
| redis_read_breaker | timeout | 20 | search | error_pct | 0 | 0.5632 | 0.5632 |
| redis_read_breaker | timeout | 20 | search | http_503 | 0 | 9 | 9 |
| redis_read_breaker | timeout | 20 | search | http_503_pct | 0 | 0.5632 | 0.5632 |
| redis_read_breaker | timeout | 20 | search | ok_rps | 2.4787 | 25.9159 | 23.4372 |
| redis_read_breaker | timeout | 20 | search | p95_ms | 4031.7 | 7.69 | -4024.01 |
| redis_read_breaker | timeout | 20 | search | p95_ok_ms | 4031.7 | 7.67 | -4024.03 |
| redis_read_breaker | timeout | 20 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | timeout | 20 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | timeout | 20 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | timeout | 20 | cancel | ok_rps | 0.676 | 6.7818 | 6.1058 |
| redis_read_breaker | timeout | 20 | cancel | p95_ms | 2015.65 | 8.16 | -2007.49 |
| redis_read_breaker | timeout | 20 | cancel | p95_ok_ms | 2015.65 | 8.16 | -2007.49 |
| redis_read_breaker | timeout | 20 | ALL | error_pct | 0 | 0.5078 | 0.5078 |
| redis_read_breaker | timeout | 20 | ALL | fallback_active_peak | — | 2 | — |
| redis_read_breaker | timeout | 20 | ALL | fallback_count | — | 3282 | — |
| redis_read_breaker | timeout | 20 | ALL | fallback_rejected | — | 17 | — |
| redis_read_breaker | timeout | 20 | ALL | http_503 | 0 | 17 | 17 |
| redis_read_breaker | timeout | 20 | ALL | http_503_pct | 0 | 0.5078 | 0.5078 |
| redis_read_breaker | timeout | 20 | ALL | ok_rps | 6.2991 | 53.1212 | 46.8221 |
| redis_read_breaker | timeout | 20 | ALL | p95_ms | 4010.2 | 7.89 | -4002.31 |
| redis_read_breaker | timeout | 20 | ALL | p95_ok_ms | 4010.2 | 7.82 | -4002.38 |
| redis_read_breaker | timeout | 20 | ALL | pool_pending_peak | 5 | 0 | -5 |
| redis_read_breaker | timeout | 20 | ALL | selects_per_req | 2.3724 | 2.2654 | -0.1071 |
| redis_read_breaker | timeout | 20 | ALL | user_selects_per_req | 0.4107 | 0.3891 | -0.0216 |
| redis_read_breaker | offline | 20 | locations | error_pct | 0 | 0.4515 | 0.4515 |
| redis_read_breaker | offline | 20 | locations | http_503 | 0 | 2 | 2 |
| redis_read_breaker | offline | 20 | locations | http_503_pct | 0 | 0.4515 | 0.4515 |
| redis_read_breaker | offline | 20 | locations | ok_rps | 1.2377 | 7.3332 | 6.0956 |
| redis_read_breaker | offline | 20 | locations | p95_ms | 2004.96 | 2.92 | -2002.04 |
| redis_read_breaker | offline | 20 | locations | p95_ok_ms | 2004.96 | 2.91 | -2002.05 |
| redis_read_breaker | offline | 20 | history | error_pct | 0 | 0.4535 | 0.4535 |
| redis_read_breaker | offline | 20 | history | http_503 | 0 | 2 | 2 |
| redis_read_breaker | offline | 20 | history | http_503_pct | 0 | 0.4535 | 0.4535 |
| redis_read_breaker | offline | 20 | history | ok_rps | 1.2397 | 7.1831 | 5.9434 |
| redis_read_breaker | offline | 20 | history | p95_ms | 2009.56 | 5.86 | -2003.7 |
| redis_read_breaker | offline | 20 | history | p95_ok_ms | 2009.56 | 5.86 | -2003.7 |
| redis_read_breaker | offline | 20 | book | error_pct | 0 | 0.2381 | 0.2381 |
| redis_read_breaker | offline | 20 | book | http_503 | 0 | 1 | 1 |
| redis_read_breaker | offline | 20 | book | http_503_pct | 0 | 0.2381 | 0.2381 |
| redis_read_breaker | offline | 20 | book | ok_rps | 0.6762 | 6.9832 | 6.307 |
| redis_read_breaker | offline | 20 | book | p95_ms | 2032.12 | 8.44 | -2023.68 |
| redis_read_breaker | offline | 20 | book | p95_ok_ms | 2032.12 | 8.44 | -2023.68 |
| redis_read_breaker | offline | 20 | search | error_pct | 0 | 0.3793 | 0.3793 |
| redis_read_breaker | offline | 20 | search | http_503 | 0 | 6 | 6 |
| redis_read_breaker | offline | 20 | search | http_503_pct | 0 | 0.3793 | 0.3793 |
| redis_read_breaker | offline | 20 | search | ok_rps | 2.4794 | 26.2664 | 23.787 |
| redis_read_breaker | offline | 20 | search | p95_ms | 4021.55 | 7.59 | -4013.96 |
| redis_read_breaker | offline | 20 | search | p95_ok_ms | 4021.55 | 7.5 | -4014.05 |
| redis_read_breaker | offline | 20 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | offline | 20 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | offline | 20 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | offline | 20 | cancel | ok_rps | 0.6762 | 6.9832 | 6.307 |
| redis_read_breaker | offline | 20 | cancel | p95_ms | 2010.23 | 7.97 | -2002.26 |
| redis_read_breaker | offline | 20 | cancel | p95_ok_ms | 2010.23 | 7.97 | -2002.26 |
| redis_read_breaker | offline | 20 | ALL | error_pct | 0 | 0.3308 | 0.3308 |
| redis_read_breaker | offline | 20 | ALL | fallback_active_peak | — | 2 | — |
| redis_read_breaker | offline | 20 | ALL | fallback_count | — | 3285 | — |
| redis_read_breaker | offline | 20 | ALL | fallback_rejected | — | 11 | — |
| redis_read_breaker | offline | 20 | ALL | http_503 | 0 | 11 | 11 |
| redis_read_breaker | offline | 20 | ALL | http_503_pct | 0 | 0.3308 | 0.3308 |
| redis_read_breaker | offline | 20 | ALL | ok_rps | 6.3015 | 54.7484 | 48.4469 |
| redis_read_breaker | offline | 20 | ALL | p95_ms | 4009.18 | 7.74 | -4001.44 |
| redis_read_breaker | offline | 20 | ALL | p95_ok_ms | 4009.18 | 7.69 | -4001.49 |
| redis_read_breaker | offline | 20 | ALL | pool_pending_peak | 7 | 0 | -7 |
| redis_read_breaker | offline | 20 | ALL | selects_per_req | 2.3724 | 2.2602 | -0.1123 |
| redis_read_breaker | offline | 20 | ALL | user_selects_per_req | 0.4107 | 0.3833 | -0.0274 |
| redis_read_breaker | recovery | 20 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | locations | ok_rps | 7.4819 | 7.483 | 0.0011 |
| redis_read_breaker | recovery | 20 | locations | p95_ms | 2.74 | 2.75 | 0.01 |
| redis_read_breaker | recovery | 20 | locations | p95_ok_ms | 2.74 | 2.75 | 0.01 |
| redis_read_breaker | recovery | 20 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | history | ok_rps | 7.5331 | 7.5497 | 0.0166 |
| redis_read_breaker | recovery | 20 | history | p95_ms | 5.91 | 5.54 | -0.37 |
| redis_read_breaker | recovery | 20 | history | p95_ok_ms | 5.91 | 5.54 | -0.37 |
| redis_read_breaker | recovery | 20 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | book | ok_rps | 7.2831 | 7.2999 | 0.0168 |
| redis_read_breaker | recovery | 20 | book | p95_ms | 8.97 | 8.58 | -0.39 |
| redis_read_breaker | recovery | 20 | book | p95_ok_ms | 8.97 | 8.39 | -0.58 |
| redis_read_breaker | recovery | 20 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | search | ok_rps | 27.1658 | 27.3495 | 0.1837 |
| redis_read_breaker | recovery | 20 | search | p95_ms | 2.69 | 2.67 | -0.02 |
| redis_read_breaker | recovery | 20 | search | p95_ok_ms | 2.69 | 2.67 | -0.02 |
| redis_read_breaker | recovery | 20 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | cancel | ok_rps | 7.2831 | 7.2999 | 0.0168 |
| redis_read_breaker | recovery | 20 | cancel | p95_ms | 7.99 | 7.67 | -0.32 |
| redis_read_breaker | recovery | 20 | cancel | p95_ok_ms | 7.99 | 7.67 | -0.32 |
| redis_read_breaker | recovery | 20 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | recovery | 20 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | recovery | 20 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | recovery | 20 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | ALL | ok_rps | 56.8314 | 56.8828 | 0.0513 |
| redis_read_breaker | recovery | 20 | ALL | p95_ms | 7.52 | 7.13 | -0.39 |
| redis_read_breaker | recovery | 20 | ALL | p95_ok_ms | 7.52 | 7.13 | -0.39 |
| redis_read_breaker | recovery | 20 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | recovery | 20 | ALL | selects_per_req | 0.8006 | 0.7999 | -0.0007 |
| redis_read_breaker | recovery | 20 | ALL | user_selects_per_req | 0.0018 | 0.0018 | -0 |
| redis_read_breaker | healthy | 100 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | search | ok_rps | 126.7798 | 126.7803 | 0.0005 |
| redis_read_breaker | healthy | 100 | search | p95_ms | 2.83 | 2.84 | 0.01 |
| redis_read_breaker | healthy | 100 | search | p95_ok_ms | 2.83 | 2.84 | 0.01 |
| redis_read_breaker | healthy | 100 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | locations | ok_rps | 42.2143 | 42.2657 | 0.0513 |
| redis_read_breaker | healthy | 100 | locations | p95_ms | 2.77 | 2.76 | -0.01 |
| redis_read_breaker | healthy | 100 | locations | p95_ok_ms | 2.77 | 2.76 | -0.01 |
| redis_read_breaker | healthy | 100 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | history | ok_rps | 39.3322 | 39.3491 | 0.0168 |
| redis_read_breaker | healthy | 100 | history | p95_ms | 6.08 | 5.69 | -0.39 |
| redis_read_breaker | healthy | 100 | history | p95_ok_ms | 6.08 | 5.69 | -0.39 |
| redis_read_breaker | healthy | 100 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | book | ok_rps | 38.7479 | 38.7988 | 0.051 |
| redis_read_breaker | healthy | 100 | book | p95_ms | 11.68 | 11.2 | -0.48 |
| redis_read_breaker | healthy | 100 | book | p95_ok_ms | 11.68 | 11.2 | -0.48 |
| redis_read_breaker | healthy | 100 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | cancel | ok_rps | 38.7479 | 38.7988 | 0.051 |
| redis_read_breaker | healthy | 100 | cancel | p95_ms | 11.81 | 11.82 | 0.01 |
| redis_read_breaker | healthy | 100 | cancel | p95_ok_ms | 11.81 | 11.82 | 0.01 |
| redis_read_breaker | healthy | 100 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | healthy | 100 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | healthy | 100 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | healthy | 100 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | ALL | ok_rps | 285.1009 | 285.3415 | 0.2406 |
| redis_read_breaker | healthy | 100 | ALL | p95_ms | 8.52 | 8.53 | 0.01 |
| redis_read_breaker | healthy | 100 | ALL | p95_ok_ms | 8.52 | 8.53 | 0.01 |
| redis_read_breaker | healthy | 100 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | healthy | 100 | ALL | selects_per_req | 0.8246 | 0.8252 | 0.0006 |
| redis_read_breaker | healthy | 100 | ALL | user_selects_per_req | 0.0019 | 0.0019 | -0 |
| redis_read_breaker | timeout | 100 | book | error_pct | 0 | 4.7534 | 4.7534 |
| redis_read_breaker | timeout | 100 | book | http_503 | 0 | 107 | 107 |
| redis_read_breaker | timeout | 100 | book | http_503_pct | 0 | 4.7534 | 4.7534 |
| redis_read_breaker | timeout | 100 | book | ok_rps | 3.5746 | 35.0539 | 31.4793 |
| redis_read_breaker | timeout | 100 | book | p95_ms | 2071.31 | 13.08 | -2058.23 |
| redis_read_breaker | timeout | 100 | book | p95_ok_ms | 2071.31 | 12.75 | -2058.56 |
| redis_read_breaker | timeout | 100 | history | error_pct | 0 | 5.4599 | 5.4599 |
| redis_read_breaker | timeout | 100 | history | http_503 | 0 | 130 | 130 |
| redis_read_breaker | timeout | 100 | history | http_503_pct | 0 | 5.4599 | 5.4599 |
| redis_read_breaker | timeout | 100 | history | ok_rps | 6.4789 | 36.7379 | 30.259 |
| redis_read_breaker | timeout | 100 | history | p95_ms | 2008.31 | 6.92 | -2001.39 |
| redis_read_breaker | timeout | 100 | history | p95_ok_ms | 2008.31 | 6.85 | -2001.46 |
| redis_read_breaker | timeout | 100 | locations | error_pct | 0 | 5.6263 | 5.6263 |
| redis_read_breaker | timeout | 100 | locations | http_503 | 0 | 137 | 137 |
| redis_read_breaker | timeout | 100 | locations | http_503_pct | 0 | 5.6263 | 5.6263 |
| redis_read_breaker | timeout | 100 | locations | ok_rps | 6.8863 | 38.9288 | 32.0424 |
| redis_read_breaker | timeout | 100 | locations | p95_ms | 2005.22 | 3.82 | -2001.4 |
| redis_read_breaker | timeout | 100 | locations | p95_ok_ms | 2005.22 | 3.63 | -2001.59 |
| redis_read_breaker | timeout | 100 | search | error_pct | 0 | 5.5844 | 5.5844 |
| redis_read_breaker | timeout | 100 | search | http_503 | 0 | 420 | 420 |
| redis_read_breaker | timeout | 100 | search | http_503_pct | 0 | 5.5844 | 5.5844 |
| redis_read_breaker | timeout | 100 | search | ok_rps | 11.3939 | 115.7563 | 104.3624 |
| redis_read_breaker | timeout | 100 | search | p95_ms | 4062.79 | 9.4 | -4053.39 |
| redis_read_breaker | timeout | 100 | search | p95_ok_ms | 4062.79 | 9.32 | -4053.47 |
| redis_read_breaker | timeout | 100 | cancel | error_pct | 0 | 3.389 | 3.389 |
| redis_read_breaker | timeout | 100 | cancel | http_503 | 0 | 71 | 71 |
| redis_read_breaker | timeout | 100 | cancel | http_503_pct | 0 | 3.389 | 3.389 |
| redis_read_breaker | timeout | 100 | cancel | ok_rps | 3.5746 | 35.0539 | 31.4793 |
| redis_read_breaker | timeout | 100 | cancel | p95_ms | 2010.26 | 13.35 | -1996.91 |
| redis_read_breaker | timeout | 100 | cancel | p95_ok_ms | 2010.26 | 13.42 | -1996.84 |
| redis_read_breaker | timeout | 100 | ALL | error_pct | 0 | 5.3945 | 5.3945 |
| redis_read_breaker | timeout | 100 | ALL | fallback_active_peak | — | 3 | — |
| redis_read_breaker | timeout | 100 | ALL | fallback_count | — | 15924 | — |
| redis_read_breaker | timeout | 100 | ALL | fallback_rejected | — | 908 | — |
| redis_read_breaker | timeout | 100 | ALL | http_503 | 0 | 908 | 908 |
| redis_read_breaker | timeout | 100 | ALL | http_503_pct | 0 | 5.3945 | 5.3945 |
| redis_read_breaker | timeout | 100 | ALL | ok_rps | 31.9158 | 261.5308 | 229.615 |
| redis_read_breaker | timeout | 100 | ALL | p95_ms | 4009.49 | 10.3 | -3999.19 |
| redis_read_breaker | timeout | 100 | ALL | p95_ok_ms | 4009.49 | 10.18 | -3999.31 |
| redis_read_breaker | timeout | 100 | ALL | pool_pending_peak | 1 | 0 | -1 |
| redis_read_breaker | timeout | 100 | ALL | selects_per_req | 2.2427 | 2.141 | -0.1018 |
| redis_read_breaker | timeout | 100 | ALL | user_selects_per_req | 0.427 | 0.3848 | -0.0422 |
| redis_read_breaker | offline | 100 | locations | error_pct | 0 | 5.3557 | 5.3557 |
| redis_read_breaker | offline | 100 | locations | http_503 | 0 | 134 | 134 |
| redis_read_breaker | offline | 100 | locations | http_503_pct | 0 | 5.3557 | 5.3557 |
| redis_read_breaker | offline | 100 | locations | ok_rps | 6.8809 | 39.4647 | 32.5837 |
| redis_read_breaker | offline | 100 | locations | p95_ms | 2004.28 | 3.89 | -2000.39 |
| redis_read_breaker | offline | 100 | locations | p95_ok_ms | 2004.28 | 3.66 | -2000.62 |
| redis_read_breaker | offline | 100 | history | error_pct | 0 | 4.7174 | 4.7174 |
| redis_read_breaker | offline | 100 | history | http_503 | 0 | 111 | 111 |
| redis_read_breaker | offline | 100 | history | http_503_pct | 0 | 4.7174 | 4.7174 |
| redis_read_breaker | offline | 100 | history | ok_rps | 6.483 | 37.3122 | 30.8293 |
| redis_read_breaker | offline | 100 | history | p95_ms | 2007.05 | 6.99 | -2000.06 |
| redis_read_breaker | offline | 100 | history | p95_ok_ms | 2007.05 | 6.85 | -2000.2 |
| redis_read_breaker | offline | 100 | book | error_pct | 0 | 4.6112 | 4.6112 |
| redis_read_breaker | offline | 100 | book | http_503 | 0 | 102 | 102 |
| redis_read_breaker | offline | 100 | book | http_503_pct | 0 | 4.6112 | 4.6112 |
| redis_read_breaker | offline | 100 | book | ok_rps | 3.5768 | 35.1625 | 31.5857 |
| redis_read_breaker | offline | 100 | book | p95_ms | 2062.2 | 12.47 | -2049.73 |
| redis_read_breaker | offline | 100 | book | p95_ok_ms | 2062.2 | 12.35 | -2049.85 |
| redis_read_breaker | offline | 100 | search | error_pct | 0 | 5.3082 | 5.3082 |
| redis_read_breaker | offline | 100 | search | http_503 | 0 | 397 | 397 |
| redis_read_breaker | offline | 100 | search | http_503_pct | 0 | 5.3082 | 5.3082 |
| redis_read_breaker | offline | 100 | search | ok_rps | 11.4011 | 118.0193 | 106.6182 |
| redis_read_breaker | offline | 100 | search | p95_ms | 4046.53 | 9.3 | -4037.23 |
| redis_read_breaker | offline | 100 | search | p95_ok_ms | 4046.53 | 9.22 | -4037.31 |
| redis_read_breaker | offline | 100 | cancel | error_pct | 0 | 3.2967 | 3.2967 |
| redis_read_breaker | offline | 100 | cancel | http_503 | 0 | 72 | 72 |
| redis_read_breaker | offline | 100 | cancel | http_503_pct | 0 | 3.2967 | 3.2967 |
| redis_read_breaker | offline | 100 | cancel | ok_rps | 3.5768 | 35.1958 | 31.619 |
| redis_read_breaker | offline | 100 | cancel | p95_ms | 2008.73 | 12.94 | -1995.79 |
| redis_read_breaker | offline | 100 | cancel | p95_ok_ms | 2008.73 | 13.05 | -1995.68 |
| redis_read_breaker | offline | 100 | ALL | error_pct | 0 | 4.7906 | 4.7906 |
| redis_read_breaker | offline | 100 | ALL | fallback_active_peak | — | 3 | — |
| redis_read_breaker | offline | 100 | ALL | fallback_count | — | 15959 | — |
| redis_read_breaker | offline | 100 | ALL | fallback_rejected | — | 803 | — |
| redis_read_breaker | offline | 100 | ALL | http_503 | 0 | 803 | 803 |
| redis_read_breaker | offline | 100 | ALL | http_503_pct | 0 | 4.7906 | 4.7906 |
| redis_read_breaker | offline | 100 | ALL | ok_rps | 31.9358 | 265.9517 | 234.0159 |
| redis_read_breaker | offline | 100 | ALL | p95_ms | 4008.9 | 10.21 | -3998.69 |
| redis_read_breaker | offline | 100 | ALL | p95_ok_ms | 4008.9 | 10.07 | -3998.83 |
| redis_read_breaker | offline | 100 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | offline | 100 | ALL | selects_per_req | 2.2427 | 2.1492 | -0.0935 |
| redis_read_breaker | offline | 100 | ALL | user_selects_per_req | 0.427 | 0.3875 | -0.0395 |
| redis_read_breaker | recovery | 100 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | locations | ok_rps | 41.9587 | 41.9657 | 0.007 |
| redis_read_breaker | recovery | 100 | locations | p95_ms | 2.63 | 2.65 | 0.02 |
| redis_read_breaker | recovery | 100 | locations | p95_ok_ms | 2.63 | 2.65 | 0.02 |
| redis_read_breaker | recovery | 100 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | book | ok_rps | 38.8809 | 38.7157 | -0.1652 |
| redis_read_breaker | recovery | 100 | book | p95_ms | 10.8 | 11.19 | 0.39 |
| redis_read_breaker | recovery | 100 | book | p95_ok_ms | 10.8 | 11.04 | 0.24 |
| redis_read_breaker | recovery | 100 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | history | ok_rps | 39.2642 | 39.249 | -0.0152 |
| redis_read_breaker | recovery | 100 | history | p95_ms | 5.44 | 5.6 | 0.16 |
| redis_read_breaker | recovery | 100 | history | p95_ok_ms | 5.44 | 5.59 | 0.15 |
| redis_read_breaker | recovery | 100 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | search | ok_rps | 126.2088 | 126.1801 | -0.0287 |
| redis_read_breaker | recovery | 100 | search | p95_ms | 2.71 | 2.8 | 0.09 |
| redis_read_breaker | recovery | 100 | search | p95_ok_ms | 2.71 | 2.8 | 0.09 |
| redis_read_breaker | recovery | 100 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | cancel | ok_rps | 38.8809 | 38.7157 | -0.1652 |
| redis_read_breaker | recovery | 100 | cancel | p95_ms | 11.7 | 11.74 | 0.04 |
| redis_read_breaker | recovery | 100 | cancel | p95_ok_ms | 11.7 | 11.74 | 0.04 |
| redis_read_breaker | recovery | 100 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | recovery | 100 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | recovery | 100 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | recovery | 100 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | ALL | ok_rps | 285.5322 | 285.1426 | -0.3896 |
| redis_read_breaker | recovery | 100 | ALL | p95_ms | 8.11 | 8.47 | 0.36 |
| redis_read_breaker | recovery | 100 | ALL | p95_ok_ms | 8.11 | 8.41 | 0.3 |
| redis_read_breaker | recovery | 100 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | recovery | 100 | ALL | selects_per_req | 0.8264 | 0.8264 | 0 |
| redis_read_breaker | recovery | 100 | ALL | user_selects_per_req | 0.0019 | 0.0019 | 0 |
| redis_read_breaker | healthy | 400 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | search | ok_rps | 495.583 | 493.5588 | -2.0242 |
| redis_read_breaker | healthy | 400 | search | p95_ms | 5.34 | 7.47 | 2.13 |
| redis_read_breaker | healthy | 400 | search | p95_ok_ms | 5.34 | 7.47 | 2.13 |
| redis_read_breaker | healthy | 400 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | locations | ok_rps | 164.9668 | 164.4198 | -0.547 |
| redis_read_breaker | healthy | 400 | locations | p95_ms | 5.61 | 8.02 | 2.41 |
| redis_read_breaker | healthy | 400 | locations | p95_ok_ms | 5.61 | 8.02 | 2.41 |
| redis_read_breaker | healthy | 400 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | history | ok_rps | 161.3538 | 160.3447 | -1.0091 |
| redis_read_breaker | healthy | 400 | history | p95_ms | 10.21 | 14.06 | 3.85 |
| redis_read_breaker | healthy | 400 | history | p95_ok_ms | 10.21 | 14.06 | 3.85 |
| redis_read_breaker | healthy | 400 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | book | ok_rps | 121.2776 | 96.9387 | -24.3389 |
| redis_read_breaker | healthy | 400 | book | p95_ms | 135.38 | 222.47 | 87.09 |
| redis_read_breaker | healthy | 400 | book | p95_ok_ms | 135.38 | 222.47 | 87.09 |
| redis_read_breaker | healthy | 400 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | cancel | ok_rps | 121.2776 | 96.9387 | -24.3389 |
| redis_read_breaker | healthy | 400 | cancel | p95_ms | 131.78 | 216.65 | 84.87 |
| redis_read_breaker | healthy | 400 | cancel | p95_ok_ms | 131.78 | 216.65 | 84.87 |
| redis_read_breaker | healthy | 400 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | healthy | 400 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | healthy | 400 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | healthy | 400 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | ALL | ok_rps | 1064.4587 | 1012.2006 | -52.2581 |
| redis_read_breaker | healthy | 400 | ALL | p95_ms | 96.51 | 166.28 | 69.77 |
| redis_read_breaker | healthy | 400 | ALL | p95_ok_ms | 96.51 | 166.28 | 69.77 |
| redis_read_breaker | healthy | 400 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | healthy | 400 | ALL | selects_per_req | 0.7622 | 0.7035 | -0.0586 |
| redis_read_breaker | healthy | 400 | ALL | user_selects_per_req | 0.0021 | 0.0022 | 0.0001 |
| redis_read_breaker | timeout | 400 | history | error_pct | 0 | 54.7871 | 54.7871 |
| redis_read_breaker | timeout | 400 | history | http_503 | 0 | 5276 | 5276 |
| redis_read_breaker | timeout | 400 | history | http_503_pct | 0 | 54.7871 | 54.7871 |
| redis_read_breaker | timeout | 400 | history | ok_rps | 12.6036 | 72.4232 | 59.8197 |
| redis_read_breaker | timeout | 400 | history | p95_ms | 5467.02 | 18.28 | -5448.74 |
| redis_read_breaker | timeout | 400 | history | p95_ok_ms | 5467.02 | 20.07 | -5446.95 |
| redis_read_breaker | timeout | 400 | book | error_pct | 0 | 53.7835 | 53.7835 |
| redis_read_breaker | timeout | 400 | book | http_503 | 0 | 3500 | 3500 |
| redis_read_breaker | timeout | 400 | book | http_503_pct | 0 | 53.7835 | 53.7835 |
| redis_read_breaker | timeout | 400 | book | ok_rps | 7.0405 | 50.2608 | 43.2203 |
| redis_read_breaker | timeout | 400 | book | p95_ms | 5478.47 | 32.77 | -5445.7 |
| redis_read_breaker | timeout | 400 | book | p95_ok_ms | 5478.47 | 41.33 | -5437.14 |
| redis_read_breaker | timeout | 400 | locations | error_pct | 0 | 55.817 | 55.817 |
| redis_read_breaker | timeout | 400 | locations | http_503 | 0 | 5479 | 5479 |
| redis_read_breaker | timeout | 400 | locations | http_503_pct | 0 | 55.817 | 55.817 |
| redis_read_breaker | timeout | 400 | locations | ok_rps | 12.799 | 72.1405 | 59.3415 |
| redis_read_breaker | timeout | 400 | locations | p95_ms | 5468 | 15.04 | -5452.96 |
| redis_read_breaker | timeout | 400 | locations | p95_ok_ms | 5468 | 14.13 | -5453.87 |
| redis_read_breaker | timeout | 400 | search | error_pct | 0 | 55.7379 | 55.7379 |
| redis_read_breaker | timeout | 400 | search | http_503 | 0 | 16273 | 16273 |
| redis_read_breaker | timeout | 400 | search | http_503_pct | 0 | 55.7379 | 55.7379 |
| redis_read_breaker | timeout | 400 | search | ok_rps | 28.1578 | 212.7152 | 184.5574 |
| redis_read_breaker | timeout | 400 | search | p95_ms | 7460.87 | 20.2 | -7440.67 |
| redis_read_breaker | timeout | 400 | search | p95_ok_ms | 7460.87 | 22.26 | -7438.61 |
| redis_read_breaker | timeout | 400 | cancel | error_pct | 0 | 49.209 | 49.209 |
| redis_read_breaker | timeout | 400 | cancel | http_503 | 0 | 2955 | 2955 |
| redis_read_breaker | timeout | 400 | cancel | http_503_pct | 0 | 49.209 | 49.209 |
| redis_read_breaker | timeout | 400 | cancel | ok_rps | 7.0405 | 50.2114 | 43.1709 |
| redis_read_breaker | timeout | 400 | cancel | p95_ms | 4209.11 | 34.05 | -4175.06 |
| redis_read_breaker | timeout | 400 | cancel | p95_ok_ms | 4209.11 | 41.85 | -4167.26 |
| redis_read_breaker | timeout | 400 | ALL | error_pct | 0 | 54.6215 | 54.6215 |
| redis_read_breaker | timeout | 400 | ALL | fallback_active_peak | — | 3 | — |
| redis_read_breaker | timeout | 400 | ALL | fallback_count | — | 27832 | — |
| redis_read_breaker | timeout | 400 | ALL | fallback_rejected | — | 33501 | — |
| redis_read_breaker | timeout | 400 | ALL | http_503 | 0 | 33501 | 33501 |
| redis_read_breaker | timeout | 400 | ALL | http_503_pct | 0 | 54.6215 | 54.6215 |
| redis_read_breaker | timeout | 400 | ALL | ok_rps | 67.6914 | 459.8375 | 392.1461 |
| redis_read_breaker | timeout | 400 | ALL | p95_ms | 7407.2 | 22.27 | -7384.93 |
| redis_read_breaker | timeout | 400 | ALL | p95_ok_ms | 7407.2 | 26.39 | -7380.81 |
| redis_read_breaker | timeout | 400 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | timeout | 400 | ALL | selects_per_req | 2.22 | 1.0091 | -1.211 |
| redis_read_breaker | timeout | 400 | ALL | user_selects_per_req | 0.3942 | 0.1711 | -0.2231 |
| redis_read_breaker | offline | 400 | locations | error_pct | 0 | 55.2957 | 55.2957 |
| redis_read_breaker | offline | 400 | locations | http_503 | 0 | 5417 | 5417 |
| redis_read_breaker | offline | 400 | locations | http_503_pct | 0 | 55.2957 | 55.2957 |
| redis_read_breaker | offline | 400 | locations | ok_rps | 12.8941 | 72.9404 | 60.0463 |
| redis_read_breaker | offline | 400 | locations | p95_ms | 5485.68 | 15.3 | -5470.38 |
| redis_read_breaker | offline | 400 | locations | p95_ok_ms | 5485.68 | 14.72 | -5470.96 |
| redis_read_breaker | offline | 400 | book | error_pct | 0 | 55.0527 | 55.0527 |
| redis_read_breaker | offline | 400 | book | http_503 | 0 | 3601 | 3601 |
| redis_read_breaker | offline | 400 | book | http_503_pct | 0 | 55.0527 | 55.0527 |
| redis_read_breaker | offline | 400 | book | ok_rps | 7.0296 | 48.3936 | 41.364 |
| redis_read_breaker | offline | 400 | book | p95_ms | 5486.51 | 32.51 | -5454 |
| redis_read_breaker | offline | 400 | book | p95_ok_ms | 5486.51 | 38.82 | -5447.69 |
| redis_read_breaker | offline | 400 | history | error_pct | 0 | 55.2735 | 55.2735 |
| redis_read_breaker | offline | 400 | history | http_503 | 0 | 5318 | 5318 |
| redis_read_breaker | offline | 400 | history | http_503_pct | 0 | 55.2735 | 55.2735 |
| redis_read_breaker | offline | 400 | history | ok_rps | 12.6413 | 71.9405 | 59.2992 |
| redis_read_breaker | offline | 400 | history | p95_ms | 5489.88 | 18.74 | -5471.14 |
| redis_read_breaker | offline | 400 | history | p95_ok_ms | 5489.88 | 20.51 | -5469.37 |
| redis_read_breaker | offline | 400 | search | error_pct | 0 | 55.6786 | 55.6786 |
| redis_read_breaker | offline | 400 | search | http_503 | 0 | 16286 | 16286 |
| redis_read_breaker | offline | 400 | search | http_503_pct | 0 | 55.6786 | 55.6786 |
| redis_read_breaker | offline | 400 | search | ok_rps | 28.1408 | 213.6963 | 185.5555 |
| redis_read_breaker | offline | 400 | search | p95_ms | 7470.9 | 20.39 | -7450.51 |
| redis_read_breaker | offline | 400 | search | p95_ok_ms | 7470.9 | 22.61 | -7448.29 |
| redis_read_breaker | offline | 400 | cancel | error_pct | 0 | 50.2777 | 50.2777 |
| redis_read_breaker | offline | 400 | cancel | http_503 | 0 | 2987 | 2987 |
| redis_read_breaker | offline | 400 | cancel | http_503_pct | 0 | 50.2777 | 50.2777 |
| redis_read_breaker | offline | 400 | cancel | ok_rps | 7.0296 | 48.2936 | 41.264 |
| redis_read_breaker | offline | 400 | cancel | p95_ms | 4212.09 | 32.66 | -4179.43 |
| redis_read_breaker | offline | 400 | cancel | p95_ok_ms | 4212.09 | 38.33 | -4173.76 |
| redis_read_breaker | offline | 400 | ALL | error_pct | 0 | 54.9245 | 54.9245 |
| redis_read_breaker | offline | 400 | ALL | fallback_active_peak | — | 3 | — |
| redis_read_breaker | offline | 400 | ALL | fallback_count | — | 27460 | — |
| redis_read_breaker | offline | 400 | ALL | fallback_rejected | — | 33589 | — |
| redis_read_breaker | offline | 400 | ALL | http_503 | 0 | 33589 | 33589 |
| redis_read_breaker | offline | 400 | ALL | http_503_pct | 0 | 54.9245 | 54.9245 |
| redis_read_breaker | offline | 400 | ALL | ok_rps | 67.747 | 454.44 | 386.693 |
| redis_read_breaker | offline | 400 | ALL | p95_ms | 7408.77 | 22.54 | -7386.23 |
| redis_read_breaker | offline | 400 | ALL | p95_ok_ms | 7408.77 | 26.6 | -7382.17 |
| redis_read_breaker | offline | 400 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | offline | 400 | ALL | selects_per_req | 2.2198 | 0.9971 | -1.2226 |
| redis_read_breaker | offline | 400 | ALL | user_selects_per_req | 0.3941 | 0.1662 | -0.2279 |
| redis_read_breaker | recovery | 400 | locations | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | locations | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | locations | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | locations | ok_rps | 164.9322 | 164.5068 | -0.4254 |
| redis_read_breaker | recovery | 400 | locations | p95_ms | 5.05 | 7.01 | 1.96 |
| redis_read_breaker | recovery | 400 | locations | p95_ok_ms | 5.05 | 7.01 | 1.96 |
| redis_read_breaker | recovery | 400 | book | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | book | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | book | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | book | ok_rps | 115.9309 | 102.8188 | -13.1121 |
| redis_read_breaker | recovery | 400 | book | p95_ms | 131.82 | 187.35 | 55.53 |
| redis_read_breaker | recovery | 400 | book | p95_ok_ms | 131.82 | 188.42 | 56.6 |
| redis_read_breaker | recovery | 400 | history | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | history | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | history | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | history | ok_rps | 161.2034 | 160.5151 | -0.6883 |
| redis_read_breaker | recovery | 400 | history | p95_ms | 9.27 | 12.24 | 2.97 |
| redis_read_breaker | recovery | 400 | history | p95_ok_ms | 9.27 | 12.24 | 2.97 |
| redis_read_breaker | recovery | 400 | search | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | search | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | search | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | search | ok_rps | 495.1962 | 493.903 | -1.2932 |
| redis_read_breaker | recovery | 400 | search | p95_ms | 4.81 | 6.51 | 1.7 |
| redis_read_breaker | recovery | 400 | search | p95_ok_ms | 4.81 | 6.51 | 1.7 |
| redis_read_breaker | recovery | 400 | cancel | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | cancel | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | cancel | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | cancel | ok_rps | 115.9309 | 102.8188 | -13.1121 |
| redis_read_breaker | recovery | 400 | cancel | p95_ms | 127.89 | 183.52 | 55.63 |
| redis_read_breaker | recovery | 400 | cancel | p95_ok_ms | 127.89 | 184.73 | 56.84 |
| redis_read_breaker | recovery | 400 | ALL | error_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | ALL | fallback_active_peak | — | 0 | — |
| redis_read_breaker | recovery | 400 | ALL | fallback_count | — | 0 | — |
| redis_read_breaker | recovery | 400 | ALL | fallback_rejected | — | 0 | — |
| redis_read_breaker | recovery | 400 | ALL | http_503 | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | ALL | http_503_pct | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | ALL | ok_rps | 1054.5009 | 1024.5626 | -29.9383 |
| redis_read_breaker | recovery | 400 | ALL | p95_ms | 101.11 | 142.04 | 40.93 |
| redis_read_breaker | recovery | 400 | ALL | p95_ok_ms | 101.11 | 142.04 | 40.93 |
| redis_read_breaker | recovery | 400 | ALL | pool_pending_peak | 0 | 0 | 0 |
| redis_read_breaker | recovery | 400 | ALL | selects_per_req | 0.7646 | 0.7188 | -0.0458 |
| redis_read_breaker | recovery | 400 | ALL | user_selects_per_req | 0.0021 | 0.0021 | 0.0001 |

## Đối soát

| Cặp | Kiểm tra | Chỉ số | Trước | Sau |
|---|---|---|---|---|
| redis_read_breaker | common_20 | verified | true | true |
| redis_read_breaker | common_20 | seat_mismatches | 0 | 0 |
| redis_read_breaker | common_20 | pending | 0 | 0 |
| redis_read_breaker | common_20 | created | 956 | 955 |
| redis_read_breaker | common_20 | cancelled | 956 | 955 |
| redis_read_breaker | common_20 | http_books | 956 | 955 |
| redis_read_breaker | common_20 | http_cancels | 956 | 955 |
| redis_read_breaker | common_20 | accounts | 479 | 479 |
| redis_read_breaker | common_20 | http_accounts | 479 | 479 |
| redis_read_breaker | common_20 | queued | 0 | 0 |
| redis_read_breaker | common_20 | missing_receipts | 0 | 0 |
| redis_read_breaker | common_20 | duplicate_receipts | 0 | 0 |
| redis_read_breaker | common_100 | verified | true | true |
| redis_read_breaker | common_100 | seat_mismatches | 0 | 0 |
| redis_read_breaker | common_100 | pending | 0 | 0 |
| redis_read_breaker | common_100 | created | 4659 | 4663 |
| redis_read_breaker | common_100 | cancelled | 4659 | 4663 |
| redis_read_breaker | common_100 | http_books | 4659 | 4663 |
| redis_read_breaker | common_100 | http_cancels | 4659 | 4663 |
| redis_read_breaker | common_100 | accounts | 2339 | 2338 |
| redis_read_breaker | common_100 | http_accounts | 2339 | 2338 |
| redis_read_breaker | common_100 | queued | 0 | 0 |
| redis_read_breaker | common_100 | missing_receipts | 0 | 0 |
| redis_read_breaker | common_100 | duplicate_receipts | 0 | 0 |
| redis_read_breaker | common_400 | verified | false | false |
| redis_read_breaker | common_400 | seat_mismatches | 0 | 0 |
| redis_read_breaker | common_400 | pending | 68 | 44 |
| redis_read_breaker | common_400 | created | 6551 | 6333 |
| redis_read_breaker | common_400 | cancelled | 6483 | 6289 |
| redis_read_breaker | common_400 | http_books | 6551 | 6333 |
| redis_read_breaker | common_400 | http_cancels | 6483 | 6289 |
| redis_read_breaker | common_400 | accounts | 4735 | 4751 |
| redis_read_breaker | common_400 | http_accounts | 4735 | 4751 |
| redis_read_breaker | common_400 | queued | 0 | 0 |
| redis_read_breaker | common_400 | missing_receipts | 0 | 0 |
| redis_read_breaker | common_400 | duplicate_receipts | 0 | 0 |
| redis_read_breaker | healthy_20 | seat_mismatches | 0 | 0 |
| redis_read_breaker | healthy_20 | pending_cancellations | 0 | 0 |
| redis_read_breaker | timeout_20 | seat_mismatches | 0 | 0 |
| redis_read_breaker | timeout_20 | pending_cancellations | 0 | 0 |
| redis_read_breaker | offline_20 | seat_mismatches | 0 | 0 |
| redis_read_breaker | offline_20 | pending_cancellations | 0 | 0 |
| redis_read_breaker | recovery_20 | seat_mismatches | 0 | 0 |
| redis_read_breaker | recovery_20 | pending_cancellations | 0 | 0 |
| redis_read_breaker | circuit_20 | states | — | ["OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "CLOSED"] |
| redis_read_breaker | circuit_20 | opened | — | true |
| redis_read_breaker | circuit_20 | recovered | — | true |
| redis_read_breaker | circuit_20 | metrics_available | — | true |
| redis_read_breaker | healthy_100 | seat_mismatches | 0 | 0 |
| redis_read_breaker | healthy_100 | pending_cancellations | 0 | 0 |
| redis_read_breaker | timeout_100 | seat_mismatches | 0 | 0 |
| redis_read_breaker | timeout_100 | pending_cancellations | 0 | 2 |
| redis_read_breaker | offline_100 | seat_mismatches | 0 | 0 |
| redis_read_breaker | offline_100 | pending_cancellations | 0 | 1 |
| redis_read_breaker | recovery_100 | seat_mismatches | 0 | 0 |
| redis_read_breaker | recovery_100 | pending_cancellations | 0 | 0 |
| redis_read_breaker | circuit_100 | states | — | ["OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "CLOSED"] |
| redis_read_breaker | circuit_100 | opened | — | true |
| redis_read_breaker | circuit_100 | recovered | — | true |
| redis_read_breaker | circuit_100 | metrics_available | — | true |
| redis_read_breaker | healthy_400 | seat_mismatches | 0 | 0 |
| redis_read_breaker | healthy_400 | pending_cancellations | 0 | 0 |
| redis_read_breaker | timeout_400 | seat_mismatches | 0 | 0 |
| redis_read_breaker | timeout_400 | pending_cancellations | 0 | 17 |
| redis_read_breaker | offline_400 | seat_mismatches | 0 | 0 |
| redis_read_breaker | offline_400 | pending_cancellations | 0 | 16 |
| redis_read_breaker | recovery_400 | seat_mismatches | 0 | 0 |
| redis_read_breaker | recovery_400 | pending_cancellations | 0 | 0 |
| redis_read_breaker | circuit_400 | states | — | ["OPEN", "HALF_OPEN", "CLOSED", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "OPEN", "HALF_OPEN", "CLOSED"] |
| redis_read_breaker | circuit_400 | opened | — | true |
| redis_read_breaker | circuit_400 | recovered | — | true |
| redis_read_breaker | circuit_400 | metrics_available | — | true |

## Lưu ý khi đọc kết quả

- after · common_400 · verified chưa đạt
- after · offline_100 · kiểm tra ghế và lượt hủy còn chờ
- after · offline_400 · kiểm tra ghế và lượt hủy còn chờ
- after · timeout_100 · kiểm tra ghế và lượt hủy còn chờ
- after · timeout_400 · kiểm tra ghế và lượt hủy còn chờ
- before · common_400 · verified chưa đạt

Đọc mã HTTP, số mẫu và số liệu từng lượt trong runs.csv. Xem SQL theo từng lượt trong sql.csv nếu có truy vấn SELECT. Không cộng dòng ALL với từng thao tác.
