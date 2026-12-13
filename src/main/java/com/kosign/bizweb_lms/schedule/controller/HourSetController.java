package com.kosign.bizweb_lms.schedule.controller;

import com.kosign.bizweb_lms.schedule.dto.HoursetRequestDto;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.schedule.service.HourSetService;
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

    @GetMapping("/getAllHourSet")
    @Operation(summary = "Get all hour sets", description = "Retrieves all hour set configurations")
    public ResponseEntity<ApiResponse<List<HourSet>>> getAllHourSet() {
        try {
            List<HourSet> hourSetList = hourSetService.getAllHourset();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                   HttpStatus.OK.value(),
                    "Get all hourSet successfully",
                    hourSetList,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get all hourSet: " + e.getMessage(),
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
        }catch (com.kosign.bizweb_lms.common.exception.AuthException e){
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
