package com.kosign.bizweb_lms.schedule.service;

import com.kosign.bizweb_lms.common.tenant.CurrentCompany;

import com.kosign.bizweb_lms.schedule.dto.MonthWorkingDaysDto;
import com.kosign.bizweb_lms.schedule.dto.MonthWorkingDaysItemDto;
import com.kosign.bizweb_lms.schedule.model.MonthWorkingDays;
import com.kosign.bizweb_lms.schedule.repository.MonthWorkingDaysRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MonthWorkingDaysService {

    private static final int DEFAULT_WORKING_DAYS = 22;

    private final MonthWorkingDaysRepository monthWorkingDaysRepository;
    private final CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;

    /**
     * Get working days for a given year and month. Returns configured value or default (22).
     */
    public int getWorkingDaysForMonth(int year, int month) {
        return getWorkingDaysForMonth(currentCompany.id(), year, month);
    }

    /** Working days of one company's month (22 when the company has not set it). */
    public int getWorkingDaysForMonth(String orgId, int year, int month) {
        return monthWorkingDaysRepository.findByOrgIdAndYearAndMonth(orgId, year, month)
                .map(MonthWorkingDays::getWorkingDays)
                .orElse(DEFAULT_WORKING_DAYS);
    }

    public List<MonthWorkingDaysDto> getByYear(int year) {
        return monthWorkingDaysRepository.findByOrgIdAndYearOrderByMonthAsc(currentCompany.id(), year).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public List<MonthWorkingDaysDto> getAll() {
        return monthWorkingDaysRepository.findByOrgIdOrderByYearDescMonthDesc(currentCompany.id()).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public Optional<MonthWorkingDaysDto> getByYearAndMonth(int year, int month) {
        return monthWorkingDaysRepository.findByOrgIdAndYearAndMonth(currentCompany.id(), year, month).map(this::toDto);
    }

    @Transactional
    public MonthWorkingDaysDto createOrUpdate(int year, int month, int workingDays) {
        roleService.requirePermission("settings.manage");
        if (workingDays < 1 || workingDays > 31) {
            throw new IllegalArgumentException("Working days must be between 1 and 31");
        }
        MonthWorkingDays entity = monthWorkingDaysRepository.findByOrgIdAndYearAndMonth(currentCompany.id(), year, month)
                .orElseGet(() -> {
                    MonthWorkingDays e = new MonthWorkingDays();
                    e.setYear(year);
                    e.setMonth(month);
                    e.setOrgId(currentCompany.id());
                    return e;
                });
        entity.setWorkingDays(workingDays);
        entity = monthWorkingDaysRepository.save(entity);
        return toDto(entity);
    }

    /**
     * Create or update working days for a year with multiple month entries in one request.
     * Example: year=2025, months=[ {month:1, workingDays:22}, {month:2, workingDays:20}, ... ]
     */
    @Transactional
    public List<MonthWorkingDaysDto> createOrUpdateBatch(int year, List<MonthWorkingDaysItemDto> months) {
        roleService.requirePermission("settings.manage");
        if (months == null || months.isEmpty()) {
            throw new IllegalArgumentException("At least one month entry is required");
        }
        return months.stream()
                .filter(item -> item.getMonth() != null && item.getWorkingDays() != null)
                .map(item -> createOrUpdate(year, item.getMonth(), item.getWorkingDays()))
                .collect(Collectors.toList());
    }

    @Transactional
    public void delete(int year, int month) {
        roleService.requirePermission("settings.manage");
        monthWorkingDaysRepository.findByOrgIdAndYearAndMonth(currentCompany.id(), year, month)
                .ifPresent(monthWorkingDaysRepository::delete);
    }

    private MonthWorkingDaysDto toDto(MonthWorkingDays e) {
        return MonthWorkingDaysDto.builder()
                .id(e.getId())
                .year(e.getYear())
                .month(e.getMonth())
                .workingDays(e.getWorkingDays())
                .build();
    }
}
