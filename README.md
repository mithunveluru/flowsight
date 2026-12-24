# FlowSight

FlowSight is a personal finance app that explains your spending. You import a bank statement or scan a receipt, and it finds recurring charges, money you could recover, and habits worth changing. It can also show what a big purchase would do to your savings before you make it.

It never connects to a bank. It works only with what you add.

[![CI](https://github.com/mithunveluru/flowsight/actions/workflows/ci.yml/badge.svg)](https://github.com/mithunveluru/flowsight/actions/workflows/ci.yml)

![The What-if page, showing a planned purchase and a twelve-month range of outcomes](docs/screenshots/what-if.png)

## Contents

- [Features](#features)
- [How it works](#how-it-works)
- [Architecture](#architecture)
- [Technology](#technology)
- [Project structure](#project-structure)
- [Getting started](#getting-started)
- [Configuration](#configuration)
- [Development](#development)
- [Testing](#testing)
- [API](#api)
- [Screenshots](#screenshots)
- [Known limits](#known-limits)
- [License](#license)

## Features

- **Statement import.** Reads CSV exports by their column headers, including files that show only a running balance. Importing the same file twice adds nothing twice.
- **Receipt scanning.** Reads the merchant, total, currency and date from a photo and shows how sure it is of each. Nothing is saved until you confirm.
- **Categories.** Each transaction gets a category with alternatives. Uncertain ones stay uncategorized and go to a review queue.
- **Subscriptions.** Finds charges that repeat, from weekly to yearly, and predicts the next one.
- **Money drains.** Finds duplicate subscriptions, price increases, frequent small purchases and bank fees, with a monthly figure for each.
- **Habits and trends.** Compares your spending with your own history: weekend overspending, lifestyle inflation, category drift.
- **What-if.** Simulates a purchase, subscription, loan or savings change and draws the range of likely outcomes.
- **Budgets, goals and reports.** Monthly limits, savings targets, PDF and CSV reports, and Indian tax sections 80C, 80D and 80E.
- **Ask FlowSight.** Answers questions about your own numbers. Works without a language model.
- **Desktop companion.** A small Tauri app for quick capture and alerts. See [desktop/README.md](desktop/README.md).

## How it works

1. **Add data.** Import a CSV, scan a receipt, or type a transaction in. A new account can load sample data instead.
2. **Clean it up.** FlowSight resolves messy merchant names (`UPI/NETFLIX/MONTHLY` becomes Netflix) and picks a category.
3. **Analyze it.** Recurring charges, drains, habits and forecasts are all computed from the same stored transactions.
4. **Act on it.** Every finding has a "Why?" that shows the evidence behind it.

## Architecture

```mermaid
flowchart LR
    Web["Web app<br/>Next.js"] --> API
    Desktop["Desktop companion<br/>Tauri"] --> API
    API["API<br/>Spring Boot"] --> DB[("PostgreSQL")]
    API -- "optional" --> ML["ml-service<br/>FastAPI"]
    API -- "optional" --> LLM["Language model<br/>OpenAI-compatible"]
    API --> Mail["Email<br/>Gmail, Brevo or Resend"]
```

Decisions that shaped it:

- **Every model has a rule-based fallback.** The API calls ml-service with a timeout and a circuit breaker. If it is slow, down or switched off, rules answer instead.
- **Accuracy is tested like code.** CI scores receipt reading, categories, recurring charges and forecasts against stored baselines and fails when a score drops.
- **Refresh tokens work once.** They are stored as hashes and replaced on every use. Reusing an old one ends all of that user's sessions.
- **Migrations own the schema.** Flyway changes it, and Hibernate only validates it.
- **Language models are optional and off by default.** Numbers in their answers are checked against the data before they are shown.

How the models work, what they were trained on and how accurate they are: [docs/models.md](docs/models.md).

## Technology

| Part | Stack |
|---|---|
| Web app | Next.js 15, React 19, TypeScript, Tailwind CSS, TanStack Query, Zustand, Zod |
| API | Java 17, Spring Boot 3.5, Spring Security with JWT, Spring Data JPA, Flyway |
| Database | PostgreSQL 16 with `pg_trgm` |
| Models | Python 3.12, FastAPI, NumPy, OpenCV, Tesseract |
| Desktop | Tauri 2, Vite, React 19 |
| Tests and delivery | JUnit, Playwright, axe, pytest, Docker, GitHub Actions |

## Project structure

```
flowsight/
├── backend/              Spring Boot API
│   └── src/main/
│       ├── java/com/flowsight/
│       │   ├── controller/    HTTP endpoints
│       │   ├── service/       Accounts, transactions, receipts, budgets, goals
│       │   ├── analytics/     Import, recurring charges, drains, simulation
│       │   ├── merchant/      Merchant names and per-user rules
│       │   ├── ml/  ocr/      ml-service client, receipt reading and fallbacks
│       │   └── security/      JWT, rate limiting
│       └── resources/db/migration/   Flyway migrations
├── frontend/             Next.js web app
│   ├── app/              Pages
│   ├── components/       Shared interface parts
│   ├── features/         API clients and logic for each area
│   └── e2e/              Browser and accessibility tests
├── desktop/              Tauri companion, shares code with frontend/
├── ml-service/           FastAPI model service
├── eval/                 Accuracy tests and baselines
├── deploy/oracle/        Single-server deployment
├── docs/                 Model notes and screenshots
└── docker-compose.yml    Local stack
```

## Getting started

You need [Docker](https://docs.docker.com/get-docker/) with Compose. Nothing else.

```bash
git clone https://github.com/mithunveluru/flowsight.git
cd flowsight
cp .env.example .env
```

Fill in the two required values in `.env`:

```bash
openssl rand -hex 24      # POSTGRES_PASSWORD
openssl rand -base64 48   # JWT_SECRET
```

Start it. The first build takes several minutes.

```bash
docker compose up -d --build
```

Open <http://localhost:3007>, create an account, and choose **Use sample data** to look around.

| Service | Address |
|---|---|
| Web app | <http://localhost:3007> |
| API health | <http://localhost:8080/actuator/health> |
| ml-service health | <http://localhost:8002/health> |
| PostgreSQL | `localhost:5433` |

If the API does not start, `docker compose logs backend` names the missing setting. `docker compose down` stops everything and keeps your data.

## Configuration

Only the first two are required. [.env.example](.env.example) explains the rest.

| Variable | Purpose |
|---|---|
| `POSTGRES_PASSWORD` | Database password |
| `JWT_SECRET` | Signing key, Base64, at least 256 bits |
| `NEXT_PUBLIC_API_URL` | API address, compiled into the web app |
| `FRONTEND_URL` | Web address used in password-reset links |
| `CORS_ALLOWED_ORIGINS` | Sites allowed to call the API |
| `APP_TIMEZONE` | Decides when "today" begins |
| `EMAIL_PROVIDER` | `gmail`, `brevo` or `resend`, each with its own credentials |
| `ML_SERVICE_TOKEN` | Shared secret between the API and ml-service |
| `ML_<NAME>_ENABLED` | Turns one model on or off |
| `GROQ_API_KEY`, `LLM_*`, `MERCHANT_LLM_*`, `ML_OCR_LLM_*` | Optional language model features |

Without email credentials, password-reset links are written to the API log.

**Before you set a language model key:** `GROQ_API_KEY` alone sends the text of unclear receipts to Groq, with phone numbers, card numbers, tax IDs and email addresses masked. The other language model features need their own switch. The optional `receipt-ocr` service sends the whole photo, so it runs only if you ask for it by name.

## Development

Run the database and models in Docker, and the part you are working on directly.

**API** (JDK 17 and Maven):

```bash
docker compose up -d postgres ml-service
cd backend
cp .env.example .env      # fill in the two secrets
set -a; . ./.env; set +a
mvn spring-boot:run       # http://localhost:8080
```

**Web app** (Node 22):

```bash
cd frontend
npm ci
npm run dev               # http://localhost:3007
```

To deploy, see [DEPLOYMENT.md](DEPLOYMENT.md) for Vercel and Render, or [deploy/oracle](deploy/oracle/README.md) for one server.

## Testing

**API.** The integration tests need a PostgreSQL database that they may write to:

```bash
docker run -d --name flowsight-test-db -p 5432:5432 \
  -e POSTGRES_DB=flowsight_test -e POSTGRES_USER=flowsight -e POSTGRES_PASSWORD=flowsight \
  postgres:16-alpine
cd backend && mvn verify
```

**Web app:**

```bash
cd frontend
npm run type-check
npm run lint
npm test
npm run build
```

**Browser tests**, with the Docker stack running:

```bash
cd frontend
npx playwright install chromium
E2E_BASE_URL=http://localhost:3007 E2E_ML_CONTAINER=flowsight-ml-service npx playwright test
```

**Model service** (Python 3.12 and Tesseract):

```bash
cd ml-service
python3.12 -m venv .venv
.venv/bin/pip install -r requirements-dev.txt
.venv/bin/python -m pytest -q
```

**Accuracy** (Docker only): `eval/run.sh`

## API

All routes start with `/api/v1` and need `Authorization: Bearer <token>`, except sign-up, sign-in, refresh, logout and password reset.

| Route | What it does |
|---|---|
| `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Accounts and sessions |
| `POST /auth/forgot-password`, `/auth/reset-password` | Password reset |
| `GET, POST /transactions` | List and add transactions |
| `POST /transactions/import/csv` | Import a statement |
| `POST /receipts/upload`, `/receipts/{id}/confirm` | Read a receipt, then save it |
| `GET /analytics/overview`, `/analytics/trend`, `/forecast` | Totals, trends and projections |
| `GET /recurring`, `/leaks`, `/insights` | Subscriptions, money drains, habits |
| `POST /simulate` | Run a what-if |
| `GET, POST /budgets`, `/goals` | Limits and savings targets |
| `POST /intelligence-reports` | Start a PDF report; check it with `GET /intelligence-reports/{id}` |
| `POST /assistant/ask` | Ask a question about your data |
| `GET, POST, DELETE /onboarding/sample-data` | Check, load or remove sample data |

Errors share one shape: `status`, `error`, `message`, `timestamp`, and `violations` when a field is invalid.

## Screenshots

These are captures of the running app with its built-in sample data. To retake them against a running stack: `cd frontend && npm run screenshots`.

| | |
|---|---|
| ![Money drains](docs/screenshots/drains.png)<br/>Money drains | ![Subscriptions](docs/screenshots/subscriptions.png)<br/>Subscriptions |
| ![Receipt review](docs/screenshots/receipt-review.png)<br/>Receipt review | ![Trends](docs/screenshots/trends.png)<br/>Trends |
| ![Transactions](docs/screenshots/transactions.png)<br/>Transactions | ![Habits](docs/screenshots/habits.png)<br/>Habits |
| ![Reports](docs/screenshots/reports.png)<br/>Reports | ![Website](docs/screenshots/landing.png)<br/>Website |

<img src="docs/screenshots/today-mobile.png" alt="The Today page on a phone" width="260">

## Known limits

- Totals, budgets, forecasts and subscriptions count rupee transactions only. Other currencies are kept and exported, and the overview and reports say how many were left out.
- Accuracy on real Indian bank statements has not been measured.
- Receipt images live on the API's own disk, so run a single API instance.

## License

[MIT](LICENSE)
