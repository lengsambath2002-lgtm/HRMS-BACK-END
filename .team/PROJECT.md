# Project: CO-HR (HRMS)

Every agent reads this file before starting a task.

## What it is
CO-HR is a multi-company HR SaaS: attendance and check-in (QR or location), leave, overtime, approvals,
organization structure, policies, reminders. English and Khmer UI. Each company is a tenant with its own
code (for example `KOSIGN-1001`); employees join with that code and HR approves them.

## Layout
| Path | What |
|---|---|
| `D:\HRMS\HRMS_BACKEND` | Spring Boot 3.3, Java 17, Gradle, PostgreSQL. Package `com.kosign.bizweb_lms`. Own git repo. |
| `D:\HRMS\HRMS_FRONTEND` | Next.js 14, React 18, TypeScript, Tailwind, HeroUI/Chakra. Own git repo. |
| `D:\HRMS\.team` | Board for work that touches both apps. Each repo also has its own `.team` for repo-only work. |

Backend layout, by feature under `com.kosign.bizweb_lms`: `attendance/`, `auth/`, `calendar/`, `checkin/`, `device/`,
`employee/`, `leave/`, `notification/`, `org/`, `overtime/`, `platform/`, `policy/`, `salary/`, `schedule/`, `summary/`,
each with `controller/`, `service/`, `repository/`, `model/`, `dto/`; shared code in `common/` (`config`, `security`,
`exception`, `response`, `tenant` (company isolation), `storage`, `util`, `async`). Tests sit in the same package as
the class they test. Frontend layout: `app/` (routes), `features/<area>/{components,api,hooks}` (feature code),
`components/` (shared UI: `ui`, `layout`, `lists`, `modal`, `tables`), `hooks/` (shared hooks), `lib/` (helpers,
`lib/api` for HTTP and files, `lib/i18n/messages.ts` for EN/KM text), `e2e/` (Playwright).

## Run and test
| What | Command (Git Bash) |
|---|---|
| Backend | `cd D:/HRMS/HRMS_BACKEND && ./gradlew bootRun` (port 8088, API under `/api`). Local config in `config/application.properties`. |
| Backend tests | `./gradlew test` |
| Frontend | `cd D:/HRMS/HRMS_FRONTEND && npm run dev` (port 3000). API URL in `.env.local`. |
| Frontend build check | `npx tsc --noEmit` and `npm run lint` |
| E2E | `E2E_USER=... E2E_PASS=... npm run test:e2e` (needs both apps running; uses installed Chrome) |
| Database | PostgreSQL on `localhost:5433`, database `hr`. Hibernate `ddl-auto=update` creates tables; SQL seeds/migrations live in `HRMS_BACKEND/docs/db/migrations` and are run by hand with psql. |

Local test tenants: `KOSIGN-1001` (HR admin `dy.sovannvoleak`), `MEKONG-1305` (admin `mekongadmin`).
Never put passwords in the board, notes or docs.

## Rules that apply to every change
1. **Company isolation.** Never trust a company/organization id from the URL or body. Use the signed-in
   user's company (`common/tenant/CurrentCompany`, `requireOwn` gives 404 for another company's data). Scheduled jobs
   work per company, never through `getLoggedInUser()`. A company must never see another company's data.
2. **Secrets.** No secrets in code, docs or logs. Never log passwords, temporary passwords, OTP codes,
   email tokens or JWTs.
3. **Both languages.** New UI text goes in `lib/i18n/messages.ts` in English and Khmer.
4. **Database.** Schema changes must also work with `ddl-auto=update`; data changes go in a new SQL file in
   `HRMS_BACKEND/docs/db/migrations` (`V<date>_<n>__name.sql`), safe to re-run. Running SQL against a
   database, or deleting data, is `NEEDS HUMAN:`.
5. **Git.** Work on a branch, never on `main`. Commit only if the task says so. Pushing, merging and
   deploying (`deploy_script.sh`, `deploy.sh`) are `NEEDS HUMAN:`.
6. **Approvals.** Leave/overtime approvers come from `FindLevelManager` / `user_manager` and the org
   workflows; moving an employee into a unit makes the unit head their level-1 approver.
