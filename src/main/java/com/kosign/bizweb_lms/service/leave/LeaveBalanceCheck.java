package com.kosign.bizweb_lms.service.leave;

import java.util.Map;

/**
 * How many days of a leave type an employee can still request.
 * <ul>
 *   <li>Starts from what the employee's leave screen shows as available (approved leave already taken off, and
 *       in "deduct" mode the days for late / missed check-ins).</li>
 *   <li>Requests still waiting for approval hold their days too, so two requests cannot together exceed it.</li>
 *   <li>Special leave is taken from annual leave first, then from the special leave balance (the company's rule
 *       for approved leave), so waiting special leave holds annual days first.</li>
 *   <li>The company may allow some days in advance (Settings → Leave → Policy, default 0).</li>
 * </ul>
 * Keys are lower-case leave type ids ("annual_leave", "special_leave", ...).
 */
public final class LeaveBalanceCheck {

    private LeaveBalanceCheck() {
    }

    /**
     * @param type      leave type requested (lower case)
     * @param available days available per type, after approved leave
     * @param waiting   days in requests not yet approved or rejected, per type
     * @param advance   days the company lets employees go below zero
     * @return days the employee can still request for this type
     */
    public static double requestable(String type, Map<String, Double> available, Map<String, Double> waiting, double advance) {
        double al = available.getOrDefault("annual_leave", 0.0);
        double alWaiting = waiting.getOrDefault("annual_leave", 0.0);
        double sp = available.getOrDefault("special_leave", 0.0);
        double spWaiting = waiting.getOrDefault("special_leave", 0.0);
        double alFree = al - alWaiting;
        switch (type) {
            case "annual_leave": {
                // waiting special leave uses annual days first
                double specialFromAl = Math.max(0, Math.min(spWaiting, alFree));
                return alFree - specialFromAl + advance;
            }
            case "special_leave":
                return Math.max(0, alFree) + sp - spWaiting + advance;
            default:
                return available.getOrDefault(type, 0.0) - waiting.getOrDefault(type, 0.0) + advance;
        }
    }

    /** Leave-day amounts in messages: 1, 1.5, 0.25. */
    public static String days(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(Math.round(d * 100) / 100.0);
    }
}
