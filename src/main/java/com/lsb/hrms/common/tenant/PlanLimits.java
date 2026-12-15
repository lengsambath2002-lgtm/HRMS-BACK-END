package com.lsb.hrms.common.tenant;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.org.model.Organization;
import org.springframework.http.HttpStatus;

/** The company's plan limit on active employees, checked wherever an employee is added or turned back on. */
public final class PlanLimits {

    private PlanLimits() {}

    public static void assertRoomForOneMore(Organization company, UserRepository users) {
        if (company == null || company.getEmployeeLimit() == null) return;
        long active = users.countActiveByOrganization(company.getId());
        if (active + 1 > company.getEmployeeLimit()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Your plan allows up to " + company.getEmployeeLimit()
                    + " active employees, and the company has " + active
                    + ". Turn off someone who has left, or ask E-HRMS support to raise the limit.");
        }
    }
}
