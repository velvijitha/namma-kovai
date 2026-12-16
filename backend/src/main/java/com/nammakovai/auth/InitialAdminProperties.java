package com.nammakovai.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/** The "app.initial-admin" settings, filled from ADMIN_EMAIL and ADMIN_PASSWORD. */
@ConfigurationProperties("app.initial-admin")
public record InitialAdminProperties(String email, String password) {

    boolean isConfigured() {
        return StringUtils.hasText(email) && StringUtils.hasText(password);
    }

    @Override
    public String toString() {
        return "InitialAdminProperties[hidden]";
    }
}
