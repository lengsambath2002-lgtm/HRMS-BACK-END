package com.lsb.hrms.calendar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lsb.hrms.common.config.CalendarificProperties;
import com.lsb.hrms.calendar.dto.HolidayDto;
import com.lsb.hrms.calendar.model.Holiday;
import com.lsb.hrms.calendar.repository.HolidayRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HolidayService {

    private final HolidayRepository holidayRepository;
    private final CalendarificProperties calendarificProperties;
    private final RestTemplate restTemplate;

    public List<HolidayDto> getEveryPublicHolidays(int year) {
        String url = UriComponentsBuilder.fromHttpUrl(calendarificProperties.getUrl())
                .queryParam("api_key", calendarificProperties.getKey())
                .queryParam("country", "KH") // Cambodia country code
                .queryParam("year", year)
                .toUriString();

        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        List<Map<String, Object>> holidays = (List<Map<String, Object>>) ((Map<String, Object>) response.get("response")).get("holidays");

        List<HolidayDto> holidayDtos = holidays.stream()
                .filter(holiday -> !((List<String>) holiday.get("type")).contains("Season")) // Exclude "Season" type
                .map(holiday -> {
                    String name = (String) holiday.get("name");
                    String description = (String) holiday.get("description");
                    String date = (String) ((Map<String, Object>) holiday.get("date")).get("iso");
                    String type = ((List<String>) holiday.get("type")).get(0);

                    return new HolidayDto(name, description, date, type);
                })
                .collect(Collectors.toList());

        return holidayDtos;
    }




    public List<Holiday>getAllHolidays(LocalDate startDate, LocalDate endDate){
        return holidayRepository.findBetweenStartDateAndEndDate(
                startDate.toString(),
                endDate.toString()
        );
    }



}
