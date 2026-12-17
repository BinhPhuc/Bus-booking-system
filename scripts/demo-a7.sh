#!/usr/bin/env bash
set -euo pipefail

backend_address() {
    docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}:8085' "busbooking-$1"
}

first=$(backend_address backend-1)
second=$(backend_address backend-2)
run="$(date +%s)-$$"
count1=0
count2=0

echo 'Client → nginx  |  GET http://localhost:8086/api/locations'
printf 'backend-1 = %s     backend-2 = %s\n\n' "$first" "$second"

for i in {1..6}; do
    # Tag only this request so unrelated access log entries cannot affect the count.
    path="/api/locations?a7=$run-$i"
    status=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "http://localhost:8086$path")
    if [[ $status != 200 ]]; then
        echo "Yêu cầu $i nhận HTTP $status. Dừng demo." >&2
        exit 1
    fi

    # The access log can arrive just after curl receives the response.
    for attempt in {1..10}; do
        upstream=$(docker logs --tail 100 busbooking-nginx 2>&1 |
            awk -v path="$path" '$3 == path && $5 == 200 { sub(/^upstream=/, "", $6); print $6 }')
        [[ -n $upstream ]] && break
        sleep 0.1
    done

    case "$upstream" in
        "$first")  backend=backend-1; ((count1 += 1)) ;;
        "$second") backend=backend-2; ((count2 += 1)) ;;
        *)
            echo "Không xác định được backend cho $path (upstream=${upstream:-?})." >&2
            exit 1
            ;;
    esac
    printf '  #%d   HTTP %s   nginx → %s   (%s)\n' "$i" "$status" "$backend" "$upstream"
    if (( i < 6 )); then sleep 1; fi
done

printf '\nbackend-1 nhận %d/6 yêu cầu  |  backend-2 nhận %d/6 yêu cầu\n' "$count1" "$count2"
if (( count1 == 0 || count2 == 0 )); then
    echo 'Lần chạy này chỉ ghi nhận một backend xử lý yêu cầu.' >&2
    exit 1
fi
