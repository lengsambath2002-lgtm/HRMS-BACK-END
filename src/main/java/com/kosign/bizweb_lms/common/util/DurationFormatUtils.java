package com.kosign.bizweb_lms.common.util;

/**
 * Utility for formatting duration as "X hours Y minutes" (or "X hour Y minute" for singular).
 */
public final class DurationFormatUtils {

    private DurationFormatUtils() {
    }

    /**
     * Formats total minutes as "X hours Y minutes".
     * Examples: 0 -> "0 hours 0 minutes", 40 -> "0 hours 40 minutes", 90 -> "1 hour 30 minutes"
     *
     * @param totalMinutes total duration in minutes (can be 0 or more)
     * @return formatted string e.g. "5 hours 30 minutes", "1 hour 0 minutes"
     */
    public static String formatHoursAndMinutes(long totalMinutes) {
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        return formatHoursAndMinutes(hours, minutes);
    }

    /**
     * Formats hours and minutes as "X hours Y minutes".
     *
     * @param hours   hours part (0 or more)
     * @param minutes minutes part (0–59)
     * @return formatted string e.g. "5 hours 30 minutes", "1 hour 0 minutes"
     */
    public static String formatHoursAndMinutes(long hours, long minutes) {
        String hourLabel = (hours == 1) ? "hour" : "hours";
        String minuteLabel = (minutes == 1) ? "minute" : "minutes";
        return String.format("%d %s %d %s", hours, hourLabel, minutes, minuteLabel);
    }

    /**
     * Formats total minutes in compact form "Xh Ym" (e.g. "5h 30m", "1h 0m").
     * Use this when the value is parsed by convertToHours or for consistent API format.
     *
     * @param totalMinutes total duration in minutes (can be 0 or more)
     * @return formatted string e.g. "5h 30m", "0h 40m"
     */
    public static String formatHoursAndMinutesCompact(long totalMinutes) {
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        return String.format("%dh%dm", hours, minutes);
    }

    /**
     * Formats a decimal hours value as "X hours Y minutes".
     * E.g. 5.5 -> "5 hours 30 minutes"
     *
     * @param decimalHours duration in hours (e.g. 5.5)
     * @return formatted string
     */
    public static String formatDecimalHoursToHoursAndMinutes(double decimalHours) {
        long totalMinutes = Math.round(decimalHours * 60);
        return formatHoursAndMinutes(totalMinutes);
    }
}
