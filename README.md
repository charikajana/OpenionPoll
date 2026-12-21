# Opinion Poll (WhatsApp-Distributed)

100% Open-Source Opinion Poll application built with **Java 21**, **Spring Boot 3.3**, **Maven**, **PostgreSQL 16**, **Flyway**, **Thymeleaf + Bootstrap 5 + Chart.js**, and **WAHA (WhatsApp HTTP API)**.

## Quick Start

1. **Start PostgreSQL & WAHA (WhatsApp Bridge)**:
   ```bash
   docker-compose up -d
   ```
2. **Link Admin's WhatsApp Number**:
   - Open `http://localhost:3000` (WAHA dashboard), start the `default` session, and scan the QR code with the Admin's WhatsApp mobile app (*Linked Devices*).
3. **Run the Spring Boot Application**:
   ```bash
   mvn spring-boot:run
   ```
4. **Access Admin Dashboard**:
   - URL: `http://localhost:8080/admin/dashboard`
   - Default credentials: `admin` / `admin123` (override via `ADMIN_USERNAME` / `ADMIN_PASSWORD`).
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
