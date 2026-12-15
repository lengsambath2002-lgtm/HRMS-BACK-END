package com.lsb.hrms.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response DTO for announcement")
public class AnnouncementResponseDto {
    
    @Schema(description = "Announcement ID", example = "1")
    private Long id;
    
    @Schema(description = "Announcement title", example = "Important Company Update")
    private String title;
    
    @Schema(description = "Announcement content", example = "This is an important announcement for all employees.")
    private String content;

    @Schema(description = "Full URLs for non-image attachments (e.g. PDF) for download", example = "[\"https://example.com/files/user_20260101_120000.pdf\"]")
    private List<String> attachmentsFileUrl;

    @Schema(description = "Full URLs for image attachments (use in img src)", example = "[\"https://example.com/files/user_20260101_120001.jpg\"]")
    private List<String> attachmentsImageUrl;

    @Schema(description = "Organization ID", example = "org-123")
    private String organizationId;
    
    @Schema(description = "Created by user's full name", example = "John Doe")
    private String createdBy;
    
    @Schema(description = "Created by user's login ID", example = "john.doe")
    private String createdByLoginId;
    
    @Schema(description = "Whether the announcement is active", example = "true")
    private Boolean isActive;
    
    @Schema(description = "Whether the announcement is pinned", example = "false")
    private Boolean isPinned;

    @Schema(description = "Board category", example = "NEWS")
    private String category;
    
    @Schema(description = "Creation timestamp", example = "2026-01-29T10:00:00")
    private LocalDateTime createdAt;
    
    @Schema(description = "Last update timestamp", example = "2026-01-29T10:00:00")
    private LocalDateTime updatedAt;
}
