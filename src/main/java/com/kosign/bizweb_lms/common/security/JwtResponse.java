package com.kosign.bizweb_lms.common.security;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
class JwtResponse implements Serializable {
    private final LocalDateTime dateTime;
    private final String USER_NM;
    private final String ACES_TK;
}
