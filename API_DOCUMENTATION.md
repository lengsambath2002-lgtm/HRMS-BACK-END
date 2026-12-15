# Leave and Overtime Request API Documentation

## Overview
This documentation covers endpoints for leave requests, overtime requests, employee summary, and **user management** (list users by organization, create missing login accounts). Responses that return lists of requests include status counts in the payload: `request_count`, `pending_count`, `rejected_count`, `accepted_count`, and `total_count` (REQUEST + PENDING).

---

## Table of Contents

1. [Manager/Admin – Get All Leave Requests](#1-get-all-leave-requests-manageradmin)
2. [Manager/Admin – Get All Overtime Requests](#2-get-all-overtime-requests-manageradmin)
3. [User – My Leaves](#3-my-leaves-user)
4. [User – My Overtime Requests](#4-my-overtime-requests-user)
5. [User – Employee Summary by Year](#5-employee-summary-by-year-user)
6. [User Management & Sync APIs](#6-user-management--sync-apis)
7. [Common Response Fields](#common-response-fields)
8. [Error Codes](#error-codes)
9. [Changelog](#changelog)

---

## 1. Get All Leave Requests (Manager/Admin)

### Endpoint
```
GET /new/manager/admin/leave/getAllLeaveRequest
```

### Description
Retrieves paginated list of all leave requests within a date range for managers/admins with detailed status counts.

### Request Parameters

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `startDate` | LocalDate | Yes | - | Start date of the date range (ISO format: YYYY-MM-DD) |
| `endDate` | LocalDate | Yes | - | End date of the date range (ISO format: YYYY-MM-DD) |
| `page` | Integer | No | 0 | Page number (0-indexed) |
| `size` | Integer | Yes | - | Number of records per page |
| `sortDirection` | String | No | DESC | Sort direction (ASC or DESC) |
| `dvsn_CD` | String | No | "" | Department code filter |

### Example Request
```http
GET /new/manager/admin/leave/getAllLeaveRequest?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC&dvsn_CD=
```

### Response Structure

#### Success Response (200 OK)
```json
{
  "status": true,
  "message": "Get all Leave Request successfully",
  "payload": {
    "data": [
      {
        "id": 123,
        "user": {
          "id": 45,
          "name": "John Doe",
          "email": "john.doe@example.com",
          "loginId": "EMP001",
          "department": {
            "id": 1,
            "name": "Engineering",
            "departmentCode": "ENG"
          }
        },
        "leaveType": {
          "id": 1,
          "name": "Annual Leave",
          "code": "AL"
        },
        "startDate": "2026-01-15",
        "endDate": "2026-01-17",
        "duration": 3.0,
        "reason": "Personal travel",
        "status": "PENDING",
        "requestDate": "2026-01-10",
        "approvedDate": null,
        "rejectedDate": null,
        "createdAt": "2026-01-10T08:30:00.123456",
        "updatedAt": "2026-01-10T08:30:00.123456"
      }
      // ... more leave requests
    ],
    "request_count": 5,
    "pending_count": 3,
    "rejected_count": 2,
    "accepted_count": 10,
    "total_count": 8
  },
  "pagination": {
    "last": false,
    "first": true,
    "size": 20,
    "empty": false,
    "total_pages": 3,
    "current_page": 0,
    "current_total_elements": 20,
    "total_elements": 58
  },
  "date": "2026-02-03T11:30:45.123456"
}
```

#### Error Response (403 Forbidden)
```json
{
  "status": false,
  "message": "Fail to Get all Leave Request: You do not have permission to view this resource",
  "payload": null,
  "pagination": null,
  "date": "2026-02-03T11:30:45.123456"
}
```

### Status Count Fields Explanation

| Field | Description |
|-------|-------------|
| `request_count` | Number of leave requests with **REQUEST** status only |
| `pending_count` | Number of leave requests with **PENDING** status only |
| `rejected_count` | Number of leave requests with **REJECTED** status only |
| `accepted_count` | Number of leave requests with **ACCEPTED** status only |
| `total_count` | Sum of `request_count` + `pending_count` (items requiring action) |

### Leave Status Values
- `REQUEST` - Employee has submitted the leave request
- `PENDING` - First manager approved, waiting for second manager approval
- `ACCEPTED` - Leave request fully approved
- `REJECTED` - Leave request rejected by at least one manager

### Access Control
- **HR_ADMIN**: Can view all leave requests in the organization (excluding their own)
- **MANAGER_ADMIN**: Can view leave requests where they are assigned as approver

---

## 2. Get All Overtime Requests (Manager/Admin)

### Endpoint
```
GET /new/manager/admin/overtime/allOvertimeRequest
```

### Description
Retrieves paginated list of all overtime requests within a date range for managers/admins with detailed status counts.

### Request Parameters

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `startDate` | LocalDate | Yes | - | Start date of the date range (ISO format: YYYY-MM-DD) |
| `endDate` | LocalDate | Yes | - | End date of the date range (ISO format: YYYY-MM-DD) |
| `page` | Integer | No | 0 | Page number (0-indexed) |
| `size` | Integer | Yes | - | Number of records per page |
| `sortDirection` | String | No | DESC | Sort direction (ASC or DESC) |
| `dvsn_CD` | String | No | "" | Department code filter |

### Example Request
```http
GET /new/manager/admin/overtime/allOvertimeRequest?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC&dvsn_CD=
```

### Response Structure

#### Success Response (200 OK)
```json
{
  "status": true,
  "message": "Find all overtime Request successfully",
  "payload": {
    "data": [
      {
        "id": 456,
        "user": {
          "id": 45,
          "name": "John Doe",
          "email": "john.doe@example.com",
          "loginId": "EMP001",
          "department": {
            "id": 1,
            "name": "Engineering",
            "departmentCode": "ENG"
          }
        },
        "requestDate": "2026-01-20",
        "overtimeDate": "2026-01-25",
        "startTime": "18:00",
        "endTime": "22:00",
        "duration": "4:00",
        "overTimeType": "WEEKDAY",
        "reason": "Project deadline",
        "status": "PENDING",
        "approvedDate": null,
        "rejectedDate": null,
        "createdDate": "2026-01-20T14:30:00.123456",
        "lastUpdatedDate": "2026-01-20T14:30:00.123456"
      }
      // ... more overtime requests
    ],
    "request_count": 4,
    "pending_count": 6,
    "rejected_count": 1,
    "accepted_count": 15,
    "total_count": 10
  },
  "pagination": {
    "last": false,
    "first": true,
    "size": 20,
    "empty": false,
    "total_pages": 2,
    "current_page": 0,
    "current_total_elements": 20,
    "total_elements": 35
  },
  "date": "2026-02-03T11:35:20.123456"
}
```

#### Error Response (500 Internal Server Error)
```json
{
  "status": false,
  "message": "Fail to Find all overtime Request: Internal server error occurred",
  "payload": null,
  "pagination": null,
  "date": "2026-02-03T11:35:20.123456"
}
```

### Status Count Fields Explanation

| Field | Description |
|-------|-------------|
| `request_count` | Number of overtime requests with **REQUEST** status only |
| `pending_count` | Number of overtime requests with **PENDING** status only |
| `rejected_count` | Number of overtime requests with **REJECTED** status only |
| `accepted_count` | Number of overtime requests with **ACCEPTED** status only |
| `total_count` | Sum of `request_count` + `pending_count` (items requiring action) |

### Overtime Status Values
- `REQUEST` - Employee has submitted the overtime request
- `PENDING` - First manager approved, waiting for second manager approval
- `ACCEPTED` - Overtime request fully approved
- `REJECTED` - Overtime request rejected by at least one manager

### Overtime Type Values
- `WEEKDAY` - Overtime on regular working days
- `WEEKEND` - Overtime on weekends
- `HOLIDAY` - Overtime on public holidays

### Access Control
- **HR_ADMIN**: Can view all overtime requests in the organization (excluding their own)
- **MANAGER_ADMIN**: Can view overtime requests where they are assigned as approver

---

## 3. My Leaves (User)

### Endpoint
```
GET /leave/my_leaves
```

### Description
Retrieves paginated list of **logged-in user's own** leave requests within a date range, with status counts in the payload.

### Request Parameters

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `startDate` | LocalDate | Yes | - | Start date (YYYY-MM-DD) |
| `endDate` | LocalDate | Yes | - | End date (YYYY-MM-DD) |
| `page` | Integer | No | 0 | Page number (0-indexed) |
| `size` | Integer | Yes | - | Number of records per page |
| `sortDirection` | String | No | DESC | Sort direction (ASC or DESC) |

### Example Request
```http
GET /leave/my_leaves?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC
```

### Response Structure (200 OK)
```json
{
  "status": true,
  "message": "Get Leave successfully",
  "payload": {
    "data": [
      {
        "id": 123,
        "leaveType": { "id": 1, "name": "Annual Leave", "code": "AL" },
        "startDate": "2026-01-15",
        "endDate": "2026-01-17",
        "duration": 3.0,
        "reason": "Personal",
        "status": "PENDING",
        "requestDate": "2026-01-10",
        "createdAt": "2026-01-10T08:30:00",
        "updatedAt": "2026-01-10T08:30:00"
      }
    ],
    "request_count": 2,
    "pending_count": 1,
    "rejected_count": 0,
    "accepted_count": 5,
    "total_count": 3
  },
  "pagination": {
    "last": true,
    "first": true,
    "size": 20,
    "empty": false,
    "total_pages": 1,
    "current_page": 0,
    "current_total_elements": 8,
    "total_elements": 8
  },
  "date": "2026-02-03T12:00:00"
}
```

### Access
- Any **authenticated user** can call this endpoint; results are limited to their own leave requests.

---

## 4. My Overtime Requests (User)

### Endpoint
```
GET /overtime/my_overtime_request
```

### Description
Retrieves paginated list of **logged-in user's own** overtime requests within a date range, with status counts in the payload.

### Request Parameters

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `startDate` | LocalDate | Yes | - | Start date (YYYY-MM-DD) |
| `endDate` | LocalDate | Yes | - | End date (YYYY-MM-DD) |
| `page` | Integer | No | 0 | Page number (0-indexed) |
| `size` | Integer | Yes | - | Number of records per page |
| `sortDirection` | String | No | DESC | Sort direction (ASC or DESC) |

### Example Request
```http
GET /overtime/my_overtime_request?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC
```

### Response Structure (200 OK)
```json
{
  "status": true,
  "message": "Get Request OverTime by user login successfully",
  "payload": {
    "data": [
      {
        "id": 456,
        "requestDate": "2026-01-20",
        "overtimeDate": "2026-01-25",
        "startTime": "18:00",
        "endTime": "22:00",
        "duration": "4:00",
        "overTimeType": "WEEKDAY",
        "reason": "Project deadline",
        "status": "PENDING",
        "createdDate": "2026-01-20T14:30:00",
        "lastUpdatedDate": "2026-01-20T14:30:00"
      }
    ],
    "request_count": 1,
    "pending_count": 2,
    "rejected_count": 0,
    "accepted_count": 10,
    "total_count": 3
  },
  "pagination": {
    "last": true,
    "first": true,
    "size": 20,
    "empty": false,
    "total_pages": 1,
    "current_page": 0,
    "current_total_elements": 13,
    "total_elements": 13
  },
  "date": "2026-02-03T12:00:00"
}
```

### Access
- Any **authenticated user** can call this endpoint; results are limited to their own overtime requests.

---

## 5. Employee Summary by Year (User)

### Endpoint
```
GET /summary?year={year}
```

### Description
Retrieves summary information for the **logged-in employee** for the specified year: leave balances (by year) and total attendance days for that year.

### Request Parameters

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `year` | Integer | Yes | - | Year to get summary for (e.g. 2026) |

### Example Request
```http
GET /summary?year=2026
```

### Response Structure (200 OK)
```json
{
  "status": true,
  "code": 200,
  "message": "Get user summary successfully",
  "payload": {
    "attendanceCount": 220,
    "leaveBalances": {
      "annual_leave_entitlement": 18.0,
      "annual_leave_available": 12.5,
      "annual_leave_taken": 5.5,
      "special_leave_entitlement": 7.0,
      "special_leave_available": 7.0,
      "special_leave_taken": 0.0,
      "sick_leave_entitlement": 15.0,
      "sick_leave_available": 14.0,
      "sick_leave_taken": 1.0
    }
  },
  "date": "2026-02-03T12:00:00"
}
```

### Payload Fields

| Field | Type | Description |
|-------|------|-------------|
| `attendanceCount` | Integer | Total number of attendance days in the given year |
| `leaveBalances` | Object | Leave entitlements, available, and taken per leave type for the given year |

### Error Response (500)
```json
{
  "status": false,
  "code": 500,
  "message": "Fail to Get user summary: ...",
  "payload": null,
  "date": "2026-02-03T12:00:00"
}
```

### Access
- Any **authenticated user** can call this endpoint; results are for the logged-in user only.

---

## 6. User Management & Sync APIs

**For frontend:** The endpoints in this section are **new APIs**. Use the base URL and paths below; all require `Authorization: Bearer <token>` unless otherwise noted.

These endpoints list users by organization and create login accounts for employees who don't have one.

---

### 6.1 Get All Users by Organization (Manager/Admin)

**Endpoint:** `GET /new/manager/admin/user_management/allUser/{useInttId}`

**Description:** Returns all users for the given organization. `useInttId` is the **organization ID** (e.g. `UTLZ_590`). HR_ADMIN can request any organization; MANAGER_ADMIN only their own.

**Path Parameters**

| Parameter   | Type   | Required | Description        |
|------------|--------|----------|--------------------|
| `useInttId` | String | Yes      | Organization ID   |

**Headers:** `Authorization: Bearer <token>` required.

**Status codes (new)**

| Code | Status text      | Description |
|------|------------------|-------------|
| 200  | OK               | Success; payload is the list of users. |
| 401  | Unauthorized     | Missing or invalid JWT (e.g. expired). |
| 403  | Forbidden        | MANAGER_ADMIN requested another organization. |
| 500  | Internal Server Error | Server or database error. |

**Response (200 OK)**  
`payload`: array of `UserDto` (id, name, email, department, position, loginId, role, managerUserDto, etc.).

**cURL Example**
```bash
curl -X GET "http://your-domain.com/new/manager/admin/user_management/allUser/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 6.2 Create Missing Login Accounts (Admin)

**Endpoint:** `POST /admin/user_management/sync`

**Description:** Employee data is maintained in HRMS (there is no external directory to sync from). This creates a login account (approved, no password yet) for every employee of the signed-in HR admin's company that doesn't have one. Employees then set a password with "Forgot password", or HR issues a temporary one. Used by the UMS "Update" button.

**Headers:** `Authorization: Bearer <token>` required. **Access:** HR_ADMIN.

**Response (200 OK)** (plain text): `User sync completed. N new login account(s) created.`

**cURL Example**
```bash
curl -X POST "http://your-domain.com/admin/user_management/sync" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

## Common Response Fields

### Pagination Object

| Field | Type | Description |
|-------|------|-------------|
| `last` | Boolean | Whether this is the last page |
| `first` | Boolean | Whether this is the first page |
| `size` | Integer | Number of items per page |
| `empty` | Boolean | Whether the page is empty |
| `total_pages` | Integer | Total number of pages |
| `current_page` | Integer | Current page number (0-indexed) |
| `current_total_elements` | Integer | Number of items on current page |
| `total_elements` | Long | Total number of items across all pages |

### Payload Object

| Field | Type | Description |
|-------|------|-------------|
| `data` | Array | List of leave/overtime request objects |
| `request_count` | Long | Count of REQUEST status |
| `pending_count` | Long | Count of PENDING status |
| `rejected_count` | Long | Count of REJECTED status |
| `accepted_count` | Long | Count of ACCEPTED status |
| `total_count` | Long | Sum of REQUEST + PENDING counts |

---

## Error Codes

| HTTP Status | Description |
|-------------|-------------|
| 200 | Success - Request processed successfully |
| 403 | Forbidden - User does not have permission to access the resource |
| 500 | Internal Server Error - An error occurred on the server |

---

## Notes

1. **Authentication**: All endpoints require a valid JWT in the `Authorization: Bearer <token>` header.
2. **Base URL**: Replace `http://your-domain.com` with your API base URL.
3. **Date Format**: All dates should be in ISO 8601 format (YYYY-MM-DD).
4. **Timezone**: All timestamps are in the server's timezone.
5. **Sorting**: Sorting is applied on `start_date` for leave requests and `overtime_date` for overtime requests.
6. **Filtering**: Department code filtering (manager/admin endpoints) is case-insensitive and supports partial matches.
7. **Exclusion**: Manager/admin leave/overtime responses exclude the logged-in user's own requests.
8. **Total Count Logic**: `total_count` = `request_count` + `pending_count` (items requiring action), not total records.

---

## Example Usage with cURL

### Manager/Admin – Get All Leave Requests
```bash
curl -X GET "http://your-domain.com/new/manager/admin/leave/getAllLeaveRequest?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC&dvsn_CD=" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

### Manager/Admin – Get All Overtime Requests
```bash
curl -X GET "http://your-domain.com/new/manager/admin/overtime/allOvertimeRequest?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC&dvsn_CD=" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

### User – My Leaves
```bash
curl -X GET "http://your-domain.com/leave/my_leaves?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

### User – My Overtime Requests
```bash
curl -X GET "http://your-domain.com/overtime/my_overtime_request?startDate=2026-01-01&endDate=2026-02-28&page=0&size=20&sortDirection=DESC" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

### User – Employee Summary by Year
```bash
curl -X GET "http://your-domain.com/summary?year=2026" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

### Manager/Admin – Get All Users by Organization
```bash
curl -X GET "http://your-domain.com/new/manager/admin/user_management/allUser/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Admin – Create Missing Login Accounts
```bash
curl -X POST "http://your-domain.com/admin/user_management/sync" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

## Changelog

### Unreleased (cleanup/audit-2026-12)
- **Deploy the backend and frontend of this branch together**: endpoints listed below were removed, and the web app of this branch calls the new merged/batch endpoints (the mobile app is a WebView of the site; no native client calls them).
- Merged and batch endpoints ("one call instead of many"; most old endpoints are kept, the removed ones are listed below). Full contracts and the removed-vs-kept list in `docs/api-merge-2026-12.md`:
  - `GET /v1/me/badge-counts`: `{pendingSignups, lockedAccounts, pendingProfileChanges, pendingLeave, pendingOvertime}`. HR-only numbers are null for others; leave/overtime equal `total_count` of `/team/leave-requests` / `/team/overtime-requests` for the same range.
  - `GET /v1/me/bootstrap`: `{session, user, access, branding, approvers, checkinToday, badges}`, each the payload of its own endpoint.
  - `GET /v1/me/home?year&month&monthYear&from&to&penaltyFrom&penaltyTo`: `{summary, overtimeBalance, penalty, checkinToday, announcements, teamLeave}`.
  - `GET /v1/calendar?from&to` (both inclusive): `{events, holidays, teamLeave}`.
  - `GET /v1/rules?include=context` adds `context: {leaveTypes, leavePeriod, jobTypes, schedules, checkIn}`; without `include`, unchanged.
  - In merged reads, a part the caller may not see (or that fails) is `null`; the call itself does not fail.
  - Batch: `POST /v1/auth/approve-requests` (array of approve-request bodies), `POST /v1/auth/reset-locks` (array of user IDs). Both [HR] and return per-item `{id, ok, error, result?}`.
  - `POST /files/upload` also takes several files in repeated `files` parts and returns `[{filename}, ...]`; a single `file` part works as before.
  - `GET /admin/hourset/catalog`: `{hourSets, workTypes}`, the canonical work-hour read (replaces `getAllHourSet` + `AllWorkHOurs`, both removed).
- Removed because the merged endpoints replace them: `GET /v1/auth/badge-counts` (→ `/v1/me/badge-counts`), `GET /v1/calendar/events?from&to` (→ `/v1/calendar`; event create/update/delete stay), `GET /admin/hourset/getAllHourSet` and all of `/admin/WorkHour_set/**` (`WorkHourSetController`, → `/admin/hourset/catalog`).
- Security hardening: `POST /files/upload` allows only jpg, jpeg, png, gif, webp, svg, bmp, heic, heif, pdf, doc, docx, xls, xlsx, csv, txt (400), at most 10 MB per file and 50 MB per call (413; `app.upload.max-file-bytes` / `app.upload.max-request-bytes`), all files checked before any is stored; salary import has the same per-file limit. `GET /files/**` sends `nosniff`; SVG and non-image/PDF files download with a sandbox CSP. `POST /v1/auth/approve-request(s)` approves only pending requests (409 otherwise); duplicate IDs in a batch → `"Duplicate."`; unexpected batch errors are reported as `"Failed."`. `/v1/me/home` and `/v1/calendar` ranges are capped at 366 days (400). `User.codeExpiration` and `User.updatedBy` are no longer serialized.
- Removed endpoints with no caller in the web app:
  - Device approval: `POST /device/mob/register-device`, all of `/admin/device-management/**`; `pendingDevices` is no longer in `GET /v1/auth/badge-counts`; the `devices.manage` role permission is gone (roles saved with it keep working: it is dropped when a role is shown or saved; any other unknown permission is still a 400 on save).
  - Old check-in: `POST /attendance/check_in_scan`, `/check_out_scan`, `/check_in_scan_ip`, `/check_out_scan_ip` (check-in uses `/v1/checkin/*`).
  - `GET /overtime/overtime_types`, `/overtime/get/all/overtime/{departmentId}`, `/overtime/get/all/overtime/user_login/{year}`.
  - `GET /leave/overall`, `/leave/work_shifts`, `/leave/get/leave/{leaveTypeId}`, `/leave/get/leave/login_user/{year}`, `/leave/get/all/leave/department/{departmentId}`, `/leave/get/all/leave/team/{departmentId}` (`/leave/get/all/leave/team/calendar` stays).
  - `/admin/WorkHour_set/addHours`, `/updateWorkHourSet/{id}`, `/deleteWorkHOur/{id}`, `/getWorkHourById/{id}`.
  - `/admin/user_management/userRoles/{loginId}/{orgId}`, `/organization`, `/assign-default-work-hour/{id}`, `/department/{id}`, `/insert_user` (approval uses `POST /v1/auth/approve-request`).
  - `/admin/manage-user/getAllManager`, `/findAlluserManager`.
  - `/admin/department/check`, `/count`, `/count/{orgId}`.
  - `/admin/overtime_balance` (GET root), `GET /user/{loginId}`, `POST /initialize/{year}`, `PUT /user/{loginId}/job-type`, `POST /sync/user/{loginId}`, `GET /year/{year}`, `GET /user/{loginId}/year/{year}`.
  - `GET /v1/calendar/events/{id}`, `GET /admin/employees/{id}`.
  - `DELETE /v1/auth/approve/{userId}`, `GET /v1/auth/departments/{companyCode}`, and the long-form aliases (`/{appId}/{orgId}`, `/{orgId}`) of `auth/users`, `empl/account`, `auth/list-users`, `auth/admin/reset-password`, `auth/remove-request`, `auth/remove-auth`, `auth/lock-account`, `auth/reset-lock`.
  - `GET /admin/attendances/all-attendance/total/current-date`, `GET /team/attendance/details`.
  - Paged `GET /summary/announcements` and `GET /admin/announcements`, and `GET /admin/announcements/active` (the `/all` endpoints stay).
  - `GET /admin/org/my-scope`, `/admin/org/unassigned`, `/admin/org/unit-types`; `GET /admin/profile-changes/pending-count`.
  - `GET /admin/month-working-days`, `GET /admin/month-working-days/year/{y}/month/{m}`.
  - `/organization/all`, `GET|PUT /organization/{id}`.
  - `GET /notification/firebase/status`, `POST /notification/register`, `POST /notification/push`.
  - `/admin/leave_balance/assign/leave_type/{id}`, `/get/all/leave_balance`, `/get/leave_balance_detail`, `/initialize/leave_type`.
  - `GET /holidays/initialize`, `GET /public_holidays/get/all/public_holiday`, `GET /files/list`.

### Version 1.4.0 (2026-12-10)
- Settings that used to be fixed in `application.properties` are now managed in the app:
  - **First-run setup** (public, only while no platform admin exists): `GET /v1/setup/status` → `{ setupRequired }`; `POST /v1/setup` with `setupCode` (printed in the server log at startup), `companyName`, `userId`, `flnm`, `eml`, `password`. Creates the platform's own company (active at once) and its first platform admin. 403 wrong code, 409 already set up. Replaces `app.platform.bootstrap-*`.
  - **Platform admins** (platform admins only): `GET /platform/admins`; `POST /platform/admins` `{ orgId, userId }`; `DELETE /platform/admins/{orgId}/{userId}` (the last platform admin cannot be removed). Replaces `app.platform.admin-ids`.
  - `POST /platform/companies/{orgId}/users/{userId}/reset-password` (platform admins): emails a temporary password, e.g. to a locked-out HR admin. Replaces `app.auth.bootstrap-admin-password`.
  - `GET|PUT /v1/company/branding` also has `googleDomains` (email domains allowed for Sign in with Google, per company; empty = any; replaces `app.auth.google.allowed-domains`) and `defaultHourSetId` (the company's work schedule for new employees; empty = its first schedule; replaces `app.default-work-hour-id`).
- The login ID field is called `loginId` everywhere (was `bizplayId`); database columns `users.login_id` and `overtime_balance.login_id` (renamed automatically from `bizplay_id` at startup).
- `GET /v1/auth/departments/{companyCode}` takes the company code (not the company ID).

### Version 1.3.0 (2026-12-10)
- Removed the BizWeb compare/sync endpoints (`GET /subordinate/compare/info/...`, `POST /subordinate/sync/...`, `GET /admin/user_management/compare/{organizationId}`) and `GET /admin/user_management/initialize`: HRMS is the only source of employee data.
- `POST /admin/user_management/sync` now only creates missing login accounts (section 6.2).
- New `POST /v1/auth/google` (public): body `{ "idToken": "<Google ID token>" }`. The backend verifies the token with Google (signature, issuer, expiry, audience = `app.auth.google.client-id`), requires a verified email, and signs in the one active HRMS account using that email; returns the same session payload as `/v1/auth/credentials`. Errors: 400 token missing, 401 invalid token, 403 pending/disabled/inactive, 404 no account uses the email (or Google sign-in disabled), 409 several accounts use the email, 423 locked.
- `PUT /admin/leave_balance/update/leave_balance/{userId}` also accepts `fullName`, `email`, `phone` and `position`; a changed email is copied to the employee's login account.

### Version 1.2.0 (2026-02-05)
- **User Management & Sync APIs (Section 6):**
  - **GET /new/manager/admin/user_management/allUser/{useInttId}** – get all users by organization ID
  - **GET /subordinate/compare/info/{loginId}/{organizationId}** – compare single user with external API
  - **POST /subordinate/sync/{loginId}/{organizationId}** – compare then sync single user (only when isChanged=Y and emplInfo has data)
  - **GET /admin/user_management/compare/{organizationId}** – compare all users in organization
  - **POST /admin/user_management/sync/{organizationId}** – sync all users (path + optional appId, status; Authorization via request headers)
- Added cURL examples for all new endpoints

### Version 1.1.0 (2026-02-03)
- Documented user-facing endpoints: **GET /leave/my_leaves**, **GET /overtime/my_overtime_request** with payload status counts
- Documented **GET /summary?year=** (employee summary by year)
- Added Table of Contents and reorganized sections (Manager/Admin vs User)
- Added cURL examples for all documented endpoints

### Version 1.0.0 (2026-02-03)
- Added status count fields in payload (request_count, pending_count, rejected_count, accepted_count, total_count)
- Separated REQUEST and PENDING status counts
- Changed total_count logic to sum of REQUEST + PENDING only
- Moved count fields from pagination to payload object for better structure
