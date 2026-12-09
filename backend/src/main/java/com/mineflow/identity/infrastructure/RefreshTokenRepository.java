package com.mineflow.identity.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.identity.domain.RefreshToken;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update RefreshToken t set t.revokedAt = :now
            where t.userId = :userId and t.tenantId = :tenantId and t.revokedAt is null
            """)
    int revokeAllForUserInTenant(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId,
                                 @Param("now") Instant now);
}
