package com.kosign.bizweb_lms.schedule.service;

import com.kosign.bizweb_lms.common.tenant.CurrentCompany;

import com.kosign.bizweb_lms.schedule.dto.WorkHourSetRequestDto;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.common.exception.NullPointerExceptionClass;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static java.time.Duration.between;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class WorkHourSetService {
    private final WorkHourSetRepository workHourSetRepository;
    private final HourSetRepository hourSetRepository;
    private final CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.employee.service.RoleService roleService;


    public WorkHourSet createWorkHour(WorkHourSetRequestDto workHourSetRequestDto) {
        roleService.requirePermission("settings.manage");
        WorkHourSet workHourSet= new WorkHourSet();
        if (workHourSetRequestDto.getWorkType()==null){
            throw new NullPointerExceptionClass("WorkType can not be blank or null");
        }
        
        // Check if workType already exists
        Optional<WorkHourSet> existingWorkHourSet = workHourSetRepository.findFirstByOrgIdAndWorkTypeOrderByIdAsc(currentCompany.id(), workHourSetRequestDto.getWorkType());
        log.debug("Checking if workType '{}' exists: {}", workHourSetRequestDto.getWorkType(), existingWorkHourSet.isPresent());
        
        if (existingWorkHourSet.isPresent()) {
            log.warn("Attempted to create duplicate workType: {} (existing ID: {})", 
                    workHourSetRequestDto.getWorkType(), existingWorkHourSet.get().getId());
            throw new IllegalArgumentException("WorkType '" + workHourSetRequestDto.getWorkType() + "' already exists (ID: " + existingWorkHourSet.get().getId() + "). WorkType cannot be duplicated.");
        }
        
        workHourSet.setWorkType(workHourSetRequestDto.getWorkType());
        workHourSet.setOrgId(currentCompany.id());
        
        // Handle hourSetIds - can be null or empty
        List<HourSet> hourSets = new ArrayList<>();
        if (workHourSetRequestDto.getHourSetIds() != null && !workHourSetRequestDto.getHourSetIds().isEmpty()) {
            hourSets = workHourSetRequestDto.getHourSetIds().stream()
                    .map(hourSetId -> hourSetRepository.findByIdAndOrgId(hourSetId, currentCompany.id())
                            .orElseThrow(() -> new NotFoundExceptionClass("HourSet not found with id: " + hourSetId)))
                    .collect(Collectors.toList());
        }
        
        // Maintain bidirectional relationship: set workHourSet on each HourSet
        // Also validate that all HourSets comply with workType rules (e.g., PART_TIME = 4 hours)
        for (HourSet hourSet : hourSets) {
            hourSet.setWorkHourSet(workHourSet);
            // Validate time duration for PART_TIME
            validateHourSetDuration(hourSet, workHourSet.getWorkType());
        }
        
        workHourSet.setHourSets(hourSets);
        return workHourSetRepository.save(workHourSet);
    }

    public WorkHourSet updateWorkHour(Long workHourId, WorkHourSetRequestDto workHourSetRequestDto) {
        roleService.requirePermission("settings.manage");
        WorkHourSet workHourSet = workHourSetRepository.findByIdAndOrgId(workHourId, currentCompany.id())
                .orElseThrow(() -> new NotFoundExceptionClass("Work hour id is not found"));
        if (workHourSetRequestDto.getWorkType()==null){
            throw new NullPointerExceptionClass("Work hour can not be blank or null");
        }
        
        // Check if workType already exists in another record (excluding current record)
        if (workHourSetRepository.existsByOrgIdAndWorkTypeAndIdNot(currentCompany.id(), workHourSetRequestDto.getWorkType(), workHourId)) {
            throw new IllegalArgumentException("WorkType '" + workHourSetRequestDto.getWorkType() + "' already exists. WorkType cannot be duplicated.");
        }
        
        workHourSet.setWorkType(workHourSetRequestDto.getWorkType());
        workHourSet.setOrgId(currentCompany.id());
        
        // Get existing HourSets
        List<HourSet> existingHourSets = new ArrayList<>(workHourSet.getHourSets());
        
        // Get updated HourSets from request (can be null or empty)
        List<HourSet> updatedHourSets = new ArrayList<>();
        if (workHourSetRequestDto.getHourSetIds() != null && !workHourSetRequestDto.getHourSetIds().isEmpty()) {
            updatedHourSets = workHourSetRequestDto.getHourSetIds().stream()
                    .map(hourSetId -> hourSetRepository.findByIdAndOrgId(hourSetId, currentCompany.id())
                            .orElseThrow(() -> new NotFoundExceptionClass("HourSet not found with id: " + hourSetId)))
                    .collect(Collectors.toList());
        }
        
        // Create a set of updated HourSet IDs for efficient lookup
        Set<Long> updatedHourSetIds = updatedHourSets.stream()
                .map(HourSet::getId)
                .collect(Collectors.toSet());
        
        // Remove HourSets that are no longer in the updated list
        // Set their workHourSet to null to maintain referential integrity
        for (HourSet existingHourSet : existingHourSets) {
            if (!updatedHourSetIds.contains(existingHourSet.getId())) {
                existingHourSet.setWorkHourSet(null);
            }
        }
        
        // Update all HourSets to have correct workHourSet reference
        // Also validate that all HourSets comply with workType rules
        for (HourSet updatedHourSet : updatedHourSets) {
            updatedHourSet.setWorkHourSet(workHourSet);
            // Validate time duration for PART_TIME
            validateHourSetDuration(updatedHourSet, workHourSet.getWorkType());
        }
        
        // Update the collection and save once
        workHourSet.setHourSets(updatedHourSets);
        return workHourSetRepository.save(workHourSet);
    }

    public List<WorkHourSet> listAllWorkHour() {
        return workHourSetRepository.findAllWithHourSets(currentCompany.id());
    }

    public void deleteWorkHour(Long id) {
        roleService.requirePermission("settings.manage");
        WorkHourSet workHour = workHourSetRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new NotFoundExceptionClass("Id not found"));
        
        // Before deleting, set workHourSet to null on all associated HourSets
        // to maintain referential integrity
        List<HourSet> hourSets = new ArrayList<>(workHour.getHourSets());
        for (HourSet hourSet : hourSets) {
            hourSet.setWorkHourSet(null);
        }
        
        workHourSetRepository.deleteById(workHour.getId());
    }

    public WorkHourSet getWorkHourById(Long id) {
        return workHourSetRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new NotFoundExceptionClass("Work hour set not found with id: " + id));
    }
    
    /**
     * Validates that an HourSet's duration matches the WorkType requirements.
     * PART_TIME must be exactly 4 hours.
     * 
     * @param hourSet The HourSet to validate
     * @param workType The WorkType to validate against
     * @throws IllegalArgumentException if validation fails
     */
    private void validateHourSetDuration(HourSet hourSet, WorkType workType) {
        if (workType == null || hourSet == null) {
            return;
        }
        
        String startTime = hourSet.getStartWorkTime();
        String endTime = hourSet.getEndWorkTime();
        
        if (startTime == null || endTime == null) {
            return; // Skip validation if times are not set
        }
        
        try {
            LocalTime start = parseTime(startTime);
            LocalTime end = parseTime(endTime);
            Duration duration = between(start, end);
            
            // Handle overnight shifts
            if (duration.isNegative() || duration.isZero()) {
                duration = duration.plusDays(1);
            }
            
            long hours = duration.toHours();
            long minutes = duration.toMinutes() % 60;
            
            if (workType == WorkType.PART_TIME) {
                // PART_TIME must be at least 4 hours (flexible for overtime scenarios)
                long totalMinutes = duration.toMinutes();
                long minRequiredMinutes = 4 * 60; // 4 hours in minutes
                
                if (totalMinutes < minRequiredMinutes) {
                    throw new IllegalArgumentException(
                        String.format("HourSet (ID: %d) with PART_TIME must be at least 4 hours. Current duration: %dh %dm", 
                            hourSet.getId() != null ? hourSet.getId() : 0, hours, minutes)
                    );
                }
            }
        } catch (Exception e) {
            if (e instanceof IllegalArgumentException) {
                throw e;
            }
            // Ignore parsing errors here - they're handled in HourSetService
            log.debug("Could not validate HourSet duration: {}", e.getMessage());
        }
    }
    
    /**
     * Parses a time string to LocalTime.
     */
    private LocalTime parseTime(String timeString) {
        if (timeString == null || timeString.trim().isEmpty()) {
            throw new IllegalArgumentException("Time string cannot be null or empty");
        }
        
        String trimmed = timeString.trim();
        String[] formats = {"HH:mm", "H:mm", "HH:mm:ss", "H:mm:ss"};
        
        for (String format : formats) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
                return LocalTime.parse(trimmed, formatter);
            } catch (DateTimeParseException e) {
                // Try next format
            }
        }
        
        throw new java.time.format.DateTimeParseException("Unable to parse time: " + timeString, timeString, 0);
    }
}
