package com.lsb.hrms.common.storage;

import com.lsb.hrms.common.config.AppProperties;
import com.lsb.hrms.common.config.BuildConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static com.google.common.io.Files.getFileExtension;

@Slf4j
@Service
public class FileSystemStorageService implements StorageService {

    private final Path filePath;
    private final Path imagePath;
    private final java.security.SecureRandom random = new java.security.SecureRandom();

    /** Largest single file accepted (bytes); app.upload.max-file-bytes, default 10 MB. */
    private final long maxFileBytes;

    public FileSystemStorageService(AppProperties appProperties,
                                    @Value("${app.upload.max-file-bytes:10485760}") long maxFileBytes) {
        this.maxFileBytes = maxFileBytes;
        // Images: <app.storage.root>/storage/image, other files: <app.storage.root>/storage/temporary
        Path basePath = appProperties.storageRoot();
        String normalizedLocation = basePath.toString();
        this.filePath = basePath.resolve(BuildConfig.STORAGE).resolve(BuildConfig.TEMPORARY);
        this.imagePath = basePath.resolve(BuildConfig.STORAGE).resolve(BuildConfig.IMAGE);
        
        log.info("Storage paths initialized:");
        log.info("Storage root (app.storage.root): {}", normalizedLocation);
        log.info("File path: {}", this.filePath.toAbsolutePath());
        log.info("Image path: {}", this.imagePath.toAbsolutePath());
    }
    
    @Override
    public String store(MultipartFile file, String username) {
        return store(file, username, null);
    }

    @Override
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw UploadRejectedException.badRequest("File is empty or not provided");
        }
        if (file.getSize() > maxFileBytes) {
            throw UploadRejectedException.tooLarge(maxFileBytes);
        }
        String baseName = baseName(file);
        String ext = getFileExtension(baseName).toLowerCase(java.util.Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw UploadRejectedException.badRequest("This file type is not allowed. Allowed: "
                    + String.join(", ", new java.util.TreeSet<>(ALLOWED_EXTENSIONS)) + ".");
        }
    }

    /** The original filename without any folder part; refuses a missing name or one containing "..". */
    private static String baseName(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()) {
            throw UploadRejectedException.badRequest("The file has no name.");
        }
        if (originalFilename.contains("..")) {
            throw UploadRejectedException.badRequest("Invalid filename: path traversal not allowed.");
        }
        java.nio.file.Path name;
        try {
            name = Paths.get(originalFilename.replace('\\', '/')).getFileName();
        } catch (java.nio.file.InvalidPathException e) {
            throw UploadRejectedException.badRequest("Invalid filename.");
        }
        String baseName = name == null ? "" : name.toString().trim();
        if (baseName.isEmpty()) {
            throw UploadRejectedException.badRequest("The file has no name.");
        }
        return baseName;
    }

    @Override
    public String store(MultipartFile file, String username, String companyPrefix) {
        validate(file);
        // Stored name: "{company}_{random}_{original name}". The random part (96 bits) keeps two uploads
        // with the same name from overwriting each other and makes file URLs impossible to guess.
        String baseName = baseName(file);

        // Replace characters that commonly break filesystem paths on Windows/Linux while keeping letters/numbers.
        // This is a minimal safety sanitization; the filename is otherwise preserved.
        String safeFileName = baseName.replaceAll("[^\\p{L}\\p{N}._ \\-]", "_").replaceAll("_+", "_");
        if (safeFileName.isBlank()) {
            throw new StorageException("Failed to store file with invalid filename.");
        }
        byte[] token = new byte[12];
        random.nextBytes(token);
        safeFileName = java.util.HexFormat.of().formatHex(token) + "_" + safeFileName;
        if (companyPrefix != null && !companyPrefix.isBlank()) {
            // Files of all companies share one folder: the company prefix marks which company owns
            // the file (used when listing and deleting).
            String prefix = companyPrefix.replaceAll("[^A-Za-z0-9_\\-]", "_") + "_";
            safeFileName = prefix + safeFileName;
        }

        // Get file extension (for routing to image vs temporary)
        String strExt = getFileExtension(safeFileName);
        
        try {
            if (file.isEmpty()) {
                throw new StorageException("Failed to store empty file.");
            }
            
            // Determine if it's an image based on extension
            boolean isImage = isImageFile(strExt);
            Path targetPath = isImage ? imagePath : filePath;
            
            // Create directory if it doesn't exist
            Files.createDirectories(targetPath);
            
            Path destinationFile = targetPath.resolve(safeFileName)
                    .normalize().toAbsolutePath();
            
            // Security check
            if (!destinationFile.getParent().equals(targetPath.toAbsolutePath())) {
                throw new StorageException("Cannot store file outside current directory.");
            }
            
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING);
            }
            
            log.info("File saved successfully: {}", destinationFile);
            log.info("File saved to path: {}", destinationFile.toAbsolutePath());
            log.info("Filename: {}", safeFileName);
            
            return safeFileName; // stored name (company prefix + random part + sanitized original name)
        } catch (IOException e) {
            throw new StorageException("Failed to store file.", e);
        }
    }
    
    private boolean isImageFile(String extension) {
        if (extension == null || extension.isEmpty()) {
            return false;
        }
        String ext = extension.toLowerCase();
        return ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png") || 
               ext.equals("gif") || ext.equals("bmp") || ext.equals("webp") || 
               ext.equals("svg") || ext.equals("ico");
    }

    private final Map<String, Path> fileCache = new ConcurrentHashMap<>();
    @Override
    public Path load(String filename) {

        if (fileCache.containsKey(filename)) {
            return fileCache.get(filename);
        }

        // Try to find file in both locations
        Path fileInFilePath = filePath.resolve(filename);
        Path fileInImagePath = imagePath.resolve(filename);
        
        if (Files.exists(fileInFilePath)) {
            fileCache.put(filename, fileInFilePath);
            return fileInFilePath;
        }

        if (Files.exists(fileInImagePath)) {
            fileCache.put(filename, fileInImagePath);
            return fileInImagePath;
        }
        // Default to filePath if not found
        return filePath.resolve(filename);
    }

    @Override
    public Resource loadAsResource(String filename) {
        Path file = load(filename);
        Resource resource = new FileSystemResource(file.toFile());
        if (resource.exists() || resource.isReadable()) {
            return resource;
        } else {
            throw new StorageFileNotFoundException(
                    "Could not read file: " + filename);
        }
    }

    @Override
    public Resource loadAsResourceFromImage(String filename) {
        Path target = imagePath.resolve(filename).normalize().toAbsolutePath();
        Path imageAbs = imagePath.toAbsolutePath().normalize();
        if (!target.startsWith(imageAbs) || !Files.isRegularFile(target)) {
            throw new StorageFileNotFoundException("Image not found: " + filename);
        }
        Resource resource = new FileSystemResource(target.toFile());
        if (resource.exists() && resource.isReadable()) {
            return resource;
        }
        throw new StorageFileNotFoundException("Could not read file: " + filename);
    }

    @Override
    public Resource loadAsResourceFromTemporary(String filename) {
        Path target = filePath.resolve(filename).normalize().toAbsolutePath();
        Path fileAbs = filePath.toAbsolutePath().normalize();
        if (!target.startsWith(fileAbs) || !Files.isRegularFile(target)) {
            throw new StorageFileNotFoundException("File not found: " + filename);
        }
        Resource resource = new FileSystemResource(target.toFile());
        if (resource.exists() && resource.isReadable()) {
            return resource;
        }
        throw new StorageFileNotFoundException("Could not read file: " + filename);
    }

    @Override
    public Resource getByUrl(String urlOrPath) {
        if (urlOrPath == null || urlOrPath.isBlank()) {
            throw new StorageFileNotFoundException("URL or path is empty");
        }
        String normalized = urlOrPath.replace('\\', '/').trim();
        String filename = normalized.contains("/") ? normalized.substring(normalized.lastIndexOf('/') + 1) : normalized;
        if (filename.isBlank()) {
            throw new StorageFileNotFoundException("Could not extract filename from: " + urlOrPath);
        }
        // Resolve by path: storage/image/... or storage/temporary/...
        if (normalized.contains("/storage/image/") || normalized.contains("/image/")) {
            return loadAsResourceFromImage(filename);
        }
        if (normalized.contains("/storage/temporary/") || normalized.contains("/temporary/")) {
            return loadAsResourceFromTemporary(filename);
        }
        // Plain filename or unknown path: search both image and temporary
        return loadAsResource(filename);
    }

    @Override
    public void delete(String filename) {
        try {
            Path file = load(filename);
            if (Files.exists(file) && Files.isRegularFile(file)) {
                Files.delete(file);
                log.info("File deleted successfully: {}", file.toAbsolutePath());
            } else {
                throw new StorageFileNotFoundException("File not found: " + filename);
            }
        } catch (IOException e) {
            throw new StorageException("Failed to delete file: " + filename, e);
        }
    }

}

