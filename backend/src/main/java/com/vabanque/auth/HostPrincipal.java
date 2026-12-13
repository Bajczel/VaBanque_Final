package com.vabanque.auth;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * The logged-in host, kept in the login session (serialised into the database by Spring Session).
 * Controllers get it with {@code @AuthenticationPrincipal HostPrincipal host}.
 */
public record HostPrincipal(UUID id, String username) implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return username;
    }
}
