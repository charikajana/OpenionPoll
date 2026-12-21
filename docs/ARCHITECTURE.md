# Opinion Poll System — HLD & LLD

See the full architecture, sequence diagrams, ERD, and API specifications below.

## Tech Stack (100% Open Source)
- **Java 21** (OpenJDK) + **Spring Boot 3.3** + **Apache Maven**
- **PostgreSQL 16** + **Flyway**
- **Thymeleaf + Bootstrap 5 + Chart.js** (Single-JAR Monolith UI)
- **WAHA (WhatsApp HTTP API)** via Docker for Admin's personal WhatsApp number (Linked Devices QR)
- **Spring Security + JWT** for Admin APIs & Session/Form login for Admin UI

## Architecture
- Admin logs into the dashboard, manages student contacts grouped by department (`CSE`, `ECE`, `IT`, etc.), creates Polls with Questions and Options, and triggers distribution.
- `DistributionWorker` (`@Scheduled`) sends personalized WhatsApp messages with unique voting tokens at a rate-limited interval (3–5s) via `WahaWhatsAppAdapter` (or Admin can copy/share direct links).
- Respondents open `/vote?token=<token>` on mobile, submit their choices once (enforced transactionally in PostgreSQL), and Admin views real-time charts & group-wise breakdowns on `/admin/dashboard`.
