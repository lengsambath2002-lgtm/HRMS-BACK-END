package com.lsb.hrms.request.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.request.model.RequestForm;
import com.lsb.hrms.request.repository.RequestFormRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Request forms of the signed-in company. HR (settings.manage) creates and edits them; everyone sees the
 * active ones to fill in. A company has at most one attendance-correction form.
 */
@Service
@RequiredArgsConstructor
public class RequestFormService {

    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern ICON = Pattern.compile("^[a-z0-9-]{1,40}$");
    private static final TypeReference<List<Map<String, Object>>> FIELDS = new TypeReference<>() {
    };

    private final RequestFormRepository forms;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final ObjectMapper json;

    /** Active forms, for employees choosing what to send. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> active() {
        return forms.findByOrgIdOrderBySortOrderAscIdAsc(currentCompany.id()).stream()
                .filter(RequestForm::isActive).map(this::view).toList();
    }

    /** All forms (HR). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> all() {
        String org = roleService.requirePermission("settings.manage").getOrganization().getId();
        return forms.findByOrgIdOrderBySortOrderAscIdAsc(org).stream().map(this::view).toList();
    }

    @Transactional
    public Map<String, Object> save(Long id, Map<String, Object> body) {
        String org = roleService.requirePermission("settings.manage").getOrganization().getId();
        RequestForm f = id == null ? new RequestForm()
                : forms.findByIdAndOrgId(id, org).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Form not found."));
        if (id == null) {
            f.setOrgId(org);
            String kind = RequestForm.ATTENDANCE_CORRECTION.equals(body.get("kind")) ? RequestForm.ATTENDANCE_CORRECTION : RequestForm.CUSTOM;
            if (RequestForm.ATTENDANCE_CORRECTION.equals(kind) && forms.existsByOrgIdAndKind(org, kind))
                throw new AuthException(HttpStatus.CONFLICT, "Your company already has an attendance correction form.");
            f.setKind(kind);
            f.setSortOrder(forms.findByOrgIdOrderBySortOrderAscIdAsc(org).size());
        }
        String name = FormFields.str(body.get("name"));
        if (name == null || name.isBlank()) throw FormFields.bad("Give the form a name.");
        if (name.trim().length() > 120) throw FormFields.bad("The name may be at most 120 characters.");
        f.setName(name.trim());
        String desc = FormFields.str(body.get("description"));
        if (desc != null && desc.length() > 1000) throw FormFields.bad("The description may be at most 1000 characters.");
        f.setDescription(desc == null || desc.isBlank() ? null : desc.trim());
        String color = FormFields.str(body.get("color"));
        if (color != null && !color.isBlank() && !COLOR.matcher(color).matches()) throw FormFields.bad("Choose a colour like #4F46E5.");
        f.setColor(color == null || color.isBlank() ? null : color);
        String icon = FormFields.str(body.get("icon"));
        if (icon != null && !icon.isBlank() && !ICON.matcher(icon).matches()) throw FormFields.bad("Unknown icon.");
        f.setIcon(icon == null || icon.isBlank() ? null : icon);
        if (body.containsKey("active")) f.setActive(!Boolean.FALSE.equals(body.get("active")));
        if (body.containsKey("fields") || id == null) {
            try {
                f.setFieldsJson(json.writeValueAsString(FormFields.cleanFields(body.get("fields"), f.getKind())));
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw FormFields.bad("The fields could not be read.");
            }
        }
        return view(forms.save(f));
    }

    @Transactional
    public void delete(Long id) {
        String org = roleService.requirePermission("settings.manage").getOrganization().getId();
        RequestForm f = forms.findByIdAndOrgId(id, org).orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Form not found."));
        // requests already sent keep their own copy of the form
        forms.delete(f);
    }

    /** New order of the forms (ids, first first). */
    @Transactional
    public List<Map<String, Object>> reorder(List<Long> ids) {
        String org = roleService.requirePermission("settings.manage").getOrganization().getId();
        List<RequestForm> list = forms.findByOrgIdOrderBySortOrderAscIdAsc(org);
        Map<Long, Integer> pos = new HashMap<>();
        for (int i = 0; ids != null && i < ids.size(); i++) pos.putIfAbsent(ids.get(i), i);
        list.forEach(f -> f.setSortOrder(pos.getOrDefault(f.getId(), list.size() + f.getSortOrder())));
        forms.saveAll(list);
        return forms.findByOrgIdOrderBySortOrderAscIdAsc(org).stream().map(this::view).toList();
    }

    /** The form, own company only, for sending a request. */
    @Transactional(readOnly = true)
    public RequestForm own(Long id) {
        return forms.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Form not found."));
    }

    public List<Map<String, Object>> fields(String fieldsJson) {
        try {
            return json.readValue(fieldsJson, FIELDS);
        } catch (Exception e) {
            return List.of();
        }
    }

    Map<String, Object> view(RequestForm f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", f.getId());
        m.put("name", f.getName());
        m.put("description", f.getDescription());
        m.put("icon", f.getIcon());
        m.put("color", f.getColor());
        m.put("kind", f.getKind());
        m.put("active", f.isActive());
        m.put("sortOrder", f.getSortOrder());
        m.put("fields", fields(f.getFieldsJson()));
        m.put("updatedAt", f.getUpdatedAt());
        return m;
    }
}
