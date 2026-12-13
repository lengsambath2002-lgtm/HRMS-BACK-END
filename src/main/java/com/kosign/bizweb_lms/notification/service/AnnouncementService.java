package com.kosign.bizweb_lms.notification.service;

import com.kosign.bizweb_lms.notification.dto.AnnouncementResponseDto;
import com.kosign.bizweb_lms.notification.dto.CreateAnnouncementRequest;
import com.kosign.bizweb_lms.notification.dto.UpdateAnnouncementRequest;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.notification.model.Announcement;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.notification.repository.AnnouncementRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnnouncementService {

    private final AnnouncementRepository announcementRepository;
    private final UserService userService;
    private final Environment environment;
    private final com.kosign.bizweb_lms.common.config.AppProperties appProperties;

    /**
     * Create a new announcement for the logged-in admin's organization.
     */
    @Transactional
    public AnnouncementResponseDto createAnnouncement(CreateAnnouncementRequest request) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization. Cannot create announcement.");
        }
        Organization organization = loggedInUser.getOrganization();

        // Handle attachments: store only filename; attachment URLs use /files/{filename}
        List<String> attachments = new ArrayList<>();
        if (request.getAttachments() != null && !request.getAttachments().isEmpty()) {
            for (String attachment : request.getAttachments()) {
                if (attachment != null && !attachment.isBlank() && !attachment.equals("string")) {
                    String filename = extractFilename(attachment);
                    if (!filename.isBlank()) {
                        attachments.add(filename);
                    }
                }
            }
        }

        Announcement announcement = Announcement.builder()
                .title(request.getTitle())
                .content(request.getContent())
                .attachments(attachments)
                .organization(organization)
                .createdBy(loggedInUser)
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .isPinned(request.getIsPinned() != null ? request.getIsPinned() : false)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        Announcement saved = announcementRepository.save(announcement);
        log.info("Created announcement ID {} by user {} in organization {}", 
                saved.getId(), loggedInUser.getLoginId(), organization.getId());

        return convertToDto(saved);
    }

    /**
     * Update an existing announcement. Verifies it belongs to the logged-in admin's organization.
     */
    @Transactional
    public AnnouncementResponseDto updateAnnouncement(Long id, UpdateAnnouncementRequest request) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        Announcement announcement = announcementRepository.findByIdAndOrganization(id, organization)
                .orElseThrow(() -> new NotFoundExceptionClass("Announcement not found or does not belong to your organization"));

        // Update only provided fields
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            announcement.setTitle(request.getTitle());
        }
        if (request.getContent() != null && !request.getContent().isBlank()) {
            announcement.setContent(request.getContent());
        }
        if (request.getAttachments() != null) {
            List<String> processedAttachments = new ArrayList<>();
            for (String attachment : request.getAttachments()) {
                if (attachment != null && !attachment.isBlank() && !attachment.equals("string")) {
                    String filename = extractFilename(attachment);
                    if (!filename.isBlank()) {
                        processedAttachments.add(filename);
                    }
                }
            }
            announcement.setAttachments(processedAttachments);
        }
        if (request.getIsActive() != null) {
            announcement.setIsActive(request.getIsActive());
        }
        if (request.getIsPinned() != null) {
            announcement.setIsPinned(request.getIsPinned());
        }
        announcement.setUpdatedAt(LocalDateTime.now());

        Announcement updated = announcementRepository.save(announcement);
        log.info("Updated announcement ID {} by user {}", updated.getId(), loggedInUser.getLoginId());

        return convertToDto(updated);
    }

    /**
     * Delete an announcement. Verifies it belongs to the logged-in admin's organization.
     */
    @Transactional
    public void deleteAnnouncement(Long id) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        Announcement announcement = announcementRepository.findByIdAndOrganization(id, organization)
                .orElseThrow(() -> new NotFoundExceptionClass("Announcement not found or does not belong to your organization"));

        announcementRepository.delete(announcement);
        log.info("Deleted announcement ID {} by user {}", id, loggedInUser.getLoginId());
    }

    /**
     * Get all announcements for the logged-in admin's organization.
     */
    public List<AnnouncementResponseDto> getAllAnnouncements() {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        List<Announcement> announcements = announcementRepository
                .findByOrganizationOrderByIsPinnedDescCreatedAtDesc(organization);

        return announcements.stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * Get paginated announcements for the logged-in admin's organization.
     */
    public Page<AnnouncementResponseDto> getAllAnnouncements(Pageable pageable) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        Page<Announcement> announcements = announcementRepository
                .findByOrganizationOrderByIsPinnedDescCreatedAtDesc(organization, pageable);

        return announcements.map(this::convertToDto);
    }

    /**
     * Get active announcements only for the logged-in user's organization (non-paginated).
     */
    public List<AnnouncementResponseDto> getActiveAnnouncements() {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        List<Announcement> announcements = announcementRepository
                .findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(organization);

        return announcements.stream()
                .map(this::convertToDto)
                .collect(Collectors.toList());
    }

    /**
     * Get active announcements only for the logged-in user's organization (paginated).
     */
    public Page<AnnouncementResponseDto> getActiveAnnouncements(Pageable pageable) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        Page<Announcement> announcements = announcementRepository
                .findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(organization, pageable);

        return announcements.map(this::convertToDto);
    }

    /**
     * Get a specific announcement by ID. Verifies it belongs to the logged-in admin's organization.
     */
    public AnnouncementResponseDto getAnnouncementById(Long id) {
        User loggedInUser = userService.getLoggedInUser();
        if (loggedInUser.getOrganization() == null) {
            throw new IllegalArgumentException("Logged-in user has no organization.");
        }
        Organization organization = loggedInUser.getOrganization();

        Announcement announcement = announcementRepository.findByIdAndOrganization(id, organization)
                .orElseThrow(() -> new NotFoundExceptionClass("Announcement not found or does not belong to your organization"));

        return convertToDto(announcement);
    }

    /**
     * Convert Announcement entity to DTO. Everyone (admin and user) sees the same isPinned value set by admin.
     */
    private AnnouncementResponseDto convertToDto(Announcement announcement) {
        List<String> attachmentList = announcement.getAttachments() != null ? announcement.getAttachments() : new ArrayList<>();
        final String base = normalizeBaseUrl(appProperties.publicUrl());
        final String filesPath = getFilesPathPrefix();

        List<String> attachmentsFileUrl = new ArrayList<>();
        List<String> attachmentsImageUrl = new ArrayList<>();
        for (String path : attachmentList) {
            if (path == null || path.isBlank()) continue;
            String filename = extractFilename(path);
            if (filename.isBlank()) continue;
            String url = base + filesPath + encodeForUrlPath(filename);
            if (isImageFilename(filename)) {
                attachmentsImageUrl.add(url);
            } else {
                attachmentsFileUrl.add(url);
            }
        }

        return AnnouncementResponseDto.builder()
                .id(announcement.getId())
                .title(announcement.getTitle())
                .content(announcement.getContent())
                .attachmentsFileUrl(attachmentsFileUrl)
                .attachmentsImageUrl(attachmentsImageUrl)
                .organizationId(announcement.getOrganization().getId())
                .createdBy(announcement.getCreatedBy().getFullName())
                .createdByLoginId(announcement.getCreatedBy().getLoginId())
                .isActive(announcement.getIsActive())
                .isPinned(announcement.getIsPinned())
                .createdAt(announcement.getCreatedAt())
                .updatedAt(announcement.getUpdatedAt())
                .build();
    }

    /** Normalize base URL: trim trailing slash. Used when building absolute attachment URLs. */
    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) return "";
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Context path + "/files/" with single slash (avoids "//" when context is "/"). */
    private String getFilesPathPrefix() {
        String ctx = environment.getProperty("server.servlet.context-path", "");
        if (ctx == null) ctx = "";
        if (!ctx.startsWith("/")) ctx = "/" + ctx;
        if (ctx.endsWith("/") && ctx.length() > 1) ctx = ctx.substring(0, ctx.length() - 1);
        return ("/".equals(ctx) ? "" : ctx) + "/files/";
    }

    /** URL-encodes filename for use in path (e.g. spaces → %20). */
    private static String encodeForUrlPath(String filename) {
        if (filename == null || filename.isBlank()) return "";
        return URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Extract filename from a path or URL (last segment after / or \).
     * e.g. "files/announcements/document.pdf" -> "document.pdf", "dysovannvoleak_20260220_125346.png" -> unchanged.
     */
    private static String extractFilename(String pathOrUrl) {
        if (pathOrUrl == null || pathOrUrl.isBlank()) {
            return "";
        }
        String normalized = pathOrUrl.replace('\\', '/').trim();
        int lastSlash = normalized.lastIndexOf('/');
        return lastSlash < 0 ? normalized : normalized.substring(lastSlash + 1);
    }

    /** Image extensions used by storage (match FileSystemStorageService). */
    private static boolean isImageFilename(String filename) {
        if (filename == null || filename.isEmpty()) return false;
        int dot = filename.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = filename.substring(dot + 1).toLowerCase();
        return ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png") || ext.equals("gif")
                || ext.equals("bmp") || ext.equals("webp") || ext.equals("svg") || ext.equals("ico");
    }
}
