---
name: run-local
description: Start the E-HRMS app locally (PostgreSQL, Spring Boot backend, Next.js frontend, optionally the iOS simulator WebView) and check each part is up. Use when asked to run, start, restart or open the app, the backend, the database or the mobile WebView, or when an API call fails because something is not running.
---

# Run E-HRMS locally (macOS)

Repos sit side by side: `HRMS-FRONT-END` and `HRMS-BACK-END` in the same parent folder (on this Mac: `/Users/lengsambath/Desktop/HRMS`). Below, `$FE` and `$BE` mean those two folders.
Write logs to the session scratchpad, not the repo.

## 0. Keep the two repos in sync
The frontend often calls endpoints that only exist on the latest backend. Before running, check both:
```bash
for r in $FE $BE; do (cd $r && git fetch -q origin && echo "$r: $(git rev-list --count HEAD..origin/main) behind origin/main"); done
```
If the backend is behind and its working tree is clean, `git pull --ff-only` it. Ask before pulling if it has local changes.

## 1. PostgreSQL (no Docker; the user does not want Docker)
Postgres.app is installed, but "start on login" is off. Start the server in the background without the app window:
```bash
lsof -iTCP:5432 -sTCP:LISTEN -nP | grep -q . && echo "postgres already up" || \
  ~/Applications/Postgres.app/Contents/Versions/19/bin/pg_ctl \
    -D "$HOME/Library/Application Support/Postgres/var-19" \
    -l "$HOME/Library/Application Support/Postgres/var-19/postgresql.log" start -w
```
The database is `hr` on `localhost:5432`, as in `$BE/src/main/resources/application.properties`. `.team/PROJECT.md` says 5433; that is out of date for this Mac.

## 2. Backend (Spring Boot, port 8088, API under /api)
`gradlew` is not executable in this checkout, so run it through `sh`. Run it in the background:
```bash
cd $BE && sh ./gradlew bootRun > <scratchpad>/backend.log 2>&1   # run_in_background
```
Wait until the log shows `Started HrmsApplication` or `APPLICATION FAILED`. Use a fresh log file name on each restart: a killed run can keep writing into the old file.
Check it:
```bash
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8088/api/v1/me/bootstrap   # 401 = up (needs a token)
```
To restart, stop only the processes you started: `lsof -tiTCP:8088 -sTCP:LISTEN | xargs kill`.
If it fails with "Connection to localhost:5432 refused", go back to step 1.

## 3. Frontend (Next.js dev server, port 3000)
```bash
cd $FE && npm install   # only if package.json changed
npm run dev > <scratchpad>/frontend.log 2>&1   # run_in_background; wait for "Ready in"
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:3000/signin   # 200
```
`.env.local` points `API_URL` at `http://localhost:8088/api/`. Dev mode builds each page on its first visit, which can take 30–70 s on a busy machine. Slow is not broken.

## 4. Mobile WebView in the iOS simulator (optional)
By default the app loads the deployed site. Point it at the local frontend:
```bash
xcrun simctl list devices available | grep -i iphone          # pick an id
xcrun simctl boot <id>; open -a "$(mdfind "kMDItemCFBundleIdentifier == 'com.apple.iphonesimulator'" | head -1)"
cd $FE && CAP_SERVER_URL=http://localhost:3000 npx cap run ios --target <id>
xcrun simctl io <id> screenshot <scratchpad>/ios.png           # look at it
```
A white or black screen for up to about a minute is the dev server building the page. Check `frontend.log` for `GET / 200`. Plain `npx cap sync ios` points the app back at the deployed site; the generated `ios/App/App/capacitor.config.json` is not tracked.

## 5. Checks
- Frontend: `npx tsc --noEmit` (delete `.next/types` first if it complains about removed pages) and `npm run lint`.
- Backend: `sh ./gradlew compileJava test`.
- E2E: `npx playwright test`. Without `E2E_USER`/`E2E_PASS` it reuses `e2e/.auth/admin.json`. The "run reminders now" API test really sends reminders on the local database; skip it with `--grep-invert "run reminders now"` unless that is wanted.
