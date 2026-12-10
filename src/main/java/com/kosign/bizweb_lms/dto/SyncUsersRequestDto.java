package com.kosign.bizweb_lms.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for admin user sync API.
 * Allows caller to specify which organization to sync.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Input for user sync from external system")
public class SyncUsersRequestDto {

    @Schema(description = "Organization ID (e.g. UTLZ_590). Required for sync/filter API and local DB update.", example = "UTLZ_590", requiredMode = Schema.RequiredMode.REQUIRED)
    private String organizationId;

    @Schema(description = "Optional: App ID for external filter API. If not set, default is used.")
    private String appId;

    @Schema(description = "Optional: Status filter for external API (e.g. ALL, ACTIVE). Default ALL.")
    private String status;
}
