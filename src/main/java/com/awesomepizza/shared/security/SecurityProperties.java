package com.awesomepizza.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "awesome-pizza.security")
public record SecurityProperties(Credentials pizzaiolo) {

    public SecurityProperties {
        if (pizzaiolo == null) {
            pizzaiolo = new Credentials("pizzaiolo", "awesome-kitchen-pass");
        }
    }

    public record Credentials(String username, String password) {
        public Credentials {
            if (username == null || username.isBlank()) {
                throw new IllegalArgumentException("awesome-pizza.security.pizzaiolo.username must not be blank");
            }
            if (password == null || password.isBlank()) {
                throw new IllegalArgumentException("awesome-pizza.security.pizzaiolo.password must not be blank");
            }
        }
    }
}
