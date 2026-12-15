package com.lsb.hrms.platform.controller;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.employee.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

/** The signed-in company's logo and colour, shown in the app header. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Company branding")
public class BrandingController {

    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern DOMAIN = Pattern.compile("^(?=.{3,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$");
    private static final Pattern LOGO = Pattern.compile("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$");
    /** About 300 KB of image. */
    private static final int MAX_LOGO_CHARS = 400_000;

    private final OrganizationRepository organizationRepository;
    private final RoleService roleService;
    private final com.lsb.hrms.common.tenant.CompanySettings companySettings;
    private final com.lsb.hrms.platform.service.BrandingService brandingService;
    private final com.lsb.hrms.platform.service.CompanyInfoService companyInfoService;

    @GetMapping("/v1/company/info")
    @Operation(summary = "My company's information, HR contact, seal and plan (needs settings.manage)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> info() {
        return ok("OK", companyInfoService.get());
    }

    @PutMapping("/v1/company/info")
    @Operation(summary = "Update name, taxId, phone, email, address, hrContactName/Title/Phone/Email, seal (data URL or empty); needs settings.manage")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateInfo(@RequestBody Map<String, Object> body) {
        return ok("Company information saved.", companyInfoService.update(body));
    }

    @GetMapping("/v1/company/hr-contact")
    @Operation(summary = "The HR contact of my company (any signed-in employee)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> hrContact() {
        return ok("OK", companyInfoService.hrContact());
    }

    @GetMapping("/v1/company/branding")
    @Operation(summary = "Name, code, logo and colour of my company (any signed-in employee)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get() {
        return ok("OK", brandingService.current());
    }

    @PutMapping("/v1/company/branding")
    @Transactional
    @Operation(summary = "Set logo and/or icon (data URL, or empty to remove), brandColor (#RRGGBB) and/or googleDomains "
            + "(email domains allowed for Sign in with Google; empty = any); needs settings.manage")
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
        if (body.containsKey("icon")) {
            String icon = body.get("icon") == null ? "" : body.get("icon").toString().trim();
            if (icon.isEmpty()) {
                o.setIcon(null);
            } else {
                if (icon.length() > MAX_LOGO_CHARS) throw bad("The icon is too big. Use an image under 300 KB.");
                if (!LOGO.matcher(icon).matches()) throw bad("The icon must be a PNG, JPEG or WebP image.");
                o.setIcon(icon);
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
        if (body.containsKey("googleDomains")) {
            Object raw = body.get("googleDomains");
            String joined = raw instanceof java.util.Collection<?> c
                    ? String.join(",", c.stream().map(String::valueOf).toList())
                    : raw == null ? "" : raw.toString();
            java.util.List<String> domains = com.lsb.hrms.auth.service.LocalAuthService.splitDomains(joined);
            for (String d : domains) {
                if (!DOMAIN.matcher(d).matches()) throw bad("\"" + d + "\" is not a valid email domain (e.g. acme.com).");
            }
            if (String.join(",", domains).length() > 500) throw bad("Too many domains.");
            o.setGoogleDomains(domains.isEmpty() ? null : String.join(",", domains));
        }
        if (body.containsKey("defaultHourSetId")) {
            Object raw = body.get("defaultHourSetId");
            if (raw == null || raw.toString().isBlank()) {
                o.setDefaultHourSetId(null);
            } else {
                Long id;
                try { id = Long.valueOf(raw.toString().trim()); } catch (NumberFormatException e) { throw bad("Choose a work schedule."); }
                if (companySettings.ownHourSet(orgId, id) == null) throw bad("That work schedule is not one of your company's.");
                o.setDefaultHourSetId(id);
            }
        }
        organizationRepository.save(o);
        return ok("Settings saved.", view(o));
    }

    private Organization company(String orgId) {
        return brandingService.company(orgId);
    }

    private static Map<String, Object> view(Organization o) {
        return com.lsb.hrms.platform.service.BrandingService.view(o);
    }

    private static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(String message, T payload) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), message, payload, LocalDateTime.now()));
    }
}
