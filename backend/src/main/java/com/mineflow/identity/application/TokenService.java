package com.mineflow.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mineflow.common.config.MineflowProperties;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Hashing;
import com.mineflow.identity.domain.RefreshToken;
import com.mineflow.identity.domain.Role;
import com.mineflow.identity.domain.User;
import com.mineflow.identity.infrastructure.RefreshTokenRepository;
import com.mineflow.tenant.application.TenantDirectory.TenantSummary;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues short-lived JWT access tokens scoped to one organisation, plus rotating opaque refresh tokens.
 */
@Service
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final MineflowProperties properties;

    public TokenService(JwtEncoder jwtEncoder, RefreshTokenRepository refreshTokens, MineflowProperties properties) {
        this.jwtEncoder = jwtEncoder;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
    }

    public record AuthTokens(String accessToken, String refreshToken, String tokenType, long expiresIn,
                             UUID tenantId, List<String> roles) {
    }

    public AuthTokens issue(User user, TenantSummary tenant, Set<Role> roles) {
        Instant now = Instant.now();
        List<String> roleNames = roles.stream().map(Enum::name).sorted().toList();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.security().jwtIssuer())
                .issuedAt(now)
                .expiresAt(now.plus(properties.security().accessTokenTtl()))
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .claim(SecurityUtils.CLAIM_TENANT, tenant.id().toString())
                .claim(SecurityUtils.CLAIM_ORG_TYPE, tenant.organisationType().name())
                .claim(SecurityUtils.CLAIM_EMAIL, user.getEmail())
                .claim(SecurityUtils.CLAIM_ROLES, roleNames)
                .build();
        String accessToken = jwtEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        String refreshToken = Hashing.randomToken(32);
        refreshTokens.save(new RefreshToken(user.getId(), tenant.id(), Hashing.sha256Hex(refreshToken),
                now.plus(properties.security().refreshTokenTtl())));

        return new AuthTokens(accessToken, refreshToken, "Bearer",
                properties.security().accessTokenTtl().toSeconds(), tenant.id(), roleNames);
    }
}
