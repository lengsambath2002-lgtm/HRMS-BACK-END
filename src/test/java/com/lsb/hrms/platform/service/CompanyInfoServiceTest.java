package com.lsb.hrms.platform.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.org.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Settings > Company: HR edits only its own company, with checked values. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompanyInfoServiceTest {

    @Mock RoleService roleService;
    @Mock OrganizationRepository organizationRepository;
    @Mock UserRepository userRepository;
    @Mock CurrentCompany currentCompany;

    @InjectMocks CompanyInfoService service;

    private Organization mine;

    @BeforeEach
    void setUp() {
        mine = new Organization();
        mine.setId("ORG_A");
        mine.setName("Acme");
        User hr = new User();
        hr.setOrganization(mine);
        when(roleService.requirePermission("settings.manage")).thenReturn(hr);
        when(organizationRepository.findById("ORG_A")).thenReturn(Optional.of(mine));
    }

    private static Map<String, Object> body(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @Test
    void savesOwnCompanyEvenIfAnotherIdIsSent() {
        Map<String, Object> v = service.update(body("id", "ORG_OTHER", "name", " Acme Co. ", "taxId", "k001-123",
                "email", "Office@Acme.com", "hrContactName", "Dara", "hrContactPhone", "+855 12 345 678"));
        verify(organizationRepository).save(mine);
        verify(organizationRepository, never()).findById("ORG_OTHER");
        assertThat(v).containsEntry("id", "ORG_A").containsEntry("name", "Acme Co.")
                .containsEntry("taxId", "K001-123").containsEntry("email", "office@acme.com")
                .containsEntry("hrContactName", "Dara");
    }

    @Test
    void refusesBadOrTakenValues() {
        assertThatThrownBy(() -> service.update(body("name", "  "))).hasMessageContaining("company name");
        assertThatThrownBy(() -> service.update(body("email", "nope"))).hasMessageContaining("valid email");
        assertThatThrownBy(() -> service.update(body("hrContactPhone", "call me"))).hasMessageContaining("valid phone");
        assertThatThrownBy(() -> service.update(body("seal", "http://x/seal.png"))).hasMessageContaining("PNG, JPEG or WebP");
        when(organizationRepository.existsByTaxIdIgnoreCaseAndIdNot("111-11-11111", "ORG_A")).thenReturn(true);
        assertThatThrownBy(() -> service.update(body("taxId", "111-11-11111")))
                .isInstanceOf(AuthException.class).hasMessageContaining("already uses");
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void emptyOptionalFieldsAreCleared() {
        mine.setContactPhone("012 345 678");
        mine.setSeal("data:image/png;base64,AAAA");
        mine.setTaxId("K001");
        service.update(body("phone", "", "seal", "", "taxId", " "));
        assertThat(mine.getTaxId()).isNull(); // tax ID is optional
        assertThat(mine.getContactPhone()).isNull();
        assertThat(mine.getSeal()).isNull();
    }

    @Test
    void needsSettingsPermission() {
        when(roleService.requirePermission("settings.manage"))
                .thenThrow(new AuthException(org.springframework.http.HttpStatus.FORBIDDEN, "No access."));
        assertThatThrownBy(() -> service.get()).isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> service.update(body("name", "X"))).isInstanceOf(AuthException.class);
    }
}
