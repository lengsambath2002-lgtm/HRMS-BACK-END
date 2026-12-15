# Merged and batch endpoints (cleanup/audit-2026-12)

"One call instead of many." The web app of this branch already uses these. Most endpoints they replace
are **kept**, but some were **removed** in this branch (see "Removed vs kept" below). All paths are under
the `/api` context path. All responses use the usual wrapper:

```json
{ "status": true, "statusCode": 200, "message": "OK", "payload": { ... }, "date": "2026-12-13T09:00:00" }
```

## Deploy backend and frontend together

The backend and the frontend of `cleanup/audit-2026-12` must be deployed **at the same time**. An older
frontend still calls endpoints this backend no longer has (404), and the new frontend calls merged and
batch endpoints an older backend does not have. The mobile app is a WebView of the website, so no native
client calls these endpoints, and no app-store release is needed.

## Removed vs kept

Removed in this branch (an older frontend calling them gets 404):

| Removed | Use instead |
|---|---|
| `GET /v1/auth/badge-counts` | `GET /v1/me/badge-counts` (section 1) or `badges` of `GET /v1/me/bootstrap` |
| `GET /v1/calendar/events?from&to` (the list; `POST`, `PUT /{id}`, `DELETE /{id}` stay) | `events` of `GET /v1/calendar?from&to` (section 4) |
| `GET /v1/calendar/events/{id}` | `events` of `GET /v1/calendar` |
| `GET /admin/hourset/getAllHourSet` | `hourSets` of `GET /admin/hourset/catalog` (section 7) |
| `WorkHourSetController`: all of `/admin/WorkHour_set/**` (`AllWorkHOurs`, `addHours`, `updateWorkHourSet/{id}`, `deleteWorkHOur/{id}`, `getWorkHourById/{id}`) | `workTypes` of `GET /admin/hourset/catalog` |
| The other endpoints with no caller in the web app (device approval, old scan check-in, old leave/overtime/department/user-management/announcement/notification reads, auth long-form aliases, ...) | Full list: `API_DOCUMENTATION.md`, "Unreleased (cleanup/audit-2026-12)" |

Kept (unchanged; each merged part calls the same service): `GET /v1/session`, `/summary/logInUser`,
`/v1/me/access`, `/v1/company/branding`, `/summary/getManagerApprover`, `/v1/checkin/me`, `/summary?year`,
`/summary/overtime_balance`, `/summary/attendance-penalty`, `/summary/announcements/all`,
`/admin/announcements/all`, `/leave/get/all/leave/team/calendar`, `/holidays/get/all/holidays`,
`/team/leave-requests`, `/team/overtime-requests`, `/v1/rules`, `/admin/leave-types`, `/v1/job-types`,
`/v1/schedules`, `/v1/checkin/setup`, `/v1/leave-ops/balances`, `POST /v1/auth/approve-request`,
`DELETE /v1/auth/reset-lock/{userId}`, `POST /files/upload` (single `file`), `/summary/positions`,
`/admin/org/positions`, `/subordinate/get/leave_balance_detail`.

## Rules shared by the merged reads

- Each part calls **the same service method** as its own endpoint, so its value is exactly the
  `payload` that endpoint returns. The frontend can drop it in where it used `response.data.payload`.
- Each part keeps **its own endpoint's permission and company scoping**. A part the caller may not see,
  or that fails, is `null`. The call as a whole does not fail because of one part (it is never a 403
  because of one part). Failures are logged on the server as `Merged endpoint part '<name>' left out`.
- Everything is for the signed-in user's own company (`CurrentCompany`); nothing takes a company id.

---

## 1. `GET /v1/me/badge-counts`

All sidebar badge numbers in one call.

| Param (all optional, `YYYY-MM-DD`) | Default (the sidebar's ranges today) |
|---|---|
| `leaveStartDate`, `leaveEndDate` | today − 1 month … today + 1 month |
| `overtimeStartDate`, `overtimeEndDate` | today − 1 month … today |

The defaults use the server's date. The sidebar works out its dates in the browser (UTC, and JS
`setMonth` rolls over at month ends), so for exactly the same numbers the frontend should send the four
dates it uses today.

```json
{ "pendingSignups": 2, "lockedAccounts": 1, "pendingProfileChanges": 0, "pendingLeave": 5, "pendingOvertime": 3 }
```

Permissions:
- `pendingSignups`, `lockedAccounts`, `pendingProfileChanges`: HR admins only (as the removed `GET /v1/auth/badge-counts` was); `null` for everyone else.
- `pendingLeave`: equals `payload.total_count` of `GET /team/leave-requests?startDate&endDate&page=0&size=1&sortDirection=DESC` (no `dvsn_CD`) for the same range. That is REQUEST + PENDING, other people's requests only for HR. For managers it counts only requests where they are an approver and next in line (or have already approved). `null` when the caller may not open `/team/leave-requests`: the `AdminAccessPolicy` rule, plus "HR admin or manager" as in the list.
- `pendingOvertime`: the same for `GET /team/overtime-requests`.
- Counted with count queries (HR), or one filtered query of open requests where the manager is an approver (managers). The full lists are not built.

Replaces: `GET /v1/auth/badge-counts` (removed) + `GET team/leave-requests?…&size=1` + `GET team/overtime-requests?…&size=1` (kept)
(`components/dashboard-nav.tsx`, `features/requests/hooks/useApprovalCounts.ts`).

## 2. `GET /v1/me/bootstrap`

What the app shell loads on every page. Takes the same optional date params as badge-counts (passed to `badges`).

```json
{
  "session":      { "...": "payload of GET /v1/session (includes token)" },
  "user":         { "...": "payload of GET /summary/logInUser (the User object)" },
  "access":       { "roleId": 3, "roleName": "Manager", "baseRole": "MANAGER_ADMIN", "permissions": ["leave.manage"] },
  "branding":     { "id": "...", "name": "...", "code": "KOSIGN-1001", "logo": null, "icon": null, "brandColor": "#596AF4", "defaultHourSetId": null, "googleDomains": [] },
  "approvers":    { "...": "payload of GET /summary/getManagerApprover?requestType=LEAVE" },
  "checkinToday": { "...": "payload of GET /v1/checkin/me" },
  "badges":       { "...": "payload of GET /v1/me/badge-counts" }
}
```

`user` is the `User` object of `/summary/logInUser`, without `codeExpiration` and `updatedBy` (no longer
serialized on either endpoint; lists show the editor's name from their DTOs). Each part is serialized
inside its own error handling, so a part that fails to serialize (e.g. a lazy-load error) is `null`
and the rest still comes back.

Permissions: any signed-in user; each part as its own endpoint (all of them are open to any signed-in
user except the HR/approval badge numbers, see 1). `approvers` is for LEAVE, like the header. Overtime
screens still call `getManagerApprover?requestType=OVERTIME` themselves.

Replaces: `GET /v1/session`, `/summary/logInUser`, `/v1/me/access`, `/v1/company/branding`,
`/summary/getManagerApprover?requestType=LEAVE`, `/v1/checkin/me`, and the badge calls in 1.

## 3. `GET /v1/me/home`

The dashboard (`app/(summary)/page.tsx`) in one call.

| Param (optional) | Used for | Default |
|---|---|---|
| `year` | `summary`, and the penalty range | this year |
| `month` (1–12), `monthYear` | `overtimeBalance` (the page's `currentMonth`) | this month; `monthYear` = `year` |
| `penaltyFrom`, `penaltyTo` | `penalty` | `year`-01-01 … `year`-12-31 (what the page sends) |
| `from`, `to`, `dvsn_CD` | `teamLeave` | today … today (the list's default "today" filter) |

```json
{
  "summary":         { "leaveBalances": { "annual_leave_available": 12 }, "totalOverTimePerMonth": 0, "...": "payload of GET /summary?year" },
  "overtimeBalance": { "...": "payload of GET /summary/overtime_balance?month&year (null when no record, as today)" },
  "penalty":         [ { "penalty": 0.5, "...": "payload of GET /summary/attendance-penalty?startDate&endDate" } ],
  "checkinToday":    { "...": "payload of GET /v1/checkin/me" },
  "announcements":   [ { "...": "AnnouncementResponseDto" } ],
  "teamLeave":       [ { "...": "payload of GET /leave/get/all/leave/team/calendar?start_date&end_date" } ]
}
```

`announcements` follows the widget's current rule. HR admins who are not managers get
`GET /admin/announcements/all` (all, including inactive). Everyone else gets
`GET /summary/announcements/all` (active only). 400 if `month` is out of range, `to` is before `from`
(or `penaltyTo` before `penaltyFrom`), or either range (after defaults) spans more than 366 days, both
ends inclusive. The dashboard sends at most one year (the penalty range is the whole year).

Replaces: `GET /summary?year`, `/summary/overtime_balance`, `/summary/attendance-penalty`,
`/v1/checkin/me` (TodayCheckIn), `/summary/announcements/all` or `/admin/announcements/all`
(HRAnnouncements), `/leave/get/all/leave/team/calendar` (CalendarListComponent).

## 4. `GET /v1/calendar?from=&to=[&dvsn_CD=]`

The calendar page's three reads. `from` and `to` are the **first and last day shown, both inclusive**
(the page's `from` and `lastShown`). Both are required. 400 if `to` is before `from` or the range spans
more than 366 days (both ends inclusive). The page sends six weeks.

```json
{
  "events":    [ { "...": "payload of GET /v1/calendar/events?from=<from>&to=<to + 1 day>" } ],
  "holidays":  [ { "...": "payload of GET /holidays/get/all/holidays?start_date=<from>&end_date=<to>" } ],
  "teamLeave": [ { "...": "payload of GET /leave/get/all/leave/team/calendar?start_date=<from>&end_date=<to>" } ]
}
```

The events endpoint takes an exclusive end, so the server adds one day, as the page does today.
Event visibility is the same as `/events` (managers see all; others see the events they are invited
to). A part that fails (for example a range over the events limit) is `null`, and the page should show
its "load failed" toast for that part as it does now.

Replaces: `calendarEvents(from, to)`, `getAllHolidays(from, lastShown)`,
`calendarOfDepartment({startDate: from, endDate: lastShown})` in `app/(summary)/calendar/page.tsx`.

## 5. `GET /v1/rules?include=context`

Without `include`, the response is exactly as before: `{ leave, overtime, attendance, limits, canManage }`.
With `include=context` (comma lists are accepted, e.g. `include=context`), one key is added:

```json
{
  "leave": { "...": "..." }, "overtime": { "...": "..." }, "attendance": { "...": "..." }, "limits": { }, "canManage": { },
  "context": {
    "leaveTypes":  [ { "id": "AL", "name": "Annual leave", "defaultBalanceDay": 18, "enabled": true, "description": "..." } ],
    "leavePeriod": { "year": 2026, "started": true, "validFrom": "2026-01-01", "validUntil": "2026-12-31" },
    "jobTypes":    [ { "...": "payload of GET /v1/job-types" } ],
    "schedules":   { "schedules": [ ], "...": "payload of GET /v1/schedules" },
    "checkIn":     { "methods": ["MOBILE"], "locations": [ ], "...": "payload of GET /v1/checkin/setup" }
  }
}
```

| Part | Same as | Permission |
|---|---|---|
| `leaveTypes` | `GET /admin/leave-types` | The request filter's rule for `GET /admin/leave-types` (HR admins only) plus its `leave.policy` check |
| `leavePeriod` | `year/started/validFrom/validUntil` of `GET /v1/leave-ops/balances?year=<this year>` (computed without building everyone's balances) | `leave.policy` |
| `jobTypes` | `GET /v1/job-types` | `overtime.policy` |
| `schedules` | `GET /v1/schedules` | `attendance.policy` |
| `checkIn` | `GET /v1/checkin/setup` | `attendance.policy` |

A part the caller may not read is `null`. The page then leaves that section out, as `loadPolicyContext`
does today.

Replaces: `getRules()` + `loadPolicyContext(area)` for each area (`features/policies/components/policyText.ts`,
`app/(summary)/policies/page.tsx`).

---

## 6. Batch endpoints

Each item runs through the single-item service method: own transaction, same checks. One failing item
does not stop the others. Results come back in request order as `{ id, ok, error, result? }`. Batches
hold 1–200 items (400 otherwise). HR is checked once up front (403 for non-HR, as the single endpoints).

### 6a. `POST /v1/auth/approve-requests` (HR admins)

Body: an array of the same objects `POST /v1/auth/approve-request` takes (`KosignUserDTO`).

```json
[ { "userId": "new.joiner", "flnm": "New Joiner", "eml": "...", "dvsn_CD": "...", "...": "..." }, { "userId": "ghost" } ]
```

```json
{ "status": true, "message": "1 of 2 approved.", "payload": [
  { "id": "new.joiner", "ok": true,  "error": null, "result": { "userId": "new.joiner", "emailSent": true } },
  { "id": "ghost",      "ok": false, "error": "Sign-up request not found." }
] }
```

Only requests that are still **pending** can be approved, in the batch and in the single endpoint (an
already approved or removed account: 409 / `ok: false`, "This sign-up request is no longer pending.").
The same `userId` twice (case and spaces ignored) is approved once; the repeat is `ok: false`,
`error: "Duplicate."`. `error` is the message of an expected error (not found, not pending, bad input);
any unexpected error is logged on the server and reported as `"Failed."`.

`result` is the single endpoint's payload. The web app sends at most 200 items per call (larger
selections go in sequential chunks). Replaces the loop in `handleBulkApproveUsers`
(`features/summary/components/details/client.tsx`).

### 6b. `POST /v1/auth/reset-locks` (HR admins)

Body: array of user IDs: `["a.user", "b.user"]`. Each is unlocked like `DELETE /v1/auth/reset-lock/{userId}`.

```json
{ "status": true, "message": "2 of 2 unlocked.", "payload": [
  { "id": "a.user", "ok": true, "error": null }, { "id": "b.user", "ok": true, "error": null }
] }
```

Replaces the `resetAuthCount` loop in `handleBulkResetUsers` (`client.tsx`).

### 6c. `POST /files/upload` (several files)

Multipart, signed in. Compatible with today's calls:

- one file in part `file` → `payload: { "filename": "ORG_x_20261213.png" }` (unchanged);
- several files in repeated parts named `files` (a `file` part may be added and comes first) →
  `payload: [ { "filename": "..." }, { "filename": "..." } ]` in the same order.

All files are checked before any is stored: not empty, at most 20, a filename without `..`, an allowed
type, and the size limits. Allowed types: jpg, jpeg, png, gif, webp, svg, bmp, heic, heif, pdf, doc,
docx, xls, xlsx, csv, txt (400 otherwise). Each file at most `app.upload.max-file-bytes` (default 10 MB)
and the whole call at most `app.upload.max-request-bytes` (default 50 MB): 413 otherwise. A body over
`spring.servlet.multipart.max-file-size` / `max-request-size` is also a 413. The salary import upload
has the same per-file limit.

`GET /files/{filename}` always sends `X-Content-Type-Options: nosniff`. Raster images open inline. SVG
and every type that is not an image or PDF are sent as `Content-Disposition: attachment` with
`Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; sandbox` (an SVG logo in an
`<img>` still shows). Replaces the
`uploadFile` loop in `features/notifications/components/AnnouncementFormDialog.tsx` (~:151).

### 6d. Role assignment: no gap, nothing added

`PUT /admin/user_management/update/user/{loginIds}/role/{roles}` already takes comma-separated login
IDs **and** comma-separated roles (`Set<Role>`), and **sets** the user's roles to exactly that set
(needs `roles.manage` for non-HR; the company must keep one HR admin). The per-role fallback in
`features/employees/api/userManage.ts` `AssignRoles` (~:108) is wrong rather than a workaround. Each
PUT replaces the roles, so the loop leaves only the last role. The frontend should drop the fallback
and show the error of the single multi-role call.

---

## 7. Canonical read endpoints (duplicates)

| Data | Canonical | Switch from | Notes |
|---|---|---|---|
| Work hours | **`GET /admin/hourset/catalog`** (new) → `{ hourSets, workTypes }` | `GET /admin/hourset/getAllHourSet` (= `hourSets`) and `GET /admin/WorkHour_set/AllWorkHOurs` (= `workTypes`); **both removed** in this branch | The two old lists are not the same data: hour sets can exist without a work type, so neither old endpoint could replace the other. `UpdateWorkHoursModal` and `update-user-info` call both, so the new endpoint returns both in one call. Access: HR admins or `attendance.policy` (path area `hourset`). |
| Positions | **`GET /summary/positions`** for the employee position names (free text on users) | n/a | Not real duplicates. `/summary/positions` = distinct position names of my company's employees (`List<String>`, any signed-in user, used by UMS approval in `client.tsx`). `/admin/org/positions` = job positions of the organization module with holders and vacancies (admin, org permission). Keep both. The employee-facing one stays open to non-admins. |
| Leave balances | **`GET /v1/leave-ops/balances?year`** (HR / `leave.policy`, whole company) | `GET /subordinate/get/leave_balance_detail` where the caller is HR | Not switched for managers: the subordinate endpoint lets a `MANAGER_ADMIN` see their own department, and leave-ops has no manager scope. The old endpoint stays the manager source until leave-ops gets that scope (separate change). |
| "Get me" | **`GET /v1/me/bootstrap`** for the shell (its `user` field = `/summary/logInUser`). **`GET /v1/me/profile`** for the profile page | `/summary/logInUser` (`features/auth/api/login.ts`) | `logInUser` returns the raw `User` entity. `/v1/me/profile` is the shaped profile with pending change requests. New screens should use `/v1/me/profile`, and the shell should use bootstrap. |

Not done (too big for this step): moving departments to org units (`/admin/department/**` →
`/admin/org/**`). The badge, leave and overtime HR counts still join `department` like the existing lists.
