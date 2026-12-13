package com.kosign.bizweb_lms.auth.service;

import com.kosign.bizweb_lms.auth.model.UserPassword;
import com.kosign.bizweb_lms.auth.repository.UserPasswordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserPasswordService {
    private final UserPasswordRepository userPasswordRepository;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;

    public UserPassword createUserPassword(Long userId, String password) {
        String passwordHash = bCryptPasswordEncoder.encode(password);
        UserPassword userPassword = UserPassword.builder()
                .userId(userId)
                .passwordHash(passwordHash)
                .build();
        return userPasswordRepository.save(userPassword);
    }

    public UserPassword updateUserPassword(Long id, String newRawPassword) {
        return userPasswordRepository.findById(id)
                .map(userPassword -> {
                    String encodedPassword = bCryptPasswordEncoder.encode(newRawPassword);
                    userPassword.setPasswordHash(encodedPassword);
                    userPassword.setUpdatedAt(LocalDateTime.now());
                    return userPasswordRepository.save(userPassword);
                })
                .orElseThrow(() -> new RuntimeException("UserPassword not found with id: " + id));
    }

    public Optional<UserPassword> getLatestUserPasswordByUserId(Long userId) {
        return userPasswordRepository.findTopByUserIdOrderByCreatedAtDesc(userId);
    }

    public boolean validatePassword(Long userId, String rawPassword) {
        Optional<UserPassword> latestPassword = getLatestUserPasswordByUserId(userId);
        return latestPassword.map(userPassword ->
                bCryptPasswordEncoder.matches(rawPassword, userPassword.getPasswordHash())
        ).orElse(false);
    }
}
