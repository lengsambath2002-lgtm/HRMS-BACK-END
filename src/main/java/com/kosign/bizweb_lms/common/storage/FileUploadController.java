package com.kosign.bizweb_lms.common.storage;

import com.kosign.bizweb_lms.common.config.BuildConfig;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.common.storage.StorageFileNotFoundException;
import com.kosign.bizweb_lms.common.storage.StorageService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * REST API for file storage: serve by filename, upload, list, and delete.
 * Served files are stored under {@link BuildConfig#getFolderPath()}/storage/image or storage/temporary.
 * <p>
 * <b>Right way to get a file or image:</b>
 * <ul>
 *   <li>Use a single URL: {@code GET {baseUrl}{contextPath}/files/{filename}}</li>
 *   <li>Example: {@code https://wehr.kosign.dev/api/files/photo.png} (encode spaces as %20 in filename)</li>
 *   <li>Do not use separate paths for "image" vs "file" — this controller looks in storage/image for image extensions (e.g. .png, .jpg) and storage/temporary for others, with fallback to the other folder if not found.</li>
 *   <li>For announcements, use the URLs from attachmentsFileUrl and attachmentsImageUrl — they already point to this endpoint.</li>
 * </ul>
 */
@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Files", description = "File serve, upload, list, and delete. Base path: /api/files (see server.servlet.context-path).")
public class FileUploadController {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final StorageService storageService;
    private final UserService userService;
    private final CurrentCompany currentCompany;
    private final OrganizationRepository organizationRepository;

    /**
     * Company that owns files stored without a company prefix (uploaded before companies were
     * separated). Empty = no such files: unprefixed files belong to nobody.
     */
    @org.springframework.beans.factory.annotation.Value("${app.storage.legacy-files-company:}")
    private String legacyFilesCompany;

    @GetMapping("/list")
    @Operation(summary = "List uploaded files", description = "Returns filenames only; clients build URLs using base URL + context-path + /files/{filename}.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "List of file metadata (filename)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<ApiResponse<List<Map<String, String>>>> listUploadedFiles() throws IOException {
        String myCompany = currentCompany.id();
        List<String> companyPrefixes = companyPrefixes();
        List<Map<String, String>> files = storageService.loadAll()
                .filter(path -> belongsToCompany(path.getFileName().toString(), myCompany, companyPrefixes))
                .map(path -> {
                    Map<String, String> fileInfo = new HashMap<>();
                    fileInfo.put("filename", path.getFileName().toString());
                    return fileInfo;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.<List<Map<String, String>>>builder()
                .status(true)
                .statusCode(HttpStatus.OK.value())
                .message("Files retrieved successfully")
                .payload(files)
                .date(LocalDateTime.now())
                .build());
    }

    @GetMapping(value = "/{filename:.+}", produces = { MediaType.APPLICATION_OCTET_STREAM_VALUE, "image/*", "application/pdf" })
    @Operation(summary = "Serve file or image", description = "Serves a file by filename. Images are loaded from storage/image, other files from storage/temporary; falls back to the other folder if not found. Returns 404 if the file does not exist.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "File or image content"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filename"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "File not found")
    })
    public ResponseEntity<Resource> serveFile(
            @Parameter(description = "Stored filename (e.g. user_20260220_141330.jpg)", required = true)
            @PathVariable String filename) {
        validateFilename(filename);

        boolean isImage = isImageExtension(filename);
        Resource file = loadResource(filename, isImage);

        String contentType = getContentType(filename);
        String disposition = isImage ? "inline" : "attachment";
        String safeFilename = sanitizeContentDispositionFilename(file.getFilename());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + safeFilename + "\"")
                .body(file);
    }

    private List<String> companyPrefixes() {
        return organizationRepository.findAll().stream()
                .map(Organization::getId)
                .filter(id -> id != null && !id.isBlank())
                .map(id -> id.replaceAll("[^A-Za-z0-9_\\-]", "_") + "_")
                .toList();
    }

    /**
     * New uploads are stored as "{companyId}_{name}". Files without any company prefix were uploaded
     * before companies were separated and belong to the original company.
     */
    private boolean belongsToCompany(String filename, String companyId, List<String> companyPrefixes) {
        if (filename == null || companyId == null) return false;
        String own = companyId.replaceAll("[^A-Za-z0-9_\\-]", "_") + "_";
        if (filename.startsWith(own)) return true;
        if (legacyFilesCompany == null || legacyFilesCompany.isBlank() || !legacyFilesCompany.trim().equals(companyId)) return false;
        return companyPrefixes.stream().noneMatch(filename::startsWith);
    }

    private Resource loadResource(String filename, boolean isImage) {
        try {
            return isImage
                    ? storageService.loadAsResourceFromImage(filename)
                    : storageService.loadAsResourceFromTemporary(filename);
        } catch (StorageFileNotFoundException e) {
            try {
                return isImage
                        ? storageService.loadAsResourceFromTemporary(filename)
                        : storageService.loadAsResourceFromImage(filename);
            } catch (StorageFileNotFoundException e2) {
                throw new StorageFileNotFoundException("File not found: " + filename);
            }
        }
    }

    private static void validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename must not be empty");
        }
        if (filename.contains("..") || filename.contains("/") || filename.contains("\\")) {
            throw new IllegalArgumentException("Invalid filename: path traversal not allowed");
        }
    }

    private static String sanitizeContentDispositionFilename(String filename) {
        if (filename == null) return "download";
        return filename.replace("\"", "'").replace("\\", "_");
    }

    private static boolean isImageExtension(String filename) {
        if (filename == null) return false;
        String lower = filename.toLowerCase();
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".gif") || lower.endsWith(".bmp") || lower.endsWith(".webp")
                || lower.endsWith(".svg") || lower.endsWith(".ico");
    }

    private static String getContentType(String filename) {
        if (filename == null) return DEFAULT_CONTENT_TYPE;
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG_VALUE;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF_VALUE;
        if (lower.endsWith(".bmp")) return "image/bmp";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".ico")) return "image/x-icon";
        if (lower.endsWith(".pdf")) return MediaType.APPLICATION_PDF_VALUE;
        return DEFAULT_CONTENT_TYPE;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload file", description = "Stores file in storage/image or storage/temporary by extension. Returns filename; client builds URL using base URL + context-path + /files/{filename}.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "File stored; payload contains filename"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Empty or missing file"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<ApiResponse<Map<String, String>>> handleFileUpload(
            @Parameter(description = "File to upload", required = true, content = @Content(mediaType = "multipart/form-data", schema = @Schema(type = "string", format = "binary")))
            @RequestPart(value = "file", required = false) MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty or not provided");
        }

        String username = resolveUploadUsername();
        String savedFileName = storageService.store(file, username, currentCompany.id());

        Map<String, String> payload = new HashMap<>();
        payload.put("filename", savedFileName);

        return ResponseEntity.ok(ApiResponse.<Map<String, String>>builder()
                .status(true)
                .statusCode(HttpStatus.OK.value())
                .message("File uploaded successfully")
                .payload(payload)
                .date(LocalDateTime.now())
                .build());
    }

    private String resolveUploadUsername() {
        try {
            var user = userService.getLoggedInUser();
            if (user.getName() != null && !user.getName().isBlank()) return user.getName();
            if (user.getLoginId() != null && !user.getLoginId().isBlank()) return user.getLoginId();
            if (user.getFullName() != null && !user.getFullName().isBlank()) return user.getFullName();
        } catch (Exception e) {
            log.debug("No logged-in user for upload; using default username");
        }
        return "user";
    }

    @DeleteMapping("/{filename:.+}")
    @Operation(summary = "Delete file", description = "Deletes a file by filename. File is looked up in both storage/image and storage/temporary.")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "File deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filename"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "File not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @Parameter(description = "Stored filename to delete", required = true) @PathVariable String filename) {
        validateFilename(filename);
        // Only files of the signed-in user's company ("not found" otherwise).
        if (!belongsToCompany(filename, currentCompany.id(), companyPrefixes())) {
            throw new StorageFileNotFoundException("File not found: " + filename);
        }
        if (!storageService.loadAsResource(filename).exists()) {
            throw new StorageFileNotFoundException("File not found: " + filename);
        }
        storageService.delete(filename);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .status(true)
                .statusCode(HttpStatus.OK.value())
                .message("File deleted successfully")
                .payload(null)
                .date(LocalDateTime.now())
                .build());
    }
}

