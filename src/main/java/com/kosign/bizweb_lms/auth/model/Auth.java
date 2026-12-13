package com.kosign.bizweb_lms.auth.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.kosign.bizweb_lms.employee.model.Role;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;

@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class Auth implements UserDetails {

    @Id
    private String id;
    private String otpCode;
    private String PRFL_PHTG;
    private String userId;
    private String DVSN_NM;
    private String JBCL_NM;
    private String CLPH_NO;
    private String EML;
    private String FLNM;
    private String DVSN_CD;
    private String APP_ID;
    private String USE_YN;
    private String cre_pass;
    private String USE_INTT_ID;
    private String CLPH_NTNL_CD;
    private boolean enabled;
    private Role role;
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return null;
    }

    @Override
    public String getPassword() {
        return otpCode;
    }

    @Override
    public String getUsername() {
        return userId;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}

