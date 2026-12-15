package com.lsb.hrms.calendar.service;

import com.lsb.hrms.leave.service.LeaveQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.lsb.hrms.common.response.Parts.part;

/**
 * GET /v1/calendar: the calendar page's three reads in one call. Each part is the payload of its own
 * endpoint (same service method, same rules); a failing part is null. Not @Transactional on purpose
 * (see MeOverviewService).
 */
@Service
@RequiredArgsConstructor
public class CalendarOverviewService {

    private final CalendarService calendarService;
    private final PublicHolidayService publicHolidayService;
    private final LeaveQueryService leaveQueryService;

    /** @param to last day shown, inclusive */
    public Map<String, Object> overview(LocalDate from, LocalDate to, String dvsnCd) {
        String dvsn = dvsnCd == null ? "" : dvsnCd;
        Map<String, Object> m = new LinkedHashMap<>();
        // /v1/calendar/events takes an exclusive end: the day after the last day shown
        m.put("events", part("events", () -> calendarService.list(from.toString(), to.plusDays(1).toString())));
        m.put("holidays", part("holidays", () -> publicHolidayService.getAllCambodiaPublicHolidayBetween(from, to)));
        m.put("teamLeave", part("teamLeave", () -> leaveQueryService.getAllLeavesInTimeframe(from, to, dvsn)));
        return m;
    }
}
