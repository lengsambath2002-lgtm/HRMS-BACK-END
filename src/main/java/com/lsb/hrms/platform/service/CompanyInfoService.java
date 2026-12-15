package com.lsb.hrms.platform.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Settings > Company: the company's own information that HR keeps up to date (name, tax ID, contact details,
 * HR contact, seal) and its plan, read-only. Always the signed-in HR's own company; never an id from the request.
 */
@Service
@RequiredArgsConstructor
public class CompanyInfoService {

    static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    static final Pattern PHONE = Pattern.compile("^[0-9+()\\-\\s]{6,40}$");
    static final Pattern TAX_ID = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9\\-/ ]{2,39}$");
    static final Pattern IMAGE = Pattern.compile("^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$");
    static final int MAX_IMAGE_CHARS = 400_000;

    private final RoleService roleService;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final CurrentCompany currentCompany;

    @Transactional(readOnly = true)
    public Map<String, Object> get() {
        return view(myCompany());
    }

    @Transactional
    public Map<String, Object> update(Map<String, Object> body) {
        Organization o = myCompany();
        if (body.containsKey("name")) {
            String name = text(body, "name");
            if (name == null) throw bad("Enter the company name.");
            if (name.length() > 200) throw bad("The company name is too long (200 characters at most).");
            o.setName(name);
        }
        if (body.containsKey("taxId")) {
            String tax = text(body, "taxId"); // optional: empty clears it
            if (tax != null && !TAX_ID.matcher(tax).matches()) {
                throw bad("The tax ID can use letters, numbers, - and / (3 to 40 characters).");
            }
            if (tax != null && organizationRepository.existsByTaxIdIgnoreCaseAndIdNot(tax, o.getId())) {
                throw new AuthException(HttpStatus.CONFLICT, "Another company already uses this tax ID.");
            }
            o.setTaxId(tax == null ? null : tax.toUpperCase());
        }
        if (body.containsKey("phone")) o.setContactPhone(phone(text(body, "phone"), "company phone"));
        if (body.containsKey("email")) o.setContactEmail(email(text(body, "email"), "company email"));
        if (body.containsKey("address")) o.setAddress(max(text(body, "address"), 500, "address"));
        if (body.containsKey("hrContactName")) o.setHrContactName(max(text(body, "hrContactName"), 150, "HR contact name"));
        if (body.containsKey("hrContactTitle")) o.setHrContactTitle(max(text(body, "hrContactTitle"), 150, "HR contact title"));
        if (body.containsKey("hrContactPhone")) o.setHrContactPhone(phone(text(body, "hrContactPhone"), "HR contact phone"));
        if (body.containsKey("hrContactEmail")) o.setHrContactEmail(email(text(body, "hrContactEmail"), "HR contact email"));
        if (body.containsKey("seal")) {
            String seal = text(body, "seal");
            if (seal != null) {
                if (seal.length() > MAX_IMAGE_CHARS) throw bad("The seal is too big. Use an image under 300 KB.");
                if (!IMAGE.matcher(seal).matches()) throw bad("The seal must be a PNG, JPEG or WebP image.");
            }
            o.setSeal(seal);
        }
        organizationRepository.save(o);
        return view(o);
    }

    /** The HR contact of the signed-in user's company, for the "Contact HR" help (any employee). */
    @Transactional(readOnly = true)
    public Map<String, Object> hrContact() {
        Organization o = organizationRepository.findById(currentCompany.id())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("company", o.getName());
        m.put("name", o.getHrContactName());
        m.put("title", o.getHrContactTitle());
        m.put("phone", o.getHrContactPhone());
        m.put("email", o.getHrContactEmail());
        return m;
    }

    private Organization myCompany() {
        String orgId = roleService.requirePermission("settings.manage").getOrganization().getId();
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Company not found."));
    }

    private Map<String, Object> view(Organization o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("code", o.getCode());
        m.put("name", o.getName());
        m.put("taxId", o.getTaxId());
        m.put("phone", o.getContactPhone());
        m.put("email", o.getContactEmail());
        m.put("address", o.getAddress());
        m.put("hrContactName", o.getHrContactName());
        m.put("hrContactTitle", o.getHrContactTitle());
        m.put("hrContactPhone", o.getHrContactPhone());
        m.put("hrContactEmail", o.getHrContactEmail());
        m.put("seal", o.getSeal());
        // the plan is set by E-HRMS (platform admins); HR only sees it
        m.put("plan", o.getPlan());
        m.put("employeeLimit", o.getEmployeeLimit());
        m.put("trialEndsAt", o.getTrialEndsAt());
        m.put("activeEmployeeCount", userRepository.countActiveByOrganization(o.getId()));
        m.put("createdAt", o.getCreatedAt());
        return m;
    }

    private static String text(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String max(String v, int len, String what) {
        if (v != null && v.length() > len) throw bad("The " + what + " is too long (" + len + " characters at most).");
        return v;
    }

    private static String phone(String v, String what) {
        if (v != null && !PHONE.matcher(v).matches()) throw bad("The " + what + " is not a valid phone number.");
        return v;
    }

    private static String email(String v, String what) {
        if (v == null) return null;
        if (v.length() > 150 || !EMAIL.matcher(v).matches()) throw bad("The " + what + " is not a valid email address.");
        return v.toLowerCase();
    }

    private static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }
}
