package com.kosign.bizweb_lms.initializer;

import com.kosign.bizweb_lms.model.Organization;
import com.kosign.bizweb_lms.repository.OrganizationRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;



//@Component("OrganizationInitializer")
@RequiredArgsConstructor
public class OrganizationInitializer {

    private final OrganizationRepository organizationRepository;

    @PostConstruct
    public void init() {
        Organization org = new Organization();
        org.setId("UTLZ_590");
        org.setName("KOSIGN");
        organizationRepository.save(org);
    }
}
