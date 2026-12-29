package com.equilytics.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.Arrays;

/** Offline operator tool. Not a Spring bean, HTTP endpoint or application startup runner. */
public final class AdminPasswordRecovery {
    private AdminPasswordRecovery() {}

    private record Target(long id, String hash) {}

    static void reset(DataSource dataSource, PasswordEncoder encoder, String rawEmail, String password) {
        String email = AccountRules.email(rawEmail);
        AccountRules.password(password);
        var jdbc = new JdbcTemplate(dataSource);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        tx.executeWithoutResult(status -> {
            var target = jdbc.query("""
                    SELECT id,password_hash FROM app_users
                    WHERE email=? AND role='ADMIN' AND enabled=TRUE FOR UPDATE
                    """, (r,n) -> new Target(r.getLong(1), r.getString(2)), email)
                    .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("No eligible administrator account"));
            if (encoder.matches(password, target.hash())) {
                throw new IllegalArgumentException("Choose a password different from the previous password");
            }
            int changed = jdbc.update("""
                    UPDATE app_users SET password_hash=?,auth_version=auth_version+1
                    WHERE id=? AND role='ADMIN' AND enabled=TRUE
                    """, encoder.encode(password), target.id());
            if (changed != 1) throw new IllegalStateException("Administrator update refused");
            jdbc.update("INSERT INTO account_audit_events(actor_id,subject_id,event_type) VALUES (NULL,?,'ADMIN_PASSWORD_RESET')", target.id());
        });
    }

    static String confirmedPassword(char[] first, char[] second) {
        if (first == null || second == null || !Arrays.equals(first, second)) {
            throw new IllegalArgumentException("Password confirmation did not match");
        }
        String password = new String(first);
        AccountRules.password(password);
        return password;
    }

    private static void verifyDatabase(DataSource dataSource) {
        var jdbc = new JdbcTemplate(dataSource);
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT current_database()='equilytics' AND current_user='equilytics_user'
                AND current_schema()='public'
                """, Boolean.class))) throw new IllegalStateException("Unexpected database identity");
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM public.flyway_schema_history WHERE version='10' AND success)
                """, Boolean.class))) throw new IllegalStateException("V10 must already be applied");
    }

    public static void main(String[] args) {
        if (args.length != 0 || System.console() == null) {
            System.err.println("Use the local recovery script in an interactive console; no arguments accepted.");
            System.exit(1);
        }
        char[] first = null, second = null;
        int exit = 1;
        try {
            String dbPassword = System.getenv("DB_PASSWORD");
            if (dbPassword == null || dbPassword.isBlank()) throw new IllegalStateException("Database credential unavailable");
            var dataSource = new DriverManagerDataSource("jdbc:postgresql://localhost:5432/equilytics?currentSchema=public", "equilytics_user", dbPassword);
            verifyDatabase(dataSource);
            var console = System.console();
            String email = AccountRules.email(console.readLine("Administrator email: "));
            first = console.readPassword("New password (12 characters minimum, 72 UTF-8 bytes maximum): ");
            second = console.readPassword("Confirm new password: ");
            String password = confirmedPassword(first, second);
            reset(dataSource, new BCryptPasswordEncoder(12), email, password);
            System.out.println("Administrator password reset successfully. Previous sessions revoked.");
            exit = 0;
        } catch (IllegalArgumentException ex) {
        String reason = ex.getMessage();

        if ("Password confirmation did not match".equals(reason)) {
            System.err.println("Recovery refused: passwords do not match.");
        } else if ("Password must contain at least 12 characters and at most 72 UTF-8 bytes".equals(reason)) {
            System.err.println("Recovery refused: password length policy not satisfied.");
        } else if ("No eligible administrator account".equals(reason)) {
            System.err.println("Recovery refused: enabled administrator not found.");
        } else if ("Choose a password different from the previous password".equals(reason)) {
            System.err.println("Recovery refused: previous password cannot be reused.");
        } else if ("Valid email required".equals(reason)) {
            System.err.println("Recovery refused: invalid email format.");
        } else {
            System.err.println("Recovery refused: unexpected validation failure.");
        }
    } catch (RuntimeException ex) {
            System.err.println("Recovery failed. Check local database access and V10; no success confirmed.");
        } finally {
            if (first != null) Arrays.fill(first, '\0');
            if (second != null) Arrays.fill(second, '\0');
        }
        if (exit != 0) System.exit(exit);
    }
}
