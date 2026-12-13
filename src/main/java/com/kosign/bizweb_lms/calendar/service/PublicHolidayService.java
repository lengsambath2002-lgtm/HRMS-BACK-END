package com.kosign.bizweb_lms.calendar.service;

import com.kosign.bizweb_lms.common.tenant.CurrentCompany;

import com.kosign.bizweb_lms.common.config.CalendarificProperties;
import com.kosign.bizweb_lms.calendar.model.Public_Holiday;
import com.kosign.bizweb_lms.calendar.repository.PublicHolidayRespository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PublicHolidayService {

    private static final String CAMBODIA_COUNTRY_CODE = "KH";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final PublicHolidayRespository publicHolidayRespository;
    private final CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;
    private final CalendarificProperties calendarificProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    public List<Public_Holiday> getAllCambodiaPublicHoliday() {
        return publicHolidayRespository.findByOrgIdOrderByDateAsc(currentCompany.id());
    }

    /** Find public holidays between start and end date inclusive (date format yyyy-MM-dd). */
    public List<Public_Holiday> getAllCambodiaPublicHolidayBetween(LocalDate startDate, LocalDate endDate) {
        return publicHolidayRespository.findForCompanyBetween(
                currentCompany.id(),
                startDate.toString(),
                endDate.toString());
    }

    /**
     * Sync Cambodia public holidays for the given year from Calendarific API
     * (aligned with timeanddate.com Cambodia calendar, e.g. https://www.timeanddate.com/calendar/?year=2026&country=140).
     * Replaces any existing public holidays for that year.
     *
     * @param year e.g. 2026
     * @return list of saved public holidays for the year
     */
    @Transactional
    public List<Public_Holiday> syncHolidaysForYear(int year) {
        roleService.requirePermission("holidays.manage");
        String url = UriComponentsBuilder.fromHttpUrl(calendarificProperties.getUrl())
                .queryParam("api_key", calendarificProperties.getKey())
                .queryParam("country", CAMBODIA_COUNTRY_CODE)
                .queryParam("year", year)
                .toUriString();

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        if (response == null || !response.containsKey("response")) {
            throw new IllegalStateException("Calendarific API returned no response");
        }
        Map<String, Object> responseBody = (Map<String, Object>) response.get("response");
        List<Map<String, Object>> holidays = (List<Map<String, Object>>) responseBody.get("holidays");
        if (holidays == null) {
            return List.of();
        }

        // Remove existing holidays for this year
        String yearPrefix = String.valueOf(year);
        String orgId = currentCompany.id();
        int deleted = publicHolidayRespository.deleteForCompanyYear(orgId, yearPrefix);
        log.info("Syncing public holidays for year {}: removed {} existing", year, deleted);

        List<Public_Holiday> toSave = holidays.stream()
                .filter(h -> !((List<String>) h.get("type")).contains("Season"))
                .map(h -> {
                    String name = (String) h.get("name");
                    String iso = (String) ((Map<String, Object>) h.get("date")).get("iso");
                    LocalDate d = LocalDate.parse(iso);
                    String dateStr = d.format(DATE_FORMAT);
                    String day = d.getDayOfWeek().name().charAt(0) + d.getDayOfWeek().name().substring(1).toLowerCase();

                    Public_Holiday ph = new Public_Holiday();
                    ph.setName(name);
                    ph.setDate(dateStr);
                    ph.setDay(day);
                    ph.setOrgId(orgId);
                    return ph;
                })
                .collect(Collectors.toList());

        List<Public_Holiday> saved = publicHolidayRespository.saveAll(toSave);
        log.info("Synced {} public holidays for year {}", saved.size(), year);
        return saved;
    }
}
