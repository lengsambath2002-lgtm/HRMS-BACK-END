package com.kosign.bizweb_lms.service.storage;

import com.kosign.bizweb_lms.configuration.BuildConfig;
import lombok.extern.slf4j.Slf4j;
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

    public FileSystemStorageService() {
        // Use BuildConfig to get folder path based on environment mode
        // Images go to: BuildConfig.getFolderPath()/storage/image
        // Files go to: BuildConfig.getFolderPath()/temporary
        String folderPath = BuildConfig.getFolderPath();
        // Remove trailing slash if present
        String normalizedLocation = folderPath.endsWith("/") || folderPath.endsWith("\\") 
                ? folderPath.substring(0, folderPath.length() - 1) 
                : folderPath;
        Path basePath = Paths.get(normalizedLocation);
        this.filePath = basePath.resolve(BuildConfig.STORAGE).resolve(BuildConfig.TEMPORARY);
        this.imagePath = basePath.resolve(BuildConfig.STORAGE).resolve(BuildConfig.IMAGE);
        
        log.info("Storage paths initialized:");
        log.info("Storage location from BuildConfig: {}", normalizedLocation);
        log.info("File path: {}", this.filePath.toAbsolutePath());
        log.info("Image path: {}", this.imagePath.toAbsolutePath());
    }
    
    @Override
    public String store(MultipartFile file, String username) {
        return store(file, username, null);
    }

    @Override
    public String store(MultipartFile file, String username, String companyPrefix) {
        // Keep original filename (no generated rename). We only sanitize to prevent path traversal
        // and invalid filesystem characters.
        String originalFilename = Objects.requireNonNull(file.getOriginalFilename(), "Original filename is required");
        String baseName = Paths.get(originalFilename).getFileName().toString().trim();
        if (baseName.isEmpty()) {
            throw new StorageException("Failed to store file with empty filename.");
        }
        if (baseName.contains("..")) {
            throw new StorageException("Invalid filename: path traversal not allowed.");
        }

        // Replace characters that commonly break filesystem paths on Windows/Linux while keeping letters/numbers.
        // This is a minimal safety sanitization; the filename is otherwise preserved.
        String safeFileName = baseName.replaceAll("[^\\p{L}\\p{N}._ \\-]", "_").replaceAll("_+", "_");
        if (safeFileName.isBlank()) {
            throw new StorageException("Failed to store file with invalid filename.");
        }
        if (companyPrefix != null && !companyPrefix.isBlank()) {
            // Files of all companies share one folder: the company prefix keeps one company from
            // overwriting (or listing/deleting) another company's file with the same name.
            String prefix = companyPrefix.replaceAll("[^A-Za-z0-9_\\-]", "_") + "_";
            if (!safeFileName.startsWith(prefix)) {
                safeFileName = prefix + safeFileName;
            }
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
            
            return safeFileName; // Return the original filename (sanitized)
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

    @Override
    public Stream<Path> loadAll() {
        try {
            // Load files from both filePath and imagePath
            Stream<Path> fileStream = Files.exists(filePath) ? 
                Files.walk(filePath, 1)
                    .filter(path -> !path.equals(filePath) && Files.isRegularFile(path))
                    .map(filePath::relativize) : Stream.empty();
            
            Stream<Path> imageStream = Files.exists(imagePath) ? 
                Files.walk(imagePath, 1)
                    .filter(path -> !path.equals(imagePath) && Files.isRegularFile(path))
                    .map(imagePath::relativize) : Stream.empty();
            
            return Stream.concat(fileStream, imageStream);
        } catch (IOException e) {
            throw new StorageException("Failed to read stored files", e);
        }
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

