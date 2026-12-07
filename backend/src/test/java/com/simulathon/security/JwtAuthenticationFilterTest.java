package com.simulathon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.simulathon.config.JwtProperties;
import com.simulathon.entity.Admin;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET =
            "simulathon-filter-test-secret-minimum-32-bytes-long";

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void clearsPreExistingSecurityContextWhenHeaderMissingOrBlankBearer() throws Exception {
        JwtService jwtService = mock(JwtService.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("stale", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        MockHttpServletRequest missingHeaderReq = new MockHttpServletRequest();
        filter.doFilterInternal(missingHeaderReq, new MockHttpServletResponse(), mock(FilterChain.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("stale", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        MockHttpServletRequest emptyBearerReq = new MockHttpServletRequest();
        emptyBearerReq.addHeader(HttpHeaders.AUTHORIZATION, "bearer   ");
        filter.doFilterInternal(emptyBearerReq, new MockHttpServletResponse(), mock(FilterChain.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verifyNoInteractions(jwtService);
    }

    @Test
    void acceptsCaseInsensitiveBearerSchemeAndRejectsInvalidTokens() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(TEST_SECRET);
        properties.setIssuer("simulathon-2027");
        properties.setExpirationMs(3_600_000L);
        JwtService jwtService = new JwtService(properties, Clock.fixed(Instant.parse("2027-01-10T10:00:00Z"), ZoneOffset.UTC));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService);

        Admin admin = new Admin();
        admin.setId(UUID.randomUUID());
        admin.setUsername("event_admin");
        String validToken = jwtService.generateAdminToken(admin);

        MockHttpServletRequest lowercaseReq = new MockHttpServletRequest();
        lowercaseReq.addHeader(HttpHeaders.AUTHORIZATION, "bearer " + validToken);
        filter.doFilterInternal(lowercaseReq, new MockHttpServletResponse(), mock(FilterChain.class));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isInstanceOf(AuthenticatedUser.class);

        JwtService failingService = mock(JwtService.class);
        when(failingService.parseAndValidate("bad-token")).thenThrow(new JwtException("invalid"));
        JwtAuthenticationFilter failingFilter = new JwtAuthenticationFilter(failingService);

        MockHttpServletRequest badReq = new MockHttpServletRequest();
        badReq.addHeader(HttpHeaders.AUTHORIZATION, "BEARER bad-token");
        failingFilter.doFilterInternal(badReq, new MockHttpServletResponse(), mock(FilterChain.class));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
