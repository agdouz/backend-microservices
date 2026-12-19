# Handoff to Hossam — EnergyTwin Smart

## Status Summary

All coding, unit/integration tests, and production builds for Sprints 6 and 7 are **complete**:

- **`threshold-service` (port `8083`)**:
  - Flyway schema `V1__init.sql` (`threshold` and `alert` tables, unique constraints, no cross-service foreign keys)
  - REST API: `POST/GET /api/thresholds`, `GET/PUT/DELETE /api/thresholds/{id}` (creator-only `403`, missing `404`, duplicate `409`), `GET /api/alerts` (filters + paging), `PATCH /api/alerts/{id}/ack` (`409` if already acknowledged)
  - RabbitMQ: consumes `ForecastCreated` from `threshold.q.forecasts` (same DLQ args + trusted package `ma.emsi.energytwin.common.events`), evaluates idempotently per `(forecastId, thresholdId)`, publishes `AlertRaised` to `energytwin.events` (`threshold.alert.raised`)
  - WebSocket STOMP endpoint `/ws/alerts` pushing `AlertDto` to `/topic/alerts` and `/topic/alerts/{buildingId}`, validating JWT on STOMP `CONNECT`
  - JUnit integration test `ThresholdFlowTest` passing
- **React Dashboard (`frontend/`, port `3000`)**:
  - Vite + React + TypeScript app talking only to the API Gateway (`http://localhost:8080`)
  - Login/Register with JWT Bearer + automatic refresh (`/api/auth/refresh`)
  - Building overview + consumption history + forecast with 90% CI + live WebSocket alerts
  - Thresholds CRUD, Alerts history + ack, Model comparison & accuracy, CSV import + job polling
  - Multi-stage `Dockerfile` + `nginx.conf`
- **Observability & Operations (Sprint 7)**:
  - Micrometer Prometheus (`/actuator/prometheus`) + Brave/Zipkin tracing added to all 6 Java services
  - `monitoring/prometheus.yml` and pre-provisioned Grafana dashboard (`monitoring/grafana/dashboards/energytwin-overview.json`)
  - `docker-compose.yml` updated with `threshold-service`, `frontend`, `zipkin` (`9411`), `prometheus` (`9090`), and `grafana` (`3001`)
  - `.dockerignore` and `frontend/.dockerignore` added
  - REST tests (`requests.http`, `tests/EnergyTwin.postman_collection.json`), load tests (`tests/load-test.mjs`, `tests/k6-load-test.js`), demo script (`scripts/demo.ps1`), and updated `README.md`

### Verified Locally
- `mvn install` -> **BUILD SUCCESS** across all 8 Maven artifacts (including `AuthFlowTest`, `MeterFlowTest`, `AiResilienceTest`, `ForecastFlowTest`, `ThresholdFlowTest`)
- `npm run build` in `frontend/` -> **0 errors** (`tsc -b && vite build`)
- `docker compose --env-file .env.example config --quiet` -> **exit code 0**
- No `.env` or secrets are committed (use `.env.example` as the template).

---

## Remaining Tasks (Live Verification & Team Decisions)

1. **First live `docker compose up --build` run**
   - Could not finish on Mouad's machine because drive `C:` ran out of disk space (~522 MB free) while pulling base images.
   - Steps:
     ```powershell
     Copy-Item .env.example .env   # fill in DB_PASSWORD, JWT_SECRET, ADMIN_BOOTSTRAP_PASSWORD
     mvn -DskipTests package
     docker compose up --build -d
     ```
   - Tip: if Docker BuildKit uses too much memory/disk, run with `$env:COMPOSE_PARALLEL_LIMIT = "1"`.
   - Fix any runtime/networking issue if one appears on the first startup, and confirm all services register in Eureka (`http://localhost:8761`).

2. **Full End-to-End Test with Python `ai-inference` (port `8000`)**
   - Start `inference_service/` separately: `python -m uvicorn app:app --port 8000`.
   - Open `http://localhost:3000` and walk through the Definition of Done:
     1. Log in (or register)
     2. Create a building (`ADMIN`) and import `sample-data/sample_B_72h.csv`
     3. Run a forecast (check predicted value + 90% confidence interval)
     4. Create a threshold below the predicted value
     5. Run a forecast again and confirm the alert appears **live** over WebSocket
     6. Acknowledge the alert
   - Check observability UIs:
     - Prometheus targets: `http://localhost:9090`
     - Grafana (`EnergyTwin Smart Overview` dashboard): `http://localhost:3001` (default `admin`/`admin`)
     - Zipkin traces: `http://localhost:9411`

3. **Run Demo Script & Load Test (for report screenshots/metrics)**
   ```powershell
   .\scripts\demo.ps1 -AdminPassword <your-admin-password>
   node tests/load-test.mjs http://localhost:8080 10 100
   # or: k6 run tests/k6-load-test.js
   ```

---

## Important Notes / Decisions to Confirm

- **API Gateway (`JwtAuthGlobalFilter.java`)**: Updated `PUBLIC_PREFIXES` to allow `/ws/` (so browsers can perform the WebSocket HTTP upgrade while `threshold-service` validates the JWT in the STOMP `CONNECT` frame) and `/actuator/prometheus` (so Prometheus can scrape the gateway directly).
- **Config Server (port `8888`)**: Not implemented. Confirm removing it from the architecture/report unless the group decides to add it.
- **Frontend location**: Placed at `backend/frontend/` to match `docker-compose.yml` build context cleanly.
