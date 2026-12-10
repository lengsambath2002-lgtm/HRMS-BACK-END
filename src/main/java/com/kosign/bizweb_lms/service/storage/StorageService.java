package com.kosign.bizweb_lms.service.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.stream.Stream;

public interface StorageService {
    String store(MultipartFile file, String username);

    /** Store with the company ID prefixed to the filename (e.g. "ORG_X_report.pdf"). */
    String store(MultipartFile file, String username, String companyPrefix);

    Stream<Path> loadAll();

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

