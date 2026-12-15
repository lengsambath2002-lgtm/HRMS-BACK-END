package com.lsb.hrms.platform.service;

import com.lsb.hrms.auth.service.AuthCurrentUser;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.platform.model.PlatformActivity;
import com.lsb.hrms.platform.repository.PlatformActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * The record of what platform admins did to companies. Written in the same transaction as the
 * change itself, so an action and its record are saved together or not at all.
 */
@Service
@RequiredArgsConstructor
public class PlatformActivityService {

    private final PlatformActivityRepository repository;
    private final AuthCurrentUser authCurrentUser;
    private final OrganizationRepository organizationRepository;

    public void record(String orgId, String action, String targetUserId, String reason, String detail) {
        PlatformActivity a = new PlatformActivity();
        a.setOrgId(orgId);
        a.setAction(action);
        authCurrentUser.currentAccount().ifPresent(me -> {
            a.setActorUserId(me.getUserId());
            a.setActorOrgId(me.getOrgId());
            a.setActorName(me.getFullName());
        });
        a.setTargetUserId(targetUserId);
        a.setReason(cut(reason, 1000));
        a.setDetail(cut(detail, 2000));
        repository.save(a);
    }

    /** Latest actions on one company, or on every company when orgId is blank (platform admins only). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String orgId, int limit) {
        if (!authCurrentUser.isPlatformAdmin()) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Only platform admins can do this.");
        }
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, 500)));
        List<PlatformActivity> rows = orgId == null || orgId.isBlank()
                ? repository.findAllByOrderByCreatedAtDescIdDesc(page)
                : repository.findByOrgIdOrderByCreatedAtDescIdDesc(orgId.trim(), page);
        Map<String, String> names = new HashMap<>();
        List<Map<String, Object>> out = new ArrayList<>();
        for (PlatformActivity a : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("orgId", a.getOrgId());
            m.put("companyName", names.computeIfAbsent(a.getOrgId(), id ->
                    organizationRepository.findById(id).map(Organization::getName).orElse(id)));
            m.put("action", a.getAction());
            m.put("actorUserId", a.getActorUserId());
            m.put("actorName", a.getActorName());
            m.put("targetUserId", a.getTargetUserId());
            m.put("reason", a.getReason());
            m.put("detail", a.getDetail());
            m.put("createdAt", a.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    private static String cut(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
