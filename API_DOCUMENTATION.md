# Leave and Overtime Request API Documentation

## Overview
This documentation covers endpoints for leave requests, overtime requests, employee summary, and **user management / sync** (compare and sync with external BizWeb API, get all users by organization). Responses that return lists of requests include status counts in the payload: `request_count`, `pending_count`, `rejected_count`, `accepted_count`, and `total_count` (REQUEST + PENDING).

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
          "bizplayId": "EMP001",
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
          "bizplayId": "EMP001",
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

These endpoints support comparing and syncing user (employee) data with an external BizWeb API, and listing all users by organization.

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
`payload`: array of `UserDto` (id, name, email, department, position, bizplayId, role, managerUserDto, etc.).

**cURL Example**
```bash
curl -X GET "http://your-domain.com/new/manager/admin/user_management/allUser/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 6.2 Compare User Info (Single User – Subordinate)

**Endpoint:** `GET /subordinate/compare/info/{bizplayId}/{organizationId}`

**Description:** Calls the external compare API for one user. Returns whether data has changed (`isChanged`: "Y"/"N") and current auth/empl info. Uses the request’s `Authorization` header to call the external API.

**Path Parameters**

| Parameter        | Type   | Required | Description     |
|-----------------|--------|----------|-----------------|
| `bizplayId`     | String | Yes      | User’s bizplay ID (e.g. sambath) |
| `organizationId`| String | Yes      | Organization ID (e.g. UTLZ_590)  |

**Headers:** `Authorization: Bearer <token>` required.

**Status codes (new)**

| Code | Status text      | Description |
|------|------------------|-------------|
| 200  | OK               | Success; payload has isChanged, authResponse, emplInfo. |
| 401  | Unauthorized     | Missing or invalid JWT. |
| 500  | Internal Server Error | External compare API or server error. |

**Response (200 OK)**  
`payload`: `{ "isChanged": "N"|"Y", "authResponse": { ... }, "emplInfo": { } | { "flnm": "...", ... } }`. When nothing changed, `emplInfo` is `{}`.

**cURL Example**
```bash
curl -X GET "http://your-domain.com/subordinate/compare/info/sambath/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 6.3 Compare Then Sync User (Single User – Subordinate)

**Endpoint:** `POST /subordinate/sync/{bizplayId}/{organizationId}`

**Description:** Compares first with the external API. **Only if** `isChanged` = "Y" **and** `emplInfo` has data, calls the external sync API (PUT) and updates the local user. Otherwise returns "Nothing to update" without calling sync.

**Path Parameters**

| Parameter        | Type   | Required | Description     |
|-----------------|--------|----------|-----------------|
| `bizplayId`     | String | Yes      | User’s bizplay ID |
| `organizationId`| String | Yes      | Organization ID  |

**Headers:** `Authorization: Bearer <token>` required.

**Status codes (new)**

| Code | Status text      | Description |
|------|------------------|-------------|
| 200  | OK               | Success; either synced (payload set) or skipped (message "Nothing to update...", payload null). |
| 401  | Unauthorized     | Missing or invalid JWT. |
| 404  | Not Found        | User or organization not found when applying sync. |
| 500  | Internal Server Error | External sync API or server error. |

**Response (200 OK)**  
- When synced: `message` e.g. "Employee Info Sync successfully.", `payload`: sync payload (user fields).  
- When skipped: `message` e.g. "Nothing to update (isChanged=N)." or "Nothing to update (emplInfo empty).", `payload`: null.

**cURL Example**
```bash
curl -X POST "http://your-domain.com/subordinate/sync/sambath/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 6.4 Compare All Users by Organization (Admin)

**Endpoint:** `GET /admin/user_management/compare/{organizationId}`

**Description:** Calls the external compare API for **every user** in the given organization (from local DB). Returns a list of compare results per user (bizplayId, name, isChanged, emplInfo, or error). Use before company sync to see which users have changes.

**Path Parameters**

| Parameter        | Type   | Required | Description     |
|-----------------|--------|----------|-----------------|
| `organizationId`| String | Yes      | Organization ID (e.g. UTLZ_590) |

**Headers:** `Authorization: Bearer <token>` required. **Access:** typically HR_ADMIN (or roles allowed for `/api/admin`).

**Status codes (new)**

| Code | Status text      | Description |
|------|------------------|-------------|
| 200  | OK               | Success; payload is list of compare results per user. |
| 401  | Unauthorized     | Missing or invalid JWT. |
| 403  | Forbidden        | User not allowed to access admin compare. |
| 500  | Internal Server Error | Server or external compare API error. |

**Response (200 OK)**  
`payload`: array of:
- `bizplayId`, `name`, `isChanged` ("Y"/"N"), `emplInfo` ({} or { flnm, ... }), or `error` if compare failed for that user.

**cURL Example**
```bash
curl -X GET "http://your-domain.com/admin/user_management/compare/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

---

### 6.5 Sync All Users by Organization (Admin)

**Endpoint:** `POST /admin/user_management/sync/{organizationId}`

**Description:** Syncs users from the external system (Kosign/BizWeb) for the given organization. Calls the company sync API (PUT), then fetches users via the filter API and updates local DB. Requires `Authorization` header (via request headers).

**Path Parameters**

| Parameter        | Type   | Required | Description     |
|-----------------|--------|----------|-----------------|
| `organizationId`| String | Yes      | Organization ID (e.g. UTLZ_590) |

**Query Parameters (optional)**

| Parameter  | Type   | Required | Description                                  |
|------------|--------|----------|----------------------------------------------|
| `appId`    | String | No       | App ID for external filter API; default used if omitted |
| `status`   | String | No       | Status filter (e.g. ALL, ACTIVE); default ALL |

**Headers:** `Authorization: Bearer <token>` required (passed as request headers, e.g. `HttpHeaders`). **Access:** Admin (e.g. HR_ADMIN).

**Status codes (new)**

| Code | Status text      | Description |
|------|------------------|-------------|
| 200  | OK               | Sync completed; message "User sync completed.", payload null. |
| 401  | Unauthorized     | Missing or invalid Authorization header. |
| 403  | Forbidden        | User not allowed to access admin sync. |
| 4xx/5xx | (as returned) | From external sync/filter API; status and message reflect upstream error. |

**Response (200 OK)**  
`message`: "User sync completed.", `payload`: null.

**cURL Example**
```bash
curl -X POST "http://your-domain.com/admin/user_management/sync/UTLZ_590?appId=666121c2bf39f079789ff754&status=ALL" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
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

### Subordinate – Compare User Info
```bash
curl -X GET "http://your-domain.com/subordinate/compare/info/sambath/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Subordinate – Compare Then Sync User
```bash
curl -X POST "http://your-domain.com/subordinate/sync/sambath/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Admin – Compare All Users by Organization
```bash
curl -X GET "http://your-domain.com/admin/user_management/compare/UTLZ_590" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN"
```

### Admin – Sync All Users by Organization
```bash
curl -X POST "http://your-domain.com/admin/user_management/sync/UTLZ_590?appId=666121c2bf39f079789ff754&status=ALL" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -H "Content-Type: application/json"
```

---

## Changelog

### Version 1.2.0 (2026-02-05)
- **User Management & Sync APIs (Section 6):**
  - **GET /new/manager/admin/user_management/allUser/{useInttId}** – get all users by organization ID
  - **GET /subordinate/compare/info/{bizplayId}/{organizationId}** – compare single user with external API
  - **POST /subordinate/sync/{bizplayId}/{organizationId}** – compare then sync single user (only when isChanged=Y and emplInfo has data)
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
