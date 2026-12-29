package com.equilytics.account;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;

final class AccountPrincipal extends User {
    private final long id;
    private final long version;
    AccountPrincipal(long id, String email, String hash, String role, boolean enabled, long version) {
        super(email, hash, enabled, true, true, true, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        this.id = id;
        this.version = version;
    }
    long id() { return id; }
    long version() { return version; }
    boolean admin() { return getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")); }
}
