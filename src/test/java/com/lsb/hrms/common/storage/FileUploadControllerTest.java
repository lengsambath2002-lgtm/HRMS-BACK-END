package com.lsb.hrms.common.storage;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.org.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FileUploadControllerTest {

    @Mock StorageService storageService;
    @Mock UserService userService;
    @Mock CurrentCompany currentCompany;
    @Mock OrganizationRepository organizationRepository;
    @InjectMocks FileUploadController controller;

    private static MockMultipartFile f(String name, String body) {
        return new MockMultipartFile("files", name, "text/plain", body.getBytes());
    }

    @Test
    void oneFileKeepsTheOldSingleObjectShape() {
        when(currentCompany.id()).thenReturn("ORG");
        when(storageService.store(any(), anyString(), eq("ORG"))).thenReturn("ORG_a.txt");

        ApiResponse<Object> body = controller.handleFileUpload(f("a.txt", "x"), null).getBody();

        assertThat(body.getPayload()).isEqualTo(Map.of("filename", "ORG_a.txt"));
    }

    @Test
    void severalFilesGiveAnArrayInOrder() {
        when(currentCompany.id()).thenReturn("ORG");
        when(storageService.store(any(), anyString(), eq("ORG"))).thenReturn("ORG_a.txt", "ORG_b.txt");

        ApiResponse<Object> body = controller.handleFileUpload(null, List.of(f("a.txt", "x"), f("b.txt", "y"))).getBody();

        assertThat(body.getPayload()).isEqualTo(List.of(Map.of("filename", "ORG_a.txt"), Map.of("filename", "ORG_b.txt")));
    }

    @Test
    void storesNothingWhenOneOfTheFilesIsEmpty() {
        List<MultipartFile> files = List.of(f("a.txt", "x"), f("empty.txt", ""));

        assertThatThrownBy(() -> controller.handleFileUpload(null, files)).isInstanceOf(IllegalArgumentException.class);
        verify(storageService, never()).store(any(), any(), any());
    }

    @Test
    void storesNothingWhenOneFileFailsValidation() {
        MockMultipartFile ok = f("a.pdf", "x");
        MockMultipartFile bad = f("evil.exe", "y");
        lenient().doThrow(UploadRejectedException.badRequest("This file type is not allowed.")).when(storageService).validate(bad);

        assertThatThrownBy(() -> controller.handleFileUpload(null, List.of(ok, bad)))
                .isInstanceOf(UploadRejectedException.class)
                .extracting(e -> ((UploadRejectedException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(storageService).validate(ok);
        verify(storageService, never()).store(any(), any(), any());
    }

    @Test
    void refusesAnUploadOverTheTotalLimitWith413BeforeStoring() {
        ReflectionTestUtils.setField(controller, "maxRequestBytes", 5L);

        assertThatThrownBy(() -> controller.handleFileUpload(f("a.txt", "abc"), List.of(f("b.txt", "def"))))
                .isInstanceOf(UploadRejectedException.class)
                .extracting(e -> ((UploadRejectedException) e).getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        verify(storageService, never()).validate(any());
        verify(storageService, never()).store(any(), any(), any());
    }

    @Test
    void svgIsServedAsADownloadWithASandboxCsp() {
        when(storageService.loadAsResourceFromImage("ORG_logo.svg")).thenReturn(new ByteArrayResource("<svg/>".getBytes()));

        HttpHeaders h = controller.serveFile("ORG_logo.svg").getHeaders();

        assertThat(h.getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("image/svg+xml");
        assertThat(h.getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(h.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(h.getFirst("Content-Security-Policy")).isEqualTo("default-src 'none'; style-src 'unsafe-inline'; sandbox");
    }

    @Test
    void rasterImagesStayInlineAndUnknownTypesGetTheCsp() {
        when(storageService.loadAsResourceFromImage("ORG_p.png")).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(storageService.loadAsResourceFromTemporary("ORG_page.html")).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(storageService.loadAsResourceFromTemporary("ORG_doc.pdf")).thenReturn(new ByteArrayResource(new byte[]{1}));

        HttpHeaders png = controller.serveFile("ORG_p.png").getHeaders();
        assertThat(png.getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline");
        assertThat(png.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(png.containsKey("Content-Security-Policy")).isFalse();

        HttpHeaders html = controller.serveFile("ORG_page.html").getHeaders();
        assertThat(html.getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("application/octet-stream");
        assertThat(html.getFirst(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(html.getFirst("Content-Security-Policy")).contains("sandbox");

        HttpHeaders pdf = controller.serveFile("ORG_doc.pdf").getHeaders();
        assertThat(pdf.getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(pdf.containsKey("Content-Security-Policy")).isFalse();
    }

    @Test
    void refusesACallWithoutFiles() {
        assertThatThrownBy(() -> controller.handleFileUpload(null, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
