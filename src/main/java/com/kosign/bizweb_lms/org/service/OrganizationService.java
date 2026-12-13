package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.org.dto.OrganizationDTO;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import org.springframework.stereotype.Service;

@Service
public class OrganizationService {

    /** The signed-in user's company (the ID in the URL is ignored so one company cannot read another). */
    public Organization myOrganization() {
        User user = userService.getLoggedInUser();
        if (user == null || user.getOrganization() == null) throw new RuntimeException("Your account has no company");
        return user.getOrganization();
    }


    private final UserService userService;
    private final OrganizationRepository organizationRepository;

    public OrganizationService(UserService userService, OrganizationRepository organizationRepository) {
        this.userService = userService;
        this.organizationRepository = organizationRepository;
    }

    public Organization updateOrganization(OrganizationDTO organizationDTO, String id) {
        User user = userService.getLoggedInUser();
        try {
            if (user.getRoles().contains(Role.HR_ADMIN)) {
                // Find the existing organization by ID
                // Always the HR admin's own company, whatever ID the URL carries.
                Organization organization = user.getOrganization();
                if (organization == null) throw new RuntimeException("Your account has no company");

                // Update values from DTO
                organization.setLat(organizationDTO.getLat());
                organization.setLng(organizationDTO.getLng());
                organization.setRange(organizationDTO.getRange());

                // Save updated organization
                organizationRepository.save(organization);

                return organization;
            } else {
                throw new RuntimeException("You are not authorized to update organization");
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Failed to update organization: " + e.getMessage());
        }
    }

}
