package com.kosign.bizweb_lms.schedule.controller;

import com.kosign.bizweb_lms.schedule.dto.WorkHourSetRequestDto;
import com.kosign.bizweb_lms.schedule.model.WorkHourSet;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.schedule.service.WorkHourSetService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("admin/WorkHour_set")
public class WorkHourSetController {

    private final WorkHourSetService workHourSetService;

    public WorkHourSetController(WorkHourSetService workHourSetService) {
        this.workHourSetService = workHourSetService;
    }

    @PostMapping("/addHours")
    @Operation(summary = "Create work hour set", description = "Creates a new work hour set configuration")
    public ResponseEntity<ApiResponse<WorkHourSet>> createWorkHour(@Valid @RequestBody WorkHourSetRequestDto workHourSetRequestDto){
        try {
            WorkHourSet workHourSet = workHourSetService.createWorkHour(workHourSetRequestDto);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Create WorkHourSet  successfully",
                    workHourSet,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to Create WorkHourSet: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e));
        }
    }


    @PutMapping("/updateWorkHourSet/{workHourId}")
    @Operation(summary = "Update work hour set", description = "Updates an existing work hour set configuration")
    public ResponseEntity<ApiResponse<WorkHourSet>> updateWorkHourSet(@PathVariable("workHourId") Long workHourId, @Valid @RequestBody WorkHourSetRequestDto workHourSetRequestDto){
        try {
            WorkHourSet workHourSet = workHourSetService.updateWorkHour(workHourId,workHourSetRequestDto);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "update workHour successfully",
                    workHourSet,
                    LocalDateTime.now()
            ),HttpStatus.OK);
        }catch (Exception e){
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "fail to update workHour:" + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ),com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e));
        }
    }

    @GetMapping("/AllWorkHOurs")
    @Operation(summary = "Get all work hour sets", description = "Retrieves all work hour set configurations")
    public ResponseEntity<ApiResponse<List<WorkHourSet>>>getAllWorkHours(){
        try {
            List<WorkHourSet> workHourSetList = workHourSetService.listAllWorkHour();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all workHourSet successfully",
                    workHourSetList,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to Get all workHourSet: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e));
        }
    }


    @DeleteMapping("/deleteWorkHOur/{id}")
    @Operation(summary = "Delete work hour set", description = "Deletes a work hour set configuration by ID")
    public ResponseEntity<ApiResponse<Void>>deleteWorkHourById(@PathVariable("id")Long id){
        try {
            workHourSetService.deleteWorkHour(id);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Delete WorkHourSet successfully",
                    null,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to Delete WorkHourSet: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e));
        }
    }

    @GetMapping("/getWorkHourById/{id}")
    @Operation(summary = "Get work hour set by ID", description = "Retrieves a specific work hour set configuration by ID")
    public ResponseEntity<ApiResponse<WorkHourSet>>getWorkHourById(@PathVariable("id") Long id) {
        try {
            WorkHourSet workHourSet = workHourSetService.getWorkHourById(id);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get workHourSet by id successfully",
                    workHourSet,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e).value(),
                    "Fail to Get workHourSet by id: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), com.kosign.bizweb_lms.common.exception.ApiErrors.statusOf(e));
        }
    }
}
