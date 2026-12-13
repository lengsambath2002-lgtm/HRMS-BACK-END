package com.kosign.bizweb_lms.common.tenant;

import com.kosign.bizweb_lms.common.exception.AuthException;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The signed-in user's company. Every service that reads or changes company data limits itself
 * to {@link #id()}; IDs of companies coming from URLs or request bodies are never trusted.
 */
@Component
@RequiredArgsConstructor
public class CurrentCompany {

    private final UserService userService;
    private final UserRepository userRepository;

    /** Employee with this ID in the signed-in user's company, or "not found". */
    public User ownUser(Long userId) {
        return userRepository.findById(userId).filter(this::owns)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Employee not found."));
    }

    /** Employee with this login ID in the signed-in user's company, if any. */
    public java.util.Optional<User> ownUserByLoginId(String loginId) {
        return userRepository.findByLoginIdAndOrganization_Id(loginId, id());
    }

    /** All employees of the signed-in user's company. */
    public List<User> ownUsers() {
        return userRepository.findByOrganization_IdOrderByIdDesc(id());
    }

    public User user() {
        User user = userService.getLoggedInUser();
        if (user == null) throw new AuthException(HttpStatus.UNAUTHORIZED, "Sign in first.");
        return user;
    }

    public Organization organization() {
        Organization org = user().getOrganization();
        if (org == null) throw new AuthException(HttpStatus.FORBIDDEN, "Your account has no company.");
        return org;
    }

    public String id() {
        return organization().getId();
    }

    /** True when the user belongs to the signed-in user's company. */
    public boolean owns(User other) {
        return other != null && other.getOrganization() != null
                && Objects.equals(other.getOrganization().getId(), id());
    }

    /** Throws "not found" (not "forbidden", so other companies' IDs are not revealed) unless the user is ours. */
    public User requireOwn(User other) {
        if (!owns(other)) throw new AuthException(HttpStatus.NOT_FOUND, "Not found.");
        return other;
    }

    /** Throws unless every user belongs to the signed-in user's company. */
    public <T extends Collection<User>> T requireAllOwn(T users) {
        String org = id();
        for (User u : users) {
            if (u == null || u.getOrganization() == null || !org.equals(u.getOrganization().getId())) {
                throw new AuthException(HttpStatus.NOT_FOUND, "Not found.");
            }
        }
        return users;
    }

    /** Keeps only the users of the signed-in user's company. */
    public List<User> filterOwn(Collection<User> users) {
        String org = id();
        return users.stream()
                .filter(u -> u != null && u.getOrganization() != null && org.equals(u.getOrganization().getId()))
                .toList();
    }
}
