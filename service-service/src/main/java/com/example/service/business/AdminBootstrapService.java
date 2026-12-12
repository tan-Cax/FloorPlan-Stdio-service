package com.example.service.business;

import com.example.service.domain.entity.User;
import com.example.service.domain.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AdminBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void ensureDefaultAdmin(String adminEmail, String adminPassword, String adminNickname) {
        if (users.countActiveAdmins() > 0) {
            return;
        }

        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();

        if (users.existsByEmail(email)) {
            User existing = users.findByEmail(email)
                    .orElseThrow(() -> new IllegalStateException("管理员账号不存在"));
            users.updateRole(existing.id(), "ADMIN", now);
            users.updateStatus(existing.id(), 1, now);
            log.info("Promoted existing user to ADMIN: {}", email);
            return;
        }

        users.insert(
                email,
                passwordEncoder.encode(adminPassword),
                adminNickname,
                now,
                "ADMIN"
        );
        log.warn("Created default admin: {}. Please change app.admin.password.", email);
    }
}
