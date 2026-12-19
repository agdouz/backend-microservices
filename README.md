# EnergyTwin Smart - Spring Boot microservices (JEE part)

Implements the architecture of the Sprint 1-2 design document
(`EnergyTwin_Sprint1_Sprint2_Conception_Microservices.pdf`): API gateway, Eureka, auth, meter, forecast, threshold services
and the existing Python `ai-inference` service. Java 21, Spring Boot 3.3, Spring Cloud 2023.0, Maven multi-module.

## Who builds what

| Sprint | Content | Owner |
|---|---|---|
| 3 | multi-module repo, common contracts, Docker Compose + PostgreSQL, Eureka, gateway with JWT check, **auth-service** | Hossam |
| 4 | **meter-service** (CSV import, causal imputation, series, window) and ai-inference in Docker | Hossam |
| 5 | **energy-forecast-service** (Feign/WebClient, Resilience4j, archive, model comparison, publishes `ForecastCreated`) | Hossam |
| 6 | **threshold-service** (thresholds, alert rules, RabbitMQ consumer of `ForecastCreated`, publishes `AlertRaised`, WebSocket) | Mouad |
| 7 | React dashboard, Prometheus/Grafana/Zipkin, REST + load tests | Mouad |

Hossam covers about 70 % of the backend (5 of 7 backend blocks plus the shared contracts). Mouad takes threshold-service,
the remaining 30 %, and the whole front end.

## Contracts Mouad can rely on from day 1
* `common` module: event records `ForecastCreated`, `AlertRaised`, `ObservationsImported`, names of the exchange
  (`energytwin.events`), routing keys and queues (`EventNames`), JWT helper, `ErrorResponse`.
* The gateway verifies the JWT and forwards `X-User-Id` and `X-User-Roles` headers; services never see an unverified identity.
* Every service exposes `/actuator/health`; the gateway routes `/api/thresholds/**`, `/api/alerts/**`, `/ws/**` to `threshold-service`.
* Ports: gateway 8080, auth 8084, meter 8081, forecast 8082, threshold 8083, discovery 8761, ai-inference 8000.

## Contract for threshold-service (Mouad)
* **Consume** `ForecastCreated` from queue `threshold.q.forecasts` (routing key `forecast.created`). forecast-service already declares
  this queue and its `.dlq`; declare it with the same arguments (`x-dead-letter-exchange=""`, `x-dead-letter-routing-key=threshold.q.forecasts.dlq`).
  Use `Jackson2JsonMessageConverter` with trusted package `ma.emsi.energytwin.common.events`.
* **Publish** `AlertRaised` to exchange `energytwin.events` with routing key `threshold.alert.raised`; forecast-service consumes it
  (queue `forecast.q.alerts`) and flags the forecast (`alertRaised=true`).
* `ForecastCreated.buildingId` is the meter-service building id as a string. JWT: same secret and `JwtBearerFilter` from `common`.
* The REST catalog to implement is in the design document, section 2.8 (`/api/thresholds`, `/api/alerts`, `/ws/alerts`).

## Run (VS Code)
1. Open this `backend` folder in VS Code and accept the recommended extensions (Extension Pack for Java, Spring Boot tools).
2. Build and test: `mvn install`
3. Run without Docker (H2, no broker, no Eureka), each service in its own terminal:
   `mvn -pl auth-service spring-boot:run -Dspring-boot.run.profiles=dev` (same for `meter-service`, `energy-forecast-service`).
   The forecast service also needs the Python service: in `inference_service/` run `python -m uvicorn app:app --port 8000`.
   Then use `requests.http` (REST Client extension). `sample-data/sample_B_72h.csv` is a 72-hour Household window to import.
4. Full stack: copy `.env.example` to `.env`, set values, `mvn -DskipTests package`, `docker compose up --build`.

## Status
* Done and tested (JUnit): common, discovery-server, api-gateway, auth-service, meter-service, energy-forecast-service, **threshold-service**.
* End-to-end check with the real XGBoost service: CSV import -> meter window -> forecast-service -> ai-inference gives the
  same forecast and interval as calling the Python service directly (1.5777 kW, 90 % interval 0.782 to 2.728, building B).
* React dashboard (`frontend/` on port 3000), Prometheus/Grafana/Zipkin observability, Docker Compose stack, REST collection (`tests/EnergyTwin.postman_collection.json`, `requests.http`), load tests (`tests/load-test.mjs`, `tests/k6-load-test.js`), and demo script (`scripts/demo.ps1`) are implemented.
* Config Server (port 8888): omitted from the runtime stack unless explicitly needed; remove from the architecture section of the report if not used.

## Threshold Service, Dashboard & Observability (Mouad — Sprints 6 & 7)

### `threshold-service` (port 8083)
* **Run in dev mode** (H2, no broker, no Eureka):
  `mvn -pl threshold-service spring-boot:run -Dspring-boot.run.profiles=dev`
* **REST endpoints** (authenticated with Bearer JWT; routed via gateway on `http://localhost:8080`):
  * `POST /api/thresholds` — create threshold (`409` on duplicate `(buildingId, name)`)
  * `GET /api/thresholds?buildingId=&active=` — list thresholds
  * `GET /api/thresholds/{id}` — get threshold (`404` if missing)
  * `PUT /api/thresholds/{id}` — update threshold (`403` if not creator, `409` on duplicate name)
  * `DELETE /api/thresholds/{id}` — delete threshold (`403` if not creator)
  * `GET /api/alerts?buildingId=&status=&page=0&size=50` — paginated alert history
  * `PATCH /api/alerts/{id}/ack` — acknowledge `OPEN` alert (`409` if already acknowledged)
* **RabbitMQ events**:
  * Consumes `ForecastCreated` from `threshold.q.forecasts` (routing key `forecast.created`, DLQ `threshold.q.forecasts.dlq`).
  * Evaluates active thresholds for the building idempotently (`uq_alert_forecast_threshold`), saves `OPEN` alerts, and publishes `AlertRaised` to `energytwin.events` (`threshold.alert.raised`).
* **WebSocket (STOMP)**:
  * Endpoint `/ws/alerts` (gateway allows the HTTP upgrade through; JWT is validated on the STOMP `CONNECT` `Authorization: Bearer ...` header).
  * Pushes `AlertDto` payloads to `/topic/alerts` and `/topic/alerts/{buildingId}`.

### React Dashboard (`frontend/`, port 3000)
* Run locally: `cd frontend && npm install && npm run dev` (talks to `http://localhost:8080` or `VITE_API_BASE_URL`).
* Includes Login/Register (with JWT refresh), Building Overview + Forecast Chart (90% CI) + Live WebSocket Alerts, Threshold CRUD, Alerts History, Model Comparison & Accuracy, and CSV Import with job polling.

### Monitoring, Tracing & Tests
* **Endpoints**: every service exposes `/actuator/health`, `/actuator/info`, `/actuator/prometheus` and sends Brave traces to Zipkin (`ZIPKIN_URL`).
* **Docker Compose**: `docker compose up --build` starts Postgres, RabbitMQ, Zipkin (`9411`), Prometheus (`9090`), Grafana (`3001`, pre-provisioned `EnergyTwin Smart Overview` dashboard), all 6 Java services, and `frontend` (`3000`).
* **REST & Load tests**: `requests.http`, `tests/EnergyTwin.postman_collection.json`, `node tests/load-test.mjs` (or `k6 run tests/k6-load-test.js`), and `scripts/demo.ps1`.
