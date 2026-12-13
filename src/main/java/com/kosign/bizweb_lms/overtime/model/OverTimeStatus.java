package com.kosign.bizweb_lms.overtime.model;
/**
 * To be:
 *         1. Request : Emp. request Leave or OT.
 *         2. Pending : Manager 1 already approved, but waiting approval from Manager 2.
 *         3. Accepted : approval competed
 *         4. Rejected : One of Managers click Reject.
 * */
public enum OverTimeStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    REQUEST,
    /** the employee withdrew it before the final approval (stored as 4) */
    CANCELLED
}
