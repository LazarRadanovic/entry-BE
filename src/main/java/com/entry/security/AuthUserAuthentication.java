package com.entry.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Authorities: {@code ROLE_RESIDENT | ROLE_ENTRANCE_ADMIN} plus {@code STATUS_PENDING | STATUS_ACTIVE | ...},
 * plus {@code EMAIL_VERIFIED} once the user confirmed their email.
 */
public class AuthUserAuthentication extends AbstractAuthenticationToken {

    public static final String EMAIL_VERIFIED = "EMAIL_VERIFIED";

    private final AuthUser principal;
    private final String token;

    public AuthUserAuthentication(AuthUser principal, String token) {
        super(authorities(principal));
        this.principal = principal;
        this.token = token;
        setAuthenticated(true);
    }

    private static List<SimpleGrantedAuthority> authorities(AuthUser principal) {
        List<SimpleGrantedAuthority> list = new ArrayList<>(List.of(
                new SimpleGrantedAuthority("ROLE_" + principal.role().name()),
                new SimpleGrantedAuthority("STATUS_" + principal.status().name())));
        if (principal.emailVerified()) {
            list.add(new SimpleGrantedAuthority(EMAIL_VERIFIED));
        }
        return list;
    }

    @Override
    public AuthUser getPrincipal() {
        return principal;
    }

    @Override
    public String getCredentials() {
        return token;
    }

    @Override
    public String getName() {
        return principal.id().toString();
    }
}
