package com.lsb.hrms.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request DTO for updating an announcement")
public class UpdateAnnouncementRequest {
    
    @Schema(description = "Announcement title", example = "Updated Company Announcement")
    private String title;
    
    @Schema(description = "Announcement content", example = "Updated announcement content.")
    private String content;
    
    @Schema(description = "List of attachment file paths or URLs (optional)", example = "[\"files/announcements/document.pdf\", \"files/announcements/image.jpg\"]")
    private List<String> attachments;
    
    @Schema(description = "Whether the announcement is active", example = "true")
    private Boolean isActive;
    
    @Schema(description = "Whether the announcement should be pinned", example = "true")
    private Boolean isPinned;

    @Schema(description = "Board category: GENERAL, NEWS, POLICY, EVENT or HOLIDAY (default GENERAL)", example = "NEWS")
    private String category;
}
