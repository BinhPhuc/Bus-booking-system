# Monitoring

Prometheus scrapes `/actuator/prometheus` on both backend instances. When started with Compose, Grafana automatically loads the Prometheus data source and the [Bus Booking - Service Overview dashboard](http://localhost:3000/d/busbooking-a5-overview/bus-booking-service-overview). To change the dashboard, edit [busbooking-overview.json](grafana/dashboards/busbooking-overview.json). Grafana checks for changes every 30 seconds.

The dashboard shows request rate by route, HTTP p95 latency, the 5xx error rate, and HikariCP active, idle, pending, and maximum connections. It uses the existing Micrometer HTTP and HikariCP metrics; correlation IDs are kept in logs rather than metric labels to avoid high-cardinality time series.

Each HTTP request has an `X-Correlation-ID`. Supply a safe value to carry it across calls, or read the generated value from the response header. Application logs are JSON and include that value as `correlationId`. To find a request in a backend container log, run:

```powershell
docker logs busbooking-backend-1 --since=10m 2>&1 | Select-String '"correlationId":"YOUR_ID"'
```

Use the corresponding backend container name when searching the other instance. Request and response bodies and credential headers are not logged; sensitive credential fields and assignments are redacted before JSON serialization.
