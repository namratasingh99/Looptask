package com.looptask.bootstrap;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.auth.validation.StrongPasswordValidator;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Map;

/**
 * Idempotent startup bootstrapper that provisions the initial SUPER_ADMIN account
 * strictly from environment variables when no Super Admin exists yet.
 */
@Component
public class SuperAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;
    private final StrongPasswordValidator passwordValidator = new StrongPasswordValidator();

    private final String superAdminEmail;
    private final String superAdminPassword;

    public SuperAdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            TransactionTemplate transactionTemplate,
            @Value("${looptask.bootstrap.super-admin-email:}") String superAdminEmail,
            @Value("${looptask.bootstrap.super-admin-password:}") String superAdminPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
        this.superAdminEmail = superAdminEmail;
        this.superAdminPassword = superAdminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Commit the newly created SUPER_ADMIN row before calling AuditService (REQUIRES_NEW)
        // so fk_audit_logs_actor does not block on an uncommitted insert lock in MySQL.
        User saved = transactionTemplate.execute(status -> createSuperAdminIfNeeded());
        if (saved == null) {
            return;
        }

        auditService.record(
                saved.getId(),
                Role.SUPER_ADMIN.name(),
                AuditAction.SUPER_ADMIN_BOOTSTRAPPED,
                "USER",
                saved.getId(),
                null,
                "127.0.0.1",
                Map.of("email", saved.getEmail())
        );
        log.info("Initial SUPER_ADMIN account provisioned with id={}", saved.getId());
    }

    private User createSuperAdminIfNeeded() {
        if (userRepository.existsByRole(Role.SUPER_ADMIN)) {
            return null;
        }

        if (!StringUtils.hasText(superAdminEmail) || !StringUtils.hasText(superAdminPassword)) {
            log.info("Super Admin bootstrap skipped (LOOPTASK_SUPER_ADMIN_EMAIL / LOOPTASK_SUPER_ADMIN_PASSWORD not set).");
            return null;
        }

        String normalizedEmail = superAdminEmail.trim().toLowerCase(Locale.ROOT);
        if (!passwordValidator.isValid(superAdminPassword, null)) {
            throw new IllegalStateException(
                    "LOOPTASK_SUPER_ADMIN_PASSWORD does not meet LoopTask strong password requirements."
            );
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException(
                    "Cannot bootstrap SUPER_ADMIN: email is already registered under another account."
            );
        }

        User superAdmin = new User(
                normalizedEmail,
                passwordEncoder.encode(superAdminPassword),
                Role.SUPER_ADMIN,
                null
        );
        superAdmin.markEmailVerified();
        return userRepository.save(superAdmin);
    }
}
