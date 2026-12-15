package com.lsb.hrms.schedule.controller;

import com.lsb.hrms.schedule.dto.HoursetRequestDto;
import com.lsb.hrms.schedule.model.HourSet;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.schedule.service.HourSetService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/admin/hourset")
@AllArgsConstructor
public class HourSetController {

    private final HourSetService hourSetService;
    private final com.lsb.hrms.schedule.service.WorkHourSetService workHourSetService;

    @GetMapping("/catalog")
    @Operation(summary = "Work hours in one call: { hourSets, workTypes }",
            description = "Canonical work-hour read. hourSets = every hour set of my company, including ones without a "
                    + "work type; workTypes = work types with their hour sets. Same access as both (HR admins or attendance.policy).")
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> catalog() {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("hourSets", hourSetService.getAllHourset());
        m.put("workTypes", workHourSetService.listAllWorkHour());
        return new ResponseEntity<>(new ApiResponse<>(true, HttpStatus.OK.value(), "OK", m, LocalDateTime.now()), HttpStatus.OK);
    }

    @PostMapping("/createHours")
    @Operation(summary = "Create hour set", description = "Creates a new hour set configuration")
    public ResponseEntity<ApiResponse<HourSet>> createHourSet(@Valid @RequestBody HoursetRequestDto hoursetRequestDto) {
        try {
            HourSet hourSet = hourSetService.createHourSet(hoursetRequestDto);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                   HttpStatus.OK.value(),
                    "Create hourSet successfully",
                    hourSet,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            // Validation errors should return BAD_REQUEST
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.BAD_REQUEST.value(),
                    e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Create hourSet: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("/updateHourSet/{id}")
    @Operation(summary = "Update hour set", description = "Updates an existing hour set configuration")
    public ResponseEntity<ApiResponse<HourSet>> updateHourSetById(@Valid @RequestBody HoursetRequestDto hoursetRequestDto, @PathVariable("id") Long id) {
        try {
            HourSet hourSet = hourSetService.updateHourSet(hoursetRequestDto, id);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                   HttpStatus.OK.value(),
                    "Update  hourSet successfully",
                    hourSet,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            // Validation errors should return BAD_REQUEST
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.BAD_REQUEST.value(),
                    e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.BAD_REQUEST);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Update  hourSet: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @DeleteMapping("/delete-hourSet/{id}")
    @Operation(summary = "Delete hour set", description = "Deletes an hour set configuration by ID")
    public ResponseEntity<ApiResponse<Void>>deleteHourSetId(@PathVariable("id") Long id){
        try{
            hourSetService.deleteHourSetById(id);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                   HttpStatus.OK.value(),
                    "Delete hourset by id successfully",
                    null,
                    LocalDateTime.now()
            ),HttpStatus.OK);
        }catch (com.lsb.hrms.common.exception.AuthException e){
            throw e;
        }catch (IllegalArgumentException e){
            return new ResponseEntity<>(new ApiResponse<>(false, HttpStatus.BAD_REQUEST.value(), e.getMessage(), null, LocalDateTime.now()),
                    HttpStatus.BAD_REQUEST);
        }catch (Exception e){
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to delete hourset by id: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
