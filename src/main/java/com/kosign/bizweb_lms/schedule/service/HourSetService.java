package com.kosign.bizweb_lms.schedule.service;

import com.kosign.bizweb_lms.common.tenant.CurrentCompany;

import com.kosign.bizweb_lms.schedule.dto.HoursetRequestDto;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.schedule.model.WorkHourSet;
import com.kosign.bizweb_lms.schedule.model.WorkType;
import com.kosign.bizweb_lms.schedule.repository.HourSetRepository;
import com.kosign.bizweb_lms.schedule.repository.WorkHourSetRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class HourSetService {

    private final HourSetRepository hourSetRepository;
    private final WorkHourSetRepository workHourSetRepository;
    private final CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.employee.repository.UserRepository userRepository;
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;

    public HourSet createHourSet(HoursetRequestDto hoursetRequestDto){
        roleService.requireAnyPermission("attendance.policy", "settings.manage");
        // Validate that end time is after start time
        validateTimeOrder(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime());
        
        // Check for duplicate work hours
        checkDuplicateWorkHours(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime(), null);
        
        HourSet hourSet = new HourSet();
        hourSet.setStartWorkTime(hoursetRequestDto.getStartWorkTime());
        hourSet.setEndWorkTime(hoursetRequestDto.getEndWorkTime());
        hourSet.setOrgId(currentCompany.id());
        
        // Associate with WorkHourSet if provided
        WorkHourSet workHourSet = null;
        if (hoursetRequestDto.getWorkHourSetId() != null) {
            workHourSet = workHourSetRepository.findByIdAndOrgId(hoursetRequestDto.getWorkHourSetId(), currentCompany.id())
                    .orElseThrow(() -> new NotFoundExceptionClass("WorkHourSet not found with id: " + hoursetRequestDto.getWorkHourSetId()));
            hourSet.setWorkHourSet(workHourSet);
            
            // Validate time duration based on work type
            validateTimeDuration(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime(), workHourSet.getWorkType());
        }
        
        hourSet.setFlexMinutes(flexWindow(hourSet, workHourSet));
        return hourSetRepository.save(hourSet);
    }
    public List<HourSet> getAllHourset(){
        return hourSetRepository.findByOrgIdOrderByIdAsc(currentCompany.id());
    }

    public HourSet updateHourSet(HoursetRequestDto hoursetRequestDto, Long id){
        roleService.requireAnyPermission("attendance.policy", "settings.manage");
        HourSet hourSet = hourSetRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new NotFoundExceptionClass("Hour set id not found"));
        
        // Validate that end time is after start time
        validateTimeOrder(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime());
        
        // Check for duplicate work hours (excluding current record)
        checkDuplicateWorkHours(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime(), id);
        
        hourSet.setStartWorkTime(hoursetRequestDto.getStartWorkTime());
        hourSet.setEndWorkTime(hoursetRequestDto.getEndWorkTime());
        hourSet.setOrgId(currentCompany.id());
        
        // Determine which WorkHourSet to use for validation
        WorkHourSet workHourSet = null;
        if (hoursetRequestDto.getWorkHourSetId() != null) {
            // Update the association
            workHourSet = workHourSetRepository.findByIdAndOrgId(hoursetRequestDto.getWorkHourSetId(), currentCompany.id())
                    .orElseThrow(() -> new NotFoundExceptionClass("WorkHourSet not found with id: " + hoursetRequestDto.getWorkHourSetId()));
            hourSet.setWorkHourSet(workHourSet);
        } else {
            // Use existing association for validation
            workHourSet = hourSet.getWorkHourSet();
        }
        
        // Validate time duration if WorkHourSet exists
        if (workHourSet != null) {
            validateTimeDuration(hoursetRequestDto.getStartWorkTime(), hoursetRequestDto.getEndWorkTime(), workHourSet.getWorkType());
        }
        
        hourSet.setFlexMinutes(flexWindow(hourSet, workHourSet));
        return hourSetRepository.save(hourSet);
    }

    public void deleteHourSetById(Long id){
        roleService.requireAnyPermission("attendance.policy", "settings.manage");
        if (hourSetRepository.findByIdAndOrgId(id, currentCompany.id()).isEmpty()) {
            throw new NotFoundExceptionClass("HourSet Id not found");
        }
        if (id.equals(currentCompany.organization().getDefaultHourSetId())) {
            throw new IllegalArgumentException("This is the default schedule for new employees. Choose another default first.");
        }
        long inUse = userRepository.findByOrganization_Id(currentCompany.id()).stream()
                .filter(u -> u.getDefault_work_hour() != null && id.equals(u.getDefault_work_hour().getId()))
                .count();
        if (inUse > 0) {
            throw new IllegalArgumentException(inUse + (inUse == 1 ? " person works" : " people work")
                    + " this schedule. Move them to another schedule first.");
        }
        hourSetRepository.deleteById(id);
    }
    
    /**
     * Validates that end time is after start time.
     * Supports same-day and next-day scenarios (e.g., 22:00 to 06:00).
     * 
     * @param startWorkTime Start time string (format: HH:mm)
     * @param endWorkTime End time string (format: HH:mm)
     * @throws IllegalArgumentException if end time is not after start time
     */
    private void validateTimeOrder(String startWorkTime, String endWorkTime) {
        try {
            LocalTime startTime = parseTime(startWorkTime);
            LocalTime endTime = parseTime(endWorkTime);
            
            // Calculate duration
            Duration duration = Duration.between(startTime, endTime);
            
            // If duration is negative or zero, check if it's a valid next-day scenario
            if (duration.isNegative() || duration.isZero()) {
                // Check if it's a next-day scenario (e.g., 22:00 to 06:00)
                Duration nextDayDuration = duration.plusDays(1);
                // If adding a day results in a reasonable duration (less than 24 hours), it's valid
                if (nextDayDuration.toHours() >= 24) {
                    throw new IllegalArgumentException("End time must be after start time.");
                }
                // If the next-day duration is too short (less than 1 hour), it's likely an error
                if (nextDayDuration.toHours() < 1) {
                    throw new IllegalArgumentException("End time must be after start time.");
                }
            }
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid time format. Expected format: HH:mm (e.g., 09:00, 17:00)", e);
        }
    }
    
    /**
     * Checks if a work hour with the same start and end time already exists.
     * 
     * @param startWorkTime Start time string
     * @param endWorkTime End time string
     * @param excludeId ID to exclude from check (for updates)
     * @throws IllegalArgumentException if duplicate found
     */
    private void checkDuplicateWorkHours(String startWorkTime, String endWorkTime, Long excludeId) {
        List<HourSet> existingHourSets = hourSetRepository.findByOrgIdOrderByIdAsc(currentCompany.id());
        
        for (HourSet existing : existingHourSets) {
            // Skip the current record if updating
            if (excludeId != null && existing.getId().equals(excludeId)) {
                continue;
            }
            
            if (existing.getStartWorkTime().equals(startWorkTime) && 
                existing.getEndWorkTime().equals(endWorkTime)) {
                throw new IllegalArgumentException("This work hour already exists!");
            }
        }
    }
    
    /**
     * Validates that the time duration matches the WorkType requirements.
     * FULL_TIME must be at least 8 hours, PART_TIME must be exactly 4 hours.
     * 
     * @param startWorkTime Start time string (format: HH:mm)
     * @param endWorkTime End time string (format: HH:mm)
     * @param workType The WorkType to validate against
     * @throws IllegalArgumentException if validation fails
     */
    private void validateTimeDuration(String startWorkTime, String endWorkTime, WorkType workType) {
        if (workType == null) {
            return; // No validation if workType is null
        }
        
        try {
            // Parse time strings to LocalTime
            LocalTime startTime = parseTime(startWorkTime);
            LocalTime endTime = parseTime(endWorkTime);
            
            // Calculate duration
            Duration duration = Duration.between(startTime, endTime);
            
            // Handle case where end time is on the next day (e.g., 22:00 to 06:00)
            if (duration.isNegative() || duration.isZero()) {
                duration = duration.plusDays(1);
            }
            
            long hours = duration.toHours();
            long minutes = duration.toMinutes() % 60;
            
            // Validate FULL_TIME: must be at least 8 hours
            if (workType == WorkType.FULL_TIME || workType == WorkType.FLEXIBLE) {
                if (hours < 8) {
                    throw new IllegalArgumentException(
                        String.format("FULL_TIME must be at least 8 hours. Current duration: %dh %dm", hours, minutes)
                    );
                }
                log.debug("FULL_TIME validation passed: {} hours {} minutes", hours, minutes);
            }
            
            // Validate PART_TIME: must be at least 4 hours (flexible for overtime scenarios)
            if (workType == WorkType.PART_TIME) {
                long totalMinutes = duration.toMinutes();
                long minRequiredMinutes = 4 * 60; // 4 hours in minutes
                
                if (totalMinutes < minRequiredMinutes) {
                    throw new IllegalArgumentException(
                        String.format("PART_TIME must be at least 4 hours. Current duration: %dh %dm", hours, minutes)
                    );
                }
                log.debug("PART_TIME validation passed: {} hours {} minutes (flexible)", hours, minutes);
            }
            
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid time format. Expected format: HH:mm (e.g., 09:00, 17:00)", e);
        }
    }
    
    /**
     * Parses a time string to LocalTime.
     * Supports formats: HH:mm, H:mm, HH:mm:ss
     * 
     * @param timeString Time string to parse
     * @return LocalTime object
     * @throws DateTimeParseException if parsing fails
     */
    private LocalTime parseTime(String timeString) {
        if (timeString == null || timeString.trim().isEmpty()) {
            throw new IllegalArgumentException("Time string cannot be null or empty");
        }
        
        String trimmed = timeString.trim();
        
        // Try different time formats
        String[] formats = {"HH:mm", "H:mm", "HH:mm:ss", "H:mm:ss"};
        
        for (String format : formats) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
                return LocalTime.parse(trimmed, formatter);
            } catch (DateTimeParseException e) {
                // Try next format
            }
        }
        
        throw new DateTimeParseException("Unable to parse time: " + timeString, timeString, 0);
    }

    /**
     * A flexible schedule lets people start any time between its start and end time and then work its full
     * length; the attendance reports read that as a start window as long as the schedule. Other kinds: none.
     */
    private Integer flexWindow(HourSet hourSet, WorkHourSet kind) {
        if (kind == null || kind.getWorkType() != WorkType.FLEXIBLE) return null;
        LocalTime start = parseTime(hourSet.getStartWorkTime()), end = parseTime(hourSet.getEndWorkTime());
        long mins = java.time.Duration.between(start, end).toMinutes();
        return (int) (mins <= 0 ? mins + 24 * 60 : mins);
    }
}
