package com.lsb.hrms.common.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;

public interface StorageService {

    /** File types an upload may have (lower-case extension). Every upload screen of the web app fits in this list. */
    Set<String> ALLOWED_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic", "heif", // images (profile photo accepts image/*)
            "pdf", "doc", "docx", "xls", "xlsx", "csv", "txt");

    /**
     * Fails with {@link UploadRejectedException} (nothing is stored) unless the file is non-empty, has a
     * filename without "..", an allowed extension ({@link #ALLOWED_EXTENSIONS}) and is within the
     * per-file size limit. {@link #store} calls it too; call it first for every file of a multi-file upload.
     */
    void validate(MultipartFile file);

    String store(MultipartFile file, String username);

    /** Store with the company ID prefixed to the filename (e.g. "ORG_X_report.pdf"). */
    String store(MultipartFile file, String username, String companyPrefix);

    Path load(String filename);

    Resource loadAsResource(String filename);

    /** Load resource from storage/image only. */
    Resource loadAsResourceFromImage(String filename);

    /** Load resource from storage/temporary only. */
    Resource loadAsResourceFromTemporary(String filename);

    /**
     * Get file or image by URL or path (no HTTP call).
     * Accepts full URL (e.g. http://localhost:3000/storage/image/xxx.png), path (storage/image/xxx.png), or filename (xxx.png).
     * Resolves to storage/image or storage/temporary by path, or by filename extension when path is just a filename.
     */
    Resource getByUrl(String urlOrPath);

    void delete(String filename);

}

