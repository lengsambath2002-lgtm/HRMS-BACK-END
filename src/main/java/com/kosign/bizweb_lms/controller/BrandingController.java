package com.kosign.bizweb_lms.controller;

import com.kosign.bizweb_lms.exception.AuthException;
import com.kosign.bizweb_lms.model.Organization;
import com.kosign.bizweb_lms.repository.OrganizationRepository;
import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.role.RoleService;
import com.kosign.bizweb_lms.tenant.CurrentCompany;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** The signed-in company's logo and colour, shown in the app header. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Company branding")
public class BrandingController {

    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern LOGO = Pattern.compile("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$");
    /** About 300 KB of image. */
    private static final int MAX_LOGO_CHARS = 400_000;

    private final CurrentCompany currentCompany;
    private final OrganizationRepository organizationRepository;
    private final RoleService roleService;

    @GetMapping("/v1/company/branding")
    @Operation(summary = "Name, code, logo and colour of my company (any signed-in employee)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get() {
        return ok("OK", view(company(currentCompany.id())));
    }

    @PutMapping("/v1/company/branding")
    @Transactional
    @Operation(summary = "Set logo (data URL, or empty to remove) and/or brandColor (#RRGGBB); needs settings.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> update(@RequestBody Map<String, Object> body) {
        String orgId = roleService.requirePermission("settings.manage").getOrganization().getId();
        Organization o = company(orgId);
        if (body.containsKey("logo")) {
            String logo = body.get("logo") == null ? "" : body.get("logo").toString().trim();
            if (logo.isEmpty()) {
                o.setLogo(null);
            } else {
                if (logo.length() > MAX_LOGO_CHARS) throw bad("The logo is too big. Use an image under 300 KB.");
                if (!LOGO.matcher(logo).matches()) throw bad("The logo must be a PNG, JPEG or WebP image.");
                o.setLogo(logo);
            }
        }
        if (body.containsKey("brandColor")) {
            String c = body.get("brandColor") == null ? "" : body.get("brandColor").toString().trim();
            if (c.isEmpty()) {
                o.setBrandColor(null);
            } else {
                if (!COLOR.matcher(c).matches()) throw bad("Colour must look like #596AF4.");
                o.setBrandColor(c.toUpperCase());
            }
        }
        organizationRepository.save(o);
        return ok("Branding saved.", view(o));
    }

    private Organization company(String orgId) {
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
    }

    private static Map<String, Object> view(Organization o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("name", o.getName());
        m.put("code", o.getCode());
        m.put("logo", o.getLogo());
        m.put("brandColor", o.getBrandColor());
        return m;
    }

    private static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
