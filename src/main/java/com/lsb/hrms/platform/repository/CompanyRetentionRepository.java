package com.lsb.hrms.platform.repository;

import com.lsb.hrms.employee.model.User;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Anonymising the personal data of a closed company after its retention period (CompanyDataRetention). */
public interface CompanyRetentionRepository extends Repository<User, Long> {

    @Modifying
    @Query("""
            update Leave l set l.reason = null, l.file = null
            where l.user.id in (select u.id from User u where u.organization.id = :o)""")
    int clearLeaveTexts(@Param("o") String orgId);

    @Modifying
    @Query("""
            update User u set
            u.fullName = concat('Former employee ', cast(u.id as string)),
            u.name = null, u.khmerName = null, u.koreanName = null,
            u.loginId = concat('deleted-u', cast(u.id as string)),
            u.email = null, u.phone = null, u.profilePhoto = null, u.dateOfBirth = null,
            u.address = null, u.emergencyContactName = null, u.emergencyContactPhone = null,
            u.remark = null, u.activeStatus = 'N'
            where u.organization.id = :o""")
    int anonymisePeople(@Param("o") String orgId);

    @Modifying
    @Query("""
            update AuthAccount a set
            a.userId = concat('deleted-a', cast(a.id as string)),
            a.email = null, a.fullName = null, a.phone = null, a.phoneCountryCode = null,
            a.profilePhoto = null, a.empNo = null, a.passwordHash = null,
            a.totpSecret = null, a.totpPendingSecret = null, a.totpLastStep = null,
            a.enabled = false, a.locked = true, a.platformAdmin = false,
            a.requestStatus = :removed
            where a.orgId = :o""")
    int anonymiseAccounts(@Param("o") String orgId, @Param("removed") String removedStatus);
}
