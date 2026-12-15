package com.lsb.hrms.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request DTO for creating an announcement")
public class CreateAnnouncementRequest {
    
    @NotBlank(message = "Title is required")
    @Schema(description = "Announcement title", example = "Important Company Update", required = true)
    private String title;
    
    @NotBlank(message = "Content is required")
    @Schema(description = "Announcement content", example = "This is an important announcement for all employees.", required = true)
    private String content;
    
    @Schema(description = "List of attachment file paths or URLs (optional)", example = "[\"files/announcements/document.pdf\", \"files/announcements/image.jpg\"]")
    private List<String> attachments;
    
    @Schema(description = "Whether the announcement is active (default: true)", example = "true")
    private Boolean isActive;
    
    @Schema(description = "Whether the announcement should be pinned (default: false)", example = "false")
    private Boolean isPinned;

    @Schema(description = "Board category: GENERAL, NEWS, POLICY, EVENT or HOLIDAY (default GENERAL)", example = "NEWS")
    private String category;
}
