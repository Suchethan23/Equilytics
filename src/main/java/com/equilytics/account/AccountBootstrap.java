package com.equilytics.account;

import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
@Profile("!test")
class AccountBootstrap {
    @Bean ApplicationRunner firstAdministrator(AccountService accounts) {
        return args -> {
            // Read process environment directly: no command-line secrets or placeholder expansion.
            String email=System.getenv().getOrDefault("EQ_BOOTSTRAP_EMAIL", "");
            String name=System.getenv().getOrDefault("EQ_BOOTSTRAP_NAME", "Administrator");
            String password=System.getenv().getOrDefault("EQ_BOOTSTRAP_PASSWORD", "");
            if (email.isBlank() && password.isEmpty()) return;
            if (email.isBlank() || password.isEmpty()) throw new IllegalStateException("Incomplete administrator bootstrap configuration");
            accounts.bootstrap(email,name,password);
            LoggerFactory.getLogger(AccountBootstrap.class).info("First administrator created. Stop and restart without bootstrap credentials.");
        };
    }
}
