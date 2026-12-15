package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.service.LocalAuthService;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** What GET /v1/company/branding returns, shared with the app-shell bootstrap. */
@Service
@RequiredArgsConstructor
public class BrandingService {

    private final CurrentCompany currentCompany;
    private final OrganizationRepository organizationRepository;

    /** Name, code, logo, icon, colour and sign-in settings of the signed-in user's company. */
    public Map<String, Object> current() {
        return view(company(currentCompany.id()));
    }

    public Organization company(String orgId) {
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
    }

    public static Map<String, Object> view(Organization o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("name", o.getName());
        m.put("code", o.getCode());
        m.put("logo", o.getLogo());
        m.put("icon", o.getIcon());
        m.put("brandColor", o.getBrandColor());
        m.put("defaultHourSetId", o.getDefaultHourSetId());
        m.put("googleDomains", LocalAuthService.splitDomains(o.getGoogleDomains()));
        return m;
    }
}
