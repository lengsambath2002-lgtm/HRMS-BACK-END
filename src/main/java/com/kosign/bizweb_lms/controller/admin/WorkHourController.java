//package com.kosign.bizweb_lms.controller.admin;
//
//import com.google.protobuf.Api;
//import com.kosign.bizweb_lms.dto.WorkHourRequestDto;
//import com.kosign.bizweb_lms.model.WorkHour;
//import com.kosign.bizweb_lms.response.ApiResponse;
//import com.kosign.bizweb_lms.service.WorkHourService;
//import org.hibernate.jdbc.Work;
//import org.springframework.http.HttpStatus;
//import org.springframework.http.ResponseEntity;
//import org.springframework.web.bind.annotation.*;
//
//import java.time.LocalDateTime;
//import java.util.List;
//import java.util.Optional;
//
//@RestController
//@RequestMapping("admin/WorkHour")
//public class WorkHourController {
//    private final WorkHourService workHourService;
//
//    public WorkHourController(WorkHourService workHourService) {
//        this.workHourService = workHourService;
//    }
//
//    @PostMapping("/addHours")
//    public ResponseEntity<ApiResponse<WorkHour>>createWorkHour(@RequestBody WorkHourRequestDto workHourRequestDto){
//        return new ResponseEntity<>(new ApiResponse<>(
//                "Create WorkHour successfully",
//                workHourService.createWorkHour(workHourRequestDto),
//                LocalDateTime.now()
//
//        ), HttpStatus.OK);
//    }
//
//    @GetMapping("/AllWorkHOurs")
//    public ResponseEntity<ApiResponse<List<WorkHour>>>getAllWorkHours(){
//        return new ResponseEntity<>(new ApiResponse<>(
//                "Get All workHour successfully",
//                workHourService.listAllWorkHour(),
//                LocalDateTime.now()
//        ),HttpStatus.OK);
//    }
//
//
//    @DeleteMapping("/deleteWorkHOur/{id}")
//    public ResponseEntity<ApiResponse<Void>>deleteWorkHourById(@PathVariable("id")Long id){
//        return new ResponseEntity<>(new ApiResponse<>(
//                "Delete successfully",
//                workHourService.deleteWorkHour(id),
//                LocalDateTime.now()
//        ),HttpStatus.OK);
//    }
//
//    @GetMapping("/getWorkHourById/{id}")
//    public ResponseEntity<ApiResponse<Optional<WorkHour>>>getWorkHourById(@PathVariable("id") Long id){
//        return new ResponseEntity<>(new ApiResponse<>(
//                "Get Work hour by id successfully",
//                workHourService.getWorkHourById(id),
//                LocalDateTime.now()
//        ),HttpStatus.OK);
//    }
//}
