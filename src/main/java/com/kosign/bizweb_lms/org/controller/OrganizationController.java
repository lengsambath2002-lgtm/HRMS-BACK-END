package com.kosign.bizweb_lms.org.controller;

import com.kosign.bizweb_lms.org.dto.OrganizationDTO;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.org.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
@RestController
@RequestMapping("/organization" )
@RequiredArgsConstructor
public class OrganizationController {
    private final OrganizationRepository organizationRepository;
    private final OrganizationService organizationService;

    @GetMapping("/all")
    @Operation(summary = "Get all organizations", description = "Retrieves all organizations in the system")
    public ResponseEntity<ApiResponse<List<Organization>>> getOrganizationAll() {
        try {
            // Only the caller's own company; platform admins use /platform/companies.
            List<Organization> organization = List.of(organizationService.myOrganization());
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            true,
                            HttpStatus.OK.value(),
                            "Find organization successfully",
                            organization,
                            LocalDateTime.now()
                    ),
                    HttpStatus.OK
            );
        } catch (Exception e) {
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            false,
                            HttpStatus.INTERNAL_SERVER_ERROR.value(),
                            "No Data Found",
                            null,
                            LocalDateTime.now()
                    ),
                    HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get organization by ID", description = "Retrieves a specific organization by its ID")
    public ResponseEntity<ApiResponse<Organization>> getOrganizationById(@PathVariable String id) {
        try {
            Organization organization = organizationService.myOrganization();
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            true,
                            HttpStatus.OK.value(),
                            "Find organization by id " + id + " successfully",
                            organization,
                            LocalDateTime.now()
                    ),
                    HttpStatus.OK
            );
        } catch (Exception e) {
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            false,
                            HttpStatus.INTERNAL_SERVER_ERROR.value(),
                            "Find organization by id : " +e,
                            null,
                            LocalDateTime.now()
                    ),
                    HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update organization", description = "Updates organization information by ID")
    public ResponseEntity<ApiResponse<Organization>> updateOrganizationById(
            @RequestBody OrganizationDTO organizationDTO,
            @PathVariable String id
    ) {
        try {
            Organization organization = organizationService.updateOrganization(organizationDTO,id);
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            true,
                            HttpStatus.OK.value(),
                            "Find organization by id " + id + " successfully",
                            organization,
                            LocalDateTime.now()
                    ),
                    HttpStatus.OK
            );
        } catch (Exception e) {
            return new ResponseEntity<>(
                    new ApiResponse<>(
                            false,
                            HttpStatus.INTERNAL_SERVER_ERROR.value(),
                            "Find organization by id : " +e,
                            null,
                            LocalDateTime.now()
                    ),
                    HttpStatus.INTERNAL_SERVER_ERROR
            );
        }
    }
}
