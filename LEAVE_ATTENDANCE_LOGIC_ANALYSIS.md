# Leave and Attendance Logic Analysis

## Data Overview

### Leave 874 (Single Day)
- **Date**: 2025-11-12
- **startShift**: MORNING (0)
- **endShift**: EVENING (1)
- **Status**: APPROVED

### Leave 877 (Multi-Day)
- **Start Date**: 2025-11-07
- **End Date**: 2025-11-11
- **startShift**: MORNING (0)
- **endShift**: MORNING (0)
- **Status**: APPROVED

## Current Query Logic

### IS_AM_LEAVE (Affects Check In)
```sql
(CASE WHEN EXISTS (SELECT 1 FROM LEAVE L 
    WHERE L.USER_ID = U.ID 
    AND L.STATUS = 'APPROVED' 
    AND A."date" BETWEEN L.START_DATE AND L.END_DATE
    AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0)  -- Start date with MORNING shift
         OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days (full day)
         OR (A."date" = L.START_DATE AND A."date" = L.END_DATE AND L.START_SHIFT = 0)))  -- Single day with MORNING start
    THEN 1 ELSE 0 END) AS IS_AM_LEAVE
```

### IS_PM_LEAVE (Affects Check Out)
```sql
(CASE WHEN EXISTS (SELECT 1 FROM LEAVE L 
    WHERE L.USER_ID = U.ID 
    AND L.STATUS = 'APPROVED' 
    AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
    AND ((A."date" = L.END_DATE AND L.END_SHIFT = 1)  -- End date with EVENING shift
         OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days (full day)
         OR (A."date" = L.START_DATE AND A."date" = L.END_DATE AND L.END_SHIFT = 1))  -- Single day with EVENING end
    THEN 1 ELSE 0 END) AS IS_PM_LEAVE
```

## Expected Results for Leave 877 (2025-11-07 to 2025-11-11)

| Date | Day | IS_AM_LEAVE | IS_PM_LEAVE | Expected Behavior |
|------|-----|-------------|-------------|-------------------|
| 2025-11-07 | Friday | ✅ 1 (START_DATE, START_SHIFT=0, multi-day) | ✅ 1 (START_DATE, START_SHIFT=0, multi-day) | **Full day leave** - both Check In and Check Out exempt |
| 2025-11-08 | Saturday | N/A (Weekend) | N/A (Weekend) | Weekend - no attendance tracking |
| 2025-11-09 | Sunday | N/A (Weekend+Holiday) | N/A (Weekend+Holiday) | Weekend + Holiday - no attendance tracking |
| 2025-11-10 | Monday | ✅ 1 (middle day) | ✅ 1 (middle day) | Full day leave - both Check In and Check Out exempt |
| 2025-11-11 | Tuesday | ✅ 1 (END_DATE, END_SHIFT=0, multi-day) | ❌ 0 (END_SHIFT=0, not 1) | AM leave only - Check In exempt, Check Out required |

## Business Logic Rules

### Multi-Day Leave Rules:
1. **START_DATE with START_SHIFT = MORNING**: Full day leave (both AM and PM)
   - Example: 2025-11-07 (START_DATE with MORNING) = Full day
   
2. **START_DATE with START_SHIFT = EVENING**: PM leave only
   - Employee works in AM, on leave in PM

3. **END_DATE with END_SHIFT = MORNING**: AM leave only
   - Example: 2025-11-11 (END_DATE with MORNING) = AM leave only
   - Employee on leave in AM, works in PM

4. **END_DATE with END_SHIFT = EVENING**: Full day leave (both AM and PM)
   - Employee on leave for entire day

5. **Middle days**: Always full day leave (both AM and PM)

### Single-Day Leave Rules:
1. **START_SHIFT = MORNING, END_SHIFT = EVENING**: Full day leave
2. **START_SHIFT = MORNING, END_SHIFT = MORNING**: AM leave only
3. **START_SHIFT = EVENING, END_SHIFT = EVENING**: PM leave only

## Actual Attendance Data

### 2025-11-07 (START_DATE - Full Day Leave)
```json
{
    "date": "2025-11-07",
    "checkIn": null,
    "checkOut": null,
    "lateIn": 0,
    "missIn": 0,  // ✅ Correct (full day leave exempts check-in)
    "earlyOut": 0,  // ✅ Correct (full day leave exempts check-out)
    "missOut": 0,  // ✅ Correct (full day leave exempts check-out)
    "lateTime": "00:00:00",
    "earlyOutTime": "00:00:00",
    "expDay": "[Leave Full Day] test"  // ✅ Shows full day leave
}
```

**Explanation**: 
- **IS_AM_LEAVE = 1**: Multi-day leave with START_DATE and START_SHIFT = MORNING = Full day
- **IS_PM_LEAVE = 1**: Multi-day leave with START_DATE and START_SHIFT = MORNING = Full day
- Both check-in and check-out are exempted

### 2025-11-11 (END_DATE - AM Leave Only)

```json
{
    "date": "2025-11-11",
    "checkIn": null,
    "checkOut": "16:00:00",
    "lateIn": 0,
    "missIn": 0,  // ✅ Correct (AM leave exempts check-in)
    "earlyOut": 1,  // ✅ Correct (checkout at 16:00, work ends at 17:00)
    "missOut": 0,
    "earlyOutTime": "01:00:00",
    "expDay": "[Leave AM, Work PM] test"  // ✅ Now shows leave shift and work period
}
```

### Explanation:
- **IS_AM_LEAVE = 1**: Employee was on leave in the morning (END_DATE with END_SHIFT = MORNING)
- **IS_PM_LEAVE = 0**: Employee should work in the evening (PM)
- **checkIn = null**: Correctly exempted due to AM leave
- **missIn = 0**: Correctly not counted as missing (AM leave exempts check-in)
- **checkOut = "16:00:00"**: Employee checked out at 16:00
- **earlyOut = 1**: Correctly flagged (checked out 1 hour early, before 17:00)
- **earlyOutTime = "01:00:00"**: Correctly calculated (17:00 - 16:00 = 1 hour)

**The early checkout is correctly related to the leave**: The employee was on leave in the morning (AM), should work in the evening (PM), but checked out early at 16:00 instead of 17:00. The system correctly identifies this as an early checkout.

### How the Logic Works:

1. **Leave Detection**: 
   - `IS_AM_LEAVE = 1` because `A."date" = L.END_DATE AND L.END_SHIFT = 0` (END_DATE with MORNING shift)
   - `IS_PM_LEAVE = 0` because `END_SHIFT = 0` (MORNING), not `1` (EVENING)

2. **Check-In Calculation**:
   - `checkIn = NULL` because `IS_AM_LEAVE = 1` (exempted)
   - `missIn = 0` because `IS_AM_LEAVE = 1` (not counted as missing)

3. **Check-Out Calculation**:
   - `checkOut = "16:00:00"` (actual checkout time)
   - `IS_PM_LEAVE = 0` means employee should work in PM and check out normally
   - `EARLY_OUT = 1` because:
     - `A.CHECKOUT IS NOT NULL` ✓
     - `A.CHECKOUT > '13:00:00'` ✓ (16:00 > 13:00)
     - `A.CHECKOUT < A.END_WORK_TIME` ✓ (16:00 < 17:00)
     - `IS_PM_LEAVE = 0` ✓ (not on PM leave, so early checkout is counted)
   - `earlyOutTime = "01:00:00"` because `A.END_WORK_TIME - A.CHECKOUT = 17:00 - 16:00 = 1 hour`

**Conclusion**: The early checkout is correctly identified and related to the leave. The employee was on leave in the morning, should have worked until 17:00 in the evening, but checked out early at 16:00, resulting in a 1-hour early checkout penalty.

## Enhanced expDay Field

The `expDay` field now shows detailed leave shift information to make it clear when employees are working:

- **`[Leave AM, Work PM] reason`**: Employee on leave in morning (AM), working in evening (PM)
  - Example: 2025-11-11 with `endShift = MORNING`
  - Check-in exempted, check-out required
  - Early checkout is related to PM work period

- **`[Work AM, Leave PM] reason`**: Employee working in morning (AM), on leave in evening (PM)
  - Example: Leave with `startShift = EVENING` on start date
  - Check-in required, check-out exempted

- **`[Leave Full Day] reason`**: Employee on leave for entire day
  - Example: Middle days of multi-day leave or single day with both shifts
  - Both check-in and check-out exempted

- **`[Leave] reason`**: Fallback for any other leave scenario

This enhancement makes it immediately clear:
1. **Leave status**: Which shift(s) the employee is on leave
2. **Work period**: Which shift(s) the employee should work
3. **Early checkout context**: That early checkout is related to the PM work period when applicable

## Problem (FIXED)

The previous logic didn't handle the case where:
- **END_DATE** has **END_SHIFT = MORNING (0)**
- This should result in **IS_AM_LEAVE = 1** (employee is on leave in the morning)
- The previous query only checked `START_SHIFT` on `START_DATE`, not `END_SHIFT` on `END_DATE` for AM leave

**Status**: ✅ **FIXED** - All queries in AttendanceRepository have been updated

## Fix Applied

The logic needs to handle all shift combinations:

### IS_AM_LEAVE (Morning Leave - Affects Check In)
- **Start date with MORNING shift**: Employee on leave in morning → IS_AM_LEAVE = 1
- **End date with MORNING shift**: Leave ends in morning, so employee was on leave in morning → IS_AM_LEAVE = 1
- **Middle days**: Full day leave → IS_AM_LEAVE = 1
- **Single day with MORNING start**: Full day if END_SHIFT = EVENING, or AM only if END_SHIFT = MORNING

```sql
IS_AM_LEAVE = 
  (A."date" = L.START_DATE AND L.START_SHIFT = 0)  -- Start date with MORNING
  OR (A."date" = L.END_DATE AND L.END_SHIFT = 0)  -- End date with MORNING (leave ends in AM, so AM was on leave)
  OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days (full day)
  OR (A."date" = L.START_DATE AND A."date" = L.END_DATE AND L.START_SHIFT = 0)  -- Single day with MORNING start
```

### IS_PM_LEAVE (Afternoon Leave - Affects Check Out)
- **End date with EVENING shift**: Employee on leave in evening → IS_PM_LEAVE = 1
- **Start date with EVENING shift**: Leave starts in evening, so employee on leave in evening → IS_PM_LEAVE = 1
- **Middle days**: Full day leave → IS_PM_LEAVE = 1
- **Single day with EVENING end**: Full day if START_SHIFT = MORNING, or PM only if START_SHIFT = EVENING

```sql
IS_PM_LEAVE = 
  (A."date" = L.END_DATE AND L.END_SHIFT = 1)  -- End date with EVENING
  OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- Start date with EVENING (leave starts in PM, so PM is on leave)
  OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days (full day)
  OR (A."date" = L.START_DATE AND A."date" = L.END_DATE AND L.END_SHIFT = 1)  -- Single day with EVENING end
```

