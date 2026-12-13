package com.kosign.bizweb_lms.schedule.model;

public enum WorkType {
    FULL_TIME, // 8h
    PART_TIME, // 4h
    /** Flexible start: on time anywhere inside the schedule's window, then the full hours from arrival. Leave as full time. */
    FLEXIBLE,
}
