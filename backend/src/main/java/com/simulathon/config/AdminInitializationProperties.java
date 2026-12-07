package com.simulathon.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for one-time initial admin creation from environment variables.
 * Never hardcode credentials in configuration files or logs.
 */
@ConfigurationProperties(prefix = "app.security.admin-init")
public class AdminInitializationProperties {

    private boolean enabled = true;
    private String initialUsername = "";
    private String initialPassword = "";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getInitialUsername() {
        return initialUsername;
    }

    public void setInitialUsername(String initialUsername) {
        this.initialUsername = initialUsername;
    }

    public String getInitialPassword() {
        return initialPassword;
    }

    public void setInitialPassword(String initialPassword) {
        this.initialPassword = initialPassword;
    }

    @Override
    public String toString() {
        return "AdminInitializationProperties[enabled=" + enabled
                + ", initialUsernameConfigured=" + (initialUsername != null && !initialUsername.isBlank())
                + ", initialPassword=[PROTECTED]]";
    }
}
