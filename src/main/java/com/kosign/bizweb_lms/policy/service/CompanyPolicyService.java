package com.kosign.bizweb_lms.policy.service;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.policy.model.CompanyPolicy;
import com.kosign.bizweb_lms.policy.repository.CompanyPolicyRepository;
import com.kosign.bizweb_lms.employee.service.RoleService;
import com.kosign.bizweb_lms.common.tenant.CurrentCompany;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Company policies: HR (or a role with "policies.manage") writes, publishes and removes them; everyone in the
 * company reads the published ones. Drafts are visible only to those who can manage policies.
 */
@Service
@RequiredArgsConstructor
public class CompanyPolicyService {

    public static final String PERM = "policies.manage";
    private static final int MAX_CONTENT = 200_000;

    private final CompanyPolicyRepository policies;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    @Transactional(readOnly = true)
    public Map<String, Object> list() {
        boolean manage = roleService.has(PERM);
        List<Map<String, Object>> rows = policies.findByOrgIdOrderByCategoryAscTitleAsc(currentCompany.id()).stream()
                .filter(p -> manage || CompanyPolicy.PUBLISHED.equals(p.getStatus()))
                .map(this::row).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("canManage", manage);
        m.put("policies", rows);
        return m;
    }

    @Transactional
    public Map<String, Object> save(Long id, Map<String, Object> body) {
        User me = roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        CompanyPolicy p = id == null ? new CompanyPolicy() : own(id);
        String oldContent = p.getContent(), oldTitle = p.getTitle();
        boolean wasPublished = CompanyPolicy.PUBLISHED.equals(p.getStatus());

        String title = text(body, "title", 150);
        if (title.isEmpty()) throw bad("Give the policy a title.");
        String content = Optional.ofNullable(body.get("content")).map(Object::toString).orElse("");
        if (content.length() > MAX_CONTENT) throw bad("The policy is too long.");
        String status = String.valueOf(body.getOrDefault("status", CompanyPolicy.DRAFT)).toUpperCase(Locale.ROOT);
        if (!status.equals(CompanyPolicy.DRAFT) && !status.equals(CompanyPolicy.PUBLISHED)) throw bad("Status must be DRAFT or PUBLISHED.");
        if (status.equals(CompanyPolicy.PUBLISHED) && content.isBlank()) throw bad("Write the policy before publishing it.");
        LocalDate effective = null;
        Object eff = body.get("effectiveDate");
        if (eff != null && !eff.toString().isBlank()) {
            try {
                effective = LocalDate.parse(eff.toString());
            } catch (Exception e) {
                throw bad("Effective date must be YYYY-MM-DD.");
            }
        }

        p.setOrgId(orgId);
        p.setTitle(title);
        p.setCategory(blankToNull(text(body, "category", 60)));
        p.setSummary(blankToNull(text(body, "summary", 300)));
        p.setContent(content);
        p.setEffectiveDate(effective);
        p.setStatus(status);
        if (status.equals(CompanyPolicy.PUBLISHED)
                && (!wasPublished || !Objects.equals(oldContent, content) || !Objects.equals(oldTitle, title))) {
            p.setVersion(p.getVersion() + 1);
            p.setPublishedAt(LocalDateTime.now());
        }
        p.setUpdatedAt(LocalDateTime.now());
        p.setUpdatedBy(Optional.ofNullable(me.getFullName()).filter(s -> !s.isBlank()).orElse(me.getLoginId()));
        return row(policies.save(p));
    }

    @Transactional
    public void delete(Long id) {
        roleService.requirePermission(PERM);
        policies.delete(own(id));
    }

    private CompanyPolicy own(Long id) {
        return policies.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Policy not found."));
    }

    private Map<String, Object> row(CompanyPolicy p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("title", p.getTitle());
        m.put("category", p.getCategory());
        m.put("summary", p.getSummary());
        m.put("content", p.getContent());
        m.put("status", p.getStatus());
        m.put("effectiveDate", p.getEffectiveDate());
        m.put("version", p.getVersion());
        m.put("publishedAt", p.getPublishedAt());
        m.put("updatedAt", p.getUpdatedAt());
        m.put("updatedBy", p.getUpdatedBy());
        return m;
    }

    private static String text(Map<String, Object> body, String key, int max) {
        String v = body.get(key) == null ? "" : body.get(key).toString().trim();
        if (v.length() > max) throw bad("Keep the " + key + " under " + max + " characters.");
        return v;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
