# SIMULATHON 2027

Competition management platform built as a clean monorepo with a React + Vite (JavaScript/JSX) frontend and a Java 21 + Spring Boot 3 modular monolith backend.

## Repository Structure

```text
SIMULATHON_2027/
  frontend/        # React + Vite + JavaScript (JSX) + Tailwind CSS + React Router + Axios
  backend/         # Java 21 + Spring Boot 3 + Maven Wrapper + Spring Web/Security/JPA/Validation
  README.md
  .gitignore
```

## Prerequisites

- **Node.js** 20+ (tested on v24.16.0) and **npm** (tested on 11.13.0)
- **Java** 21 JDK (`JAVA_HOME` configured)
- **PostgreSQL** (optional for Milestone 1 health check in `dev` profile; Neon PostgreSQL will be connected in a later milestone)

## Environment Setup

Copy the example environment files before customizing local settings (never commit real `.env` files):

```bash
cp frontend/.env.example frontend/.env
cp backend/.env.example backend/.env
```

> Note: Spring Boot does not automatically load `.env` files unless your shell, IDE, or process runner exports those environment variables. For local PostgreSQL / Neon setup, you can also copy `backend/src/main/resources/application-local.properties.example` to `backend/src/main/resources/application-local.properties` (gitignored) and run with `--spring.profiles.active=local`. In `dev` profile, safe defaults are provided via `application.properties` and `application-dev.properties` without hardcoded database passwords.

## Running Locally

### 1. Frontend (`frontend/`)

```bash
cd frontend
npm install
npm run dev
```

- Development server runs at `http://localhost:5173`.
- Production build: `npm run build`
- Linter: `npm run lint`

> Windows PowerShell note: If `npm` is blocked by PowerShell script execution policy (`npm.ps1`), use `npm.cmd` (e.g. `npm.cmd install`, `npm.cmd run dev`).

### 2. Backend (`backend/`)

On Windows (PowerShell or CMD):

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

On macOS / Linux:

```bash
cd backend
./mvnw spring-boot:run
```

- Backend server runs at `http://localhost:8080`.
- Public health endpoint: `GET http://localhost:8080/api/v1/public/health`
- Run tests / build: `.\mvnw.cmd clean verify` (or `./mvnw clean verify`)

### Production Profile

Set `SPRING_PROFILES_ACTIVE=prod` and provide `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `CORS_ALLOWED_ORIGINS` as environment variables:

```bash
SPRING_PROFILES_ACTIVE=prod \
DB_URL=jdbc:postgresql://<host>:<port>/<db>?sslmode=require \
DB_USERNAME=<username> \
DB_PASSWORD=<password> \
CORS_ALLOWED_ORIGINS=https://your-frontend-domain.com \
./mvnw spring-boot:run
```
