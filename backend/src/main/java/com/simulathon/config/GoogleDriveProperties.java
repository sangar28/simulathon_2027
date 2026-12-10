package com.simulathon.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for Google Drive OAuth 2.0 offline refresh-token integration.
 * Credentials are supplied exclusively through backend environment variables.
 */
@Validated
@ConfigurationProperties(prefix = "app.google-drive")
public class GoogleDriveProperties {

    private boolean enabled = true;
    private String clientId = "";
    private String clientSecret = "";
    private String refreshToken = "";
    private String rootFolderId = "";
    private String rootFolderName = "THIRAN 2027";
    private String round2FolderName = "ROUND_2";
    private String tokenUri = "https://oauth2.googleapis.com/token";
    private String apiBaseUrl = "https://www.googleapis.com/drive/v3";
    private String uploadBaseUrl = "https://www.googleapis.com/upload/drive/v3";

    @Min(1)
    @Max(120)
    private int connectTimeoutSeconds = 15;

    @Min(5)
    @Max(600)
    private int requestTimeoutSeconds = 120;

    @Min(1)
    @Max(5)
    private int maxRetryAttempts = 3;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId != null ? clientId.trim() : "";
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret != null ? clientSecret.trim() : "";
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken != null ? refreshToken.trim() : "";
    }

    public String getRootFolderId() {
        return rootFolderId;
    }

    public void setRootFolderId(String rootFolderId) {
        this.rootFolderId = rootFolderId != null ? rootFolderId.trim() : "";
    }

    public String getRootFolderName() {
        return rootFolderName;
    }

    public void setRootFolderName(String rootFolderName) {
        this.rootFolderName = rootFolderName != null && !rootFolderName.isBlank()
            ? rootFolderName.trim()
            : "THIRAN 2027";
    }

    public String getRound2FolderName() {
        return round2FolderName;
    }

    public void setRound2FolderName(String round2FolderName) {
        this.round2FolderName = round2FolderName != null && !round2FolderName.isBlank()
            ? round2FolderName.trim()
            : "ROUND_2";
    }

    public String getTokenUri() {
        return tokenUri;
    }

    public void setTokenUri(String tokenUri) {
        this.tokenUri = tokenUri;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public String getUploadBaseUrl() {
        return uploadBaseUrl;
    }

    public void setUploadBaseUrl(String uploadBaseUrl) {
        this.uploadBaseUrl = uploadBaseUrl;
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    public int getRequestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }

    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) {
        this.requestTimeoutSeconds = requestTimeoutSeconds;
    }

    public int getMaxRetryAttempts() {
        return maxRetryAttempts;
    }

    public void setMaxRetryAttempts(int maxRetryAttempts) {
        this.maxRetryAttempts = maxRetryAttempts;
    }

    public boolean hasRequiredCredentials() {
        return enabled
            && !clientId.isBlank()
            && !clientSecret.isBlank()
            && !refreshToken.isBlank();
    }
}
