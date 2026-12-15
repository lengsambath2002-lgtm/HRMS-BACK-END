package com.lsb.hrms.common.storage;

import com.lsb.hrms.common.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileSystemStorageServiceTest {

    @TempDir Path root;
    FileSystemStorageService storage;

    @BeforeEach
    void setUp() {
        storage = new FileSystemStorageService(new AppProperties("http://x/", "http://y/", root.toString()), 16);
    }

    private static MockMultipartFile file(String name, int bytes) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[bytes]);
    }

    private long storedFiles() throws IOException {
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    private static HttpStatus statusOf(Throwable e) {
        return ((UploadRejectedException) e).getStatus();
    }

    @Test
    void tooLargeIsRefusedWith413AndNothingIsWritten() throws IOException {
        assertThatThrownBy(() -> storage.store(file("big.pdf", 17), "u", "ORG"))
                .isInstanceOf(UploadRejectedException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
        assertThat(storedFiles()).isZero();
    }

    @Test
    void disallowedExtensionIsRefusedWith400AndNothingIsWritten() throws IOException {
        for (String name : new String[]{"run.exe", "page.html", "script.js", "noextension"}) {
            assertThatThrownBy(() -> storage.store(file(name, 4), "u", "ORG"))
                    .isInstanceOf(UploadRejectedException.class)
                    .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThat(storedFiles()).isZero();
    }

    @Test
    void unsafeOrMissingNamesAreRefused() {
        assertThatThrownBy(() -> storage.validate(file("../x.png", 4))).isInstanceOf(UploadRejectedException.class);
        assertThatThrownBy(() -> storage.validate(file("", 4))).isInstanceOf(UploadRejectedException.class);
        assertThatThrownBy(() -> storage.validate(file("empty.png", 0))).isInstanceOf(UploadRejectedException.class);
    }

    @Test
    void allowedTypesAreStoredWithTheCompanyPrefix() throws IOException {
        String logo = storage.store(file("Logo.SVG", 8), "u", "ORG");
        String sheet = storage.store(file("leave.xlsx", 8), "u", "ORG");

        assertThat(logo).startsWith("ORG_").endsWith("_Logo.SVG");
        assertThat(sheet).startsWith("ORG_").endsWith("_leave.xlsx");
        assertThat(storedFiles()).isEqualTo(2);
    }
}
