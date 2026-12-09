package com.simulathon.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Authenticated principal extracted from a verified JWT token.
 */
public record AuthenticatedUser(
    UUID id,
    String accountType,
    String role,
    UUID teamId,
    String teamRegistrationId,
    String identifier
) {
    public Collection<GrantedAuthority> toAuthorities() {
        if ("ADMIN".equals(accountType)) {
            if ("SUPER_ADMIN".equals(role)) {
                return List.of(
                    new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"),
                    new SimpleGrantedAuthority("ROLE_ADMIN")
                );
            }
            return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return List.of(
            new SimpleGrantedAuthority("ROLE_PARTICIPANT"),
            new SimpleGrantedAuthority("ROLE_" + role)
        );
    }
}
