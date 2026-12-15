package com.lsb.hrms.notification.controller;

import com.lsb.hrms.notification.dto.AnnouncementResponseDto;
import com.lsb.hrms.notification.dto.CreateAnnouncementRequest;
import com.lsb.hrms.notification.dto.UpdateAnnouncementRequest;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.notification.service.AnnouncementService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/admin/announcements")
@RequiredArgsConstructor
public class AnnouncementController {

    private final AnnouncementService announcementService;

    @PostMapping
    @Operation(
            summary = "Create announcement",
            description = "Creates a new announcement for the logged-in admin's organization. Organization is automatically determined from the logged-in admin user."
    )
    public ResponseEntity<ApiResponse<AnnouncementResponseDto>> createAnnouncement(
            @RequestBody CreateAnnouncementRequest request) {
        try {
            AnnouncementResponseDto announcement = announcementService.createAnnouncement(request);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Announcement created successfully",
                    announcement,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to create announcement: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Update announcement",
            description = "Updates an existing announcement. Only provided fields will be updated. Verifies the announcement belongs to the logged-in admin's organization."
    )
    public ResponseEntity<ApiResponse<AnnouncementResponseDto>> updateAnnouncement(
            @PathVariable Long id,
            @RequestBody UpdateAnnouncementRequest request) {
        try {
            AnnouncementResponseDto announcement = announcementService.updateAnnouncement(id, request);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Announcement updated successfully",
                    announcement,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to update announcement: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Delete announcement",
            description = "Deletes an announcement. Verifies the announcement belongs to the logged-in admin's organization."
    )
    public ResponseEntity<ApiResponse<Void>> deleteAnnouncement(@PathVariable Long id) {
        try {
            announcementService.deleteAnnouncement(id);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Announcement deleted successfully",
                    null,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to delete announcement: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/all")
    @Operation(
            summary = "Get all announcements (non-paginated)",
            description = "Retrieves all announcements for the logged-in admin's organization without pagination. Returns announcements ordered by pinned status (pinned first) and creation date (newest first)."
    )
    public ResponseEntity<ApiResponse<List<AnnouncementResponseDto>>> getAllAnnouncementsList() {
        try {
            List<AnnouncementResponseDto> announcements = announcementService.getAllAnnouncements();
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all announcements successfully",
                    announcements,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get announcements: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get announcement by ID",
            description = "Retrieves a specific announcement by ID. Verifies the announcement belongs to the logged-in admin's organization."
    )
    public ResponseEntity<ApiResponse<AnnouncementResponseDto>> getAnnouncementById(@PathVariable Long id) {
        try {
            AnnouncementResponseDto announcement = announcementService.getAnnouncementById(id);
            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get announcement successfully",
                    announcement,
                    LocalDateTime.now()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to get announcement: " + e.getMessage(),
                    null,
                    LocalDateTime.now()));
        }
    }
}


