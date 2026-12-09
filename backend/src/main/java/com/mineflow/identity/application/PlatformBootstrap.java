package com.mineflow.identity.application;

import com.mineflow.common.config.MineflowProperties;
import com.mineflow.identity.domain.Membership;
import com.mineflow.identity.domain.Role;
import com.mineflow.identity.domain.User;
import com.mineflow.identity.infrastructure.MembershipRepository;
import com.mineflow.identity.infrastructure.UserRepository;
import com.mineflow.tenant.application.TenantDirectory;
import com.mineflow.tenant.application.TenantDirectory.TenantSummary;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the platform organisation and first platform administrator from configuration
 * (MINEFLOW_BOOTSTRAP_ADMIN_EMAIL / MINEFLOW_BOOTSTRAP_ADMIN_PASSWORD) if they do not exist yet.
 */
@Component
public class PlatformBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformBootstrap.class);

    private final MineflowProperties properties;
    private final TenantDirectory tenantDirectory;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final PasswordEncoder passwordEncoder;

    public PlatformBootstrap(MineflowProperties properties, TenantDirectory tenantDirectory, UserRepository users,
                             MembershipRepository memberships, PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.tenantDirectory = tenantDirectory;
        this.users = users;
        this.memberships = memberships;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = User.normaliseEmail(properties.bootstrap().adminEmail());
        String password = properties.bootstrap().adminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.info("No bootstrap platform administrator configured");
            return;
        }
        if (users.existsByEmail(email)) {
            return;
        }
        if (password.length() < PasswordPolicy.MIN_LENGTH) {
            log.warn("Bootstrap administrator password is too short; administrator not created");
            return;
        }
        TenantSummary platform = tenantDirectory.ensurePlatformTenant();
        User admin = users.save(new User(email, passwordEncoder.encode(password), "Platform", "Administrator"));
        memberships.save(new Membership(platform.id(), admin.getId(), Role.PLATFORM_ADMIN));
        log.info("Created bootstrap platform administrator {}", email);
    }
}
