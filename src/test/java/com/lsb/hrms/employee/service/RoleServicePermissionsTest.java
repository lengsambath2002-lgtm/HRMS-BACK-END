package com.lsb.hrms.employee.service;

import com.lsb.hrms.common.exception.AuthException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleServicePermissionsTest {

    @Test
    void aLegacyPermissionIsDroppedSoAnOldRoleCanStillBeSaved() {
        assertThat(RoleService.permissionsToSave(List.of("leave.manage", "devices.manage")))
                .containsExactly("leave.manage");
    }

    @Test
    void anyOtherUnknownPermissionIsStillA400() {
        assertThatThrownBy(() -> RoleService.permissionsToSave(List.of("leave.manage", "payroll.godmode")))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("Unknown permission: payroll.godmode")
                .satisfies(e -> assertThat(((AuthException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
