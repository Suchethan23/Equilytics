package com.equilytics.account;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.sql.PreparedStatement;
import java.util.List;

@Service
public class AccountService implements UserDetailsService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    AccountService(JdbcTemplate jdbc, PasswordEncoder encoder) { this.jdbc = jdbc; this.encoder = encoder; }
    public record Profile(long id, String email, String displayName, String role, boolean enabled) {}
    @Override public UserDetails loadUserByUsername(String raw) {
        final String email;
        try { email = AccountRules.email(raw); } catch (IllegalArgumentException ex) { throw new UsernameNotFoundException("Account not found"); }
        return jdbc.query("SELECT id,email,password_hash,role,enabled,auth_version FROM app_users WHERE email=?",
                (r,n) -> new AccountPrincipal(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5),r.getLong(6)),email)
                .stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }
    boolean current(AccountPrincipal p) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM app_users WHERE id=? AND enabled=TRUE AND auth_version=?)",Boolean.class,p.id(),p.version()));
    }
    Profile profile(long id) {
        return jdbc.query("SELECT id,email,display_name,role,enabled FROM app_users WHERE id=?",(r,n)->new Profile(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)),id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    List<Profile> profiles(long after) {
        return jdbc.query("SELECT id,email,display_name,role,enabled FROM app_users WHERE id>? ORDER BY id LIMIT 200",(r,n)->new Profile(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)),after);
    }
    @Transactional public Profile createUser(Long actor, String email, String name, String password) {
        return create(actor,email,name,password,"USER");
    }
    @Transactional public void bootstrap(String email, String name, String password) {
        // Serialize first-admin creation across cooperating local instances. PostgreSQL only.
        jdbc.execute("LOCK TABLE app_users IN EXCLUSIVE MODE");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM app_users WHERE role='ADMIN'",Long.class) != 0)
            throw new IllegalStateException("An administrator already exists; bootstrap refused");
        create(null,email,name,password,"ADMIN");
    }
    private Profile create(Long actor, String rawEmail, String rawName, String password, String role) {
        String email = AccountRules.email(rawEmail), name = AccountRules.label(rawName);
        AccountRules.password(password);
        String hash = encoder.encode(password);
        var key = new GeneratedKeyHolder();
        try {
            jdbc.update(c -> { PreparedStatement s=c.prepareStatement("INSERT INTO app_users(email,display_name,password_hash,role) VALUES (?,?,?,?)",new String[]{"id"});
                s.setString(1,email); s.setString(2,name); s.setString(3,hash); s.setString(4,role); return s; },key);
        } catch (DuplicateKeyException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Account could not be created"); }
        long id = java.util.Objects.requireNonNull(key.getKey()).longValue();
        jdbc.update("INSERT INTO user_watchlists(user_id,name) VALUES (?,?)",id,"Favorites");
        jdbc.update("INSERT INTO user_preferences(user_id) VALUES (?)",id);
        audit(actor,id,"ACCOUNT_CREATED");
        return profile(id);
    }
    @Transactional public Profile rename(long id, String name) {
        jdbc.update("UPDATE app_users SET display_name=? WHERE id=?",AccountRules.label(name),id);
        return profile(id);
    }
    @Transactional public void changePassword(AccountPrincipal p, String current, String next) {
        AccountRules.password(next);
        if (!AccountRules.loginPasswordAllowed(current)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Current password is incorrect");
        String hash = jdbc.queryForObject("SELECT password_hash FROM app_users WHERE id=? FOR UPDATE",String.class,p.id());
        if (!current(p) || !encoder.matches(current,hash)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Current password is incorrect");
        jdbc.update("UPDATE app_users SET password_hash=?,auth_version=auth_version+1 WHERE id=?",encoder.encode(next),p.id());
        audit(p.id(),p.id(),"PASSWORD_CHANGED");
    }
    @Transactional public Profile setEnabled(long actor, long id, boolean enabled) {
        int count=jdbc.update("UPDATE app_users SET enabled=?,auth_version=auth_version+1 WHERE id=? AND role='USER' AND enabled<>?",enabled,id,enabled);
        if (count == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"No eligible account status change");
        audit(actor,id,enabled?"ACCOUNT_ENABLED":"ACCOUNT_DISABLED");
        return profile(id);
    }
    private void audit(Long actor,long subject,String event) {
        jdbc.update("INSERT INTO account_audit_events(actor_id,subject_id,event_type) VALUES (?,?,?)",actor,subject,event);
    }
}
