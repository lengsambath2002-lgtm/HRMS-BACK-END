package com.lsb.hrms.common.storage;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * An upload refused before anything is stored: too large (413), or a missing/unsafe filename or a
 * file type that is not allowed (400). The message is safe to show to the user.
 */
@Getter
public class UploadRejectedException extends StorageException {

    private final HttpStatus status;

    public UploadRejectedException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static UploadRejectedException tooLarge(long maxBytes) {
        return new UploadRejectedException(HttpStatus.PAYLOAD_TOO_LARGE,
                "File is too large. The limit is " + megabytes(maxBytes) + " per file.");
    }

    public static UploadRejectedException requestTooLarge(long maxBytes) {
        return new UploadRejectedException(HttpStatus.PAYLOAD_TOO_LARGE,
                "Upload is too large. The limit is " + megabytes(maxBytes) + " per upload.");
    }

    public static UploadRejectedException badRequest(String message) {
        return new UploadRejectedException(HttpStatus.BAD_REQUEST, message);
    }

    static String megabytes(long bytes) {
        long mb = bytes / (1024 * 1024);
        return mb > 0 && bytes % (1024 * 1024) == 0 ? mb + " MB" : bytes + " bytes";
    }
}
