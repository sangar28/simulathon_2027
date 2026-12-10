package com.simulathon.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.config.GoogleDriveProperties;
import com.simulathon.exception.DriveStorageException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Google Drive API v3 client using OAuth 2.0 offline refresh-token authentication
 * owned by the official college Google account.
 * Never persists or logs OAuth secrets, refresh tokens, or raw access tokens.
 *
 * <p>Operational limitation: {@code cachedToken} and {@code folderIdCache} are JVM-local
 * in-memory structures designed for single-instance deployment. In a multi-replica deployment,
 * instances refresh tokens independently and concurrent cold starts may create duplicate
 * root/phase folders before {@code submission.drive_folder_id} is persisted in PostgreSQL.
 */
@Service
public class GoogleDriveRestClient implements GoogleDriveClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleDriveRestClient.class);
    private static final String FOLDER_MIME_TYPE = "application/vnd.google-apps.folder";
    private static final String FILE_FIELDS = "id,name,mimeType,size,md5Checksum,owners(emailAddress),parents,trashed";

    private final GoogleDriveProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;
    private final DriveHttpTransport transport;
    private final AtomicReference<HttpClient> lazyHttpClient = new AtomicReference<>();

    private final AtomicReference<AccessTokenState> cachedToken = new AtomicReference<>();
    private final Object tokenRefreshLock = new Object();
    private final Object folderCreationLock = new Object();
    private final ConcurrentHashMap<String, String> folderIdCache = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public GoogleDriveRestClient(
        GoogleDriveProperties properties,
        ObjectMapper objectMapper,
        Clock utcClock
    ) {
        this(properties, objectMapper, utcClock, null);
    }

    GoogleDriveRestClient(
        GoogleDriveProperties properties,
        ObjectMapper objectMapper,
        Clock utcClock,
        DriveHttpTransport transport
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
        this.transport = transport;
    }

    private HttpClient getHttpClient() {
        HttpClient existing = lazyHttpClient.get();
        if (existing != null) {
            return existing;
        }
        HttpClient created = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
        if (lazyHttpClient.compareAndSet(null, created)) {
            return created;
        }
        return lazyHttpClient.get();
    }

    @Override
    public boolean isConfigured() {
        return properties.hasRequiredCredentials();
    }

    @Override
    public String ensureTeamFolder(String teamRegistrationId) {
        assertConfigured();
        if (teamRegistrationId == null || teamRegistrationId.isBlank()) {
            throw new IllegalArgumentException("Team registration ID is required for Drive folder creation");
        }
        String sanitizedTeamFolder = sanitizeDriveQueryLiteral(teamRegistrationId.trim());
        String cachedTeamFolder = folderIdCache.get("team:" + sanitizedTeamFolder);
        if (cachedTeamFolder != null) {
            return cachedTeamFolder;
        }

        synchronized (folderCreationLock) {
            cachedTeamFolder = folderIdCache.get("team:" + sanitizedTeamFolder);
            if (cachedTeamFolder != null) {
                return cachedTeamFolder;
            }

            String rootParentId = resolveOrCreateRootFolder();
            String round2FolderId = findOrCreateFolder(properties.getRound2FolderName(), rootParentId, "round2");
            String teamFolderId = findOrCreateFolder(teamRegistrationId.trim(), round2FolderId, "team:" + sanitizedTeamFolder);
            return teamFolderId;
        }
    }

    @Override
    public String initiateResumableUpload(
        String parentFolderId,
        String filename,
        String mimeType,
        long totalSizeBytes
    ) {
        assertConfigured();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("name", filename);
        metadata.put("parents", List.of(parentFolderId));

        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(metadata);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize Google Drive upload metadata", ex);
        }

        String uri = stripTrailingSlash(properties.getUploadBaseUrl())
            + "/files?uploadType=resumable&fields="
            + encodeQueryValue(FILE_FIELDS);

        DriveHttpResponse<String> response = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(uri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "application/json; charset=UTF-8")
            .header("X-Upload-Content-Type", mimeType != null && !mimeType.isBlank() ? mimeType : "application/octet-stream")
            .header("X-Upload-Content-Length", String.valueOf(totalSizeBytes))
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
            .build());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw translateDriveError(response.statusCode(), response.body(), "initialize Drive resumable upload");
        }

        String sessionUri = response.headers().firstValue("Location").orElse("");
        if (sessionUri.isBlank()) {
            throw new DriveStorageException(
                "Google Drive did not return a resumable upload session URL",
                HttpStatus.BAD_GATEWAY,
                true
            );
        }
        return sessionUri;
    }

    @Override
    public DriveUploadChunkResult uploadChunk(
        String resumableSessionUri,
        byte[] chunkData,
        int chunkLength,
        long offset,
        long totalSizeBytes
    ) {
        assertConfigured();
        if (chunkLength <= 0 || offset < 0 || offset + chunkLength > totalSizeBytes) {
            throw new IllegalArgumentException("Invalid upload chunk byte range");
        }
        long endByte = offset + chunkLength - 1;
        String contentRange = "bytes " + offset + "-" + endByte + "/" + totalSizeBytes;

        DriveHttpResponse<String> response = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(resumableSessionUri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "application/octet-stream")
            .header("Content-Range", contentRange)
            .PUT(HttpRequest.BodyPublishers.ofByteArray(chunkData, 0, chunkLength))
            .build());

        int status = response.statusCode();
        if (status == 200 || status == 201) {
            DriveFileMetadata metadata = parseFileMetadata(response.body());
            return new DriveUploadChunkResult(true, totalSizeBytes, metadata);
        }
        if (status == 308) {
            long confirmedBytes = parseConfirmedBytesFromRangeHeader(
                response.headers().firstValue("Range").orElse(null),
                offset + chunkLength
            );
            return new DriveUploadChunkResult(false, confirmedBytes, null);
        }
        throw translateDriveError(status, response.body(), "upload file chunk to Google Drive");
    }

    @Override
    public DriveUploadChunkResult queryUploadProgress(String resumableSessionUri, long totalSizeBytes) {
        assertConfigured();
        DriveHttpResponse<String> response = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(resumableSessionUri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .header("Content-Range", "bytes */" + totalSizeBytes)
            .PUT(HttpRequest.BodyPublishers.noBody())
            .build());

        int status = response.statusCode();
        if (status == 200 || status == 201) {
            return new DriveUploadChunkResult(true, totalSizeBytes, parseFileMetadata(response.body()));
        }
        if (status == 308) {
            long confirmedBytes = parseConfirmedBytesFromRangeHeader(
                response.headers().firstValue("Range").orElse(null),
                0L
            );
            return new DriveUploadChunkResult(false, confirmedBytes, null);
        }
        if (status == 404 || status == 410) {
            throw new DriveStorageException(
                "Google Drive upload session expired. Please retry the upload.",
                HttpStatus.GONE,
                false
            );
        }
        throw translateDriveError(status, response.body(), "query Google Drive upload progress");
    }

    @Override
    public DriveFileMetadata getFileMetadata(String driveFileId) {
        assertConfigured();
        String uri = stripTrailingSlash(properties.getApiBaseUrl())
            + "/files/"
            + encodePathSegment(driveFileId)
            + "?fields="
            + encodeQueryValue(FILE_FIELDS);

        DriveHttpResponse<String> response = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(uri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .GET()
            .build());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw translateDriveError(response.statusCode(), response.body(), "fetch Google Drive file metadata");
        }
        return parseFileMetadata(response.body());
    }

    @Override
    public InputStream openDownloadStream(String driveFileId) {
        assertConfigured();
        String uri = stripTrailingSlash(properties.getApiBaseUrl())
            + "/files/"
            + encodePathSegment(driveFileId)
            + "?alt=media";

        DriveHttpResponse<InputStream> response = executeStreamWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(uri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .GET()
            .build());

        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return response.body();
        }
        try (InputStream body = response.body()) {
            String errBody = new String(body.readAllBytes(), StandardCharsets.UTF_8);
            throw translateDriveError(response.statusCode(), errBody, "download file from Google Drive");
        } catch (IOException ex) {
            throw new DriveStorageException(
                "Failed to read error response while downloading file from Google Drive",
                HttpStatus.BAD_GATEWAY,
                true,
                ex
            );
        }
    }

    @Override
    public void trashFile(String driveFileId) {
        if (!isConfigured() || driveFileId == null || driveFileId.isBlank()) {
            return;
        }
        String uri = stripTrailingSlash(properties.getApiBaseUrl())
            + "/files/"
            + encodePathSegment(driveFileId);

        DriveHttpResponse<String> response = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(uri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "application/json; charset=UTF-8")
            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"trashed\":true}", StandardCharsets.UTF_8))
            .build());

        if (response.statusCode() == 404) {
            return;
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw translateDriveError(response.statusCode(), response.body(), "trash Google Drive file");
        }
    }

    private String resolveOrCreateRootFolder() {
        String configuredRootId = properties.getRootFolderId();
        if (configuredRootId != null && !configuredRootId.isBlank()) {
            return configuredRootId;
        }
        return findOrCreateFolder(properties.getRootFolderName(), "root", "root");
    }

    private String findOrCreateFolder(String folderName, String parentId, String cacheKey) {
        String cached = folderIdCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        String escapedName = sanitizeDriveQueryLiteral(folderName);
        String escapedParent = sanitizeDriveQueryLiteral(parentId);
        String query = "name = '" + escapedName + "' and mimeType = '" + FOLDER_MIME_TYPE + "' "
            + "and '" + escapedParent + "' in parents and trashed = false";

        String listUri = stripTrailingSlash(properties.getApiBaseUrl())
            + "/files?q=" + encodeQueryValue(query)
            + "&fields=" + encodeQueryValue("files(id,name)")
            + "&pageSize=5&orderBy=createdTime";

        DriveHttpResponse<String> listResponse = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(listUri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .GET()
            .build());

        if (listResponse.statusCode() < 200 || listResponse.statusCode() >= 300) {
            throw translateDriveError(listResponse.statusCode(), listResponse.body(), "locate Drive folder " + folderName);
        }

        try {
            JsonNode root = objectMapper.readTree(listResponse.body());
            JsonNode files = root.path("files");
            if (files.isArray() && !files.isEmpty()) {
                String existingId = files.get(0).path("id").asText("");
                if (!existingId.isBlank()) {
                    folderIdCache.put(cacheKey, existingId);
                    return existingId;
                }
            }
        } catch (IOException ex) {
            throw new DriveStorageException(
                "Unable to parse Google Drive folder lookup response",
                HttpStatus.BAD_GATEWAY,
                true,
                ex
            );
        }

        Map<String, Object> createPayload = new LinkedHashMap<>();
        createPayload.put("name", folderName);
        createPayload.put("mimeType", FOLDER_MIME_TYPE);
        if (!"root".equals(parentId)) {
            createPayload.put("parents", List.of(parentId));
        }

        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(createPayload);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to serialize folder creation payload", ex);
        }

        String createUri = stripTrailingSlash(properties.getApiBaseUrl())
            + "/files?fields=" + encodeQueryValue("id,name");

        DriveHttpResponse<String> createResponse = executeWithTokenAndRetry(token -> HttpRequest.newBuilder(URI.create(createUri))
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "application/json; charset=UTF-8")
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
            .build());

        if (createResponse.statusCode() < 200 || createResponse.statusCode() >= 300) {
            throw translateDriveError(createResponse.statusCode(), createResponse.body(), "create Drive folder " + folderName);
        }

        try {
            String createdId = objectMapper.readTree(createResponse.body()).path("id").asText("");
            if (createdId.isBlank()) {
                throw new DriveStorageException(
                    "Google Drive folder creation did not return an ID",
                    HttpStatus.BAD_GATEWAY,
                    true
                );
            }
            folderIdCache.put(cacheKey, createdId);
            return createdId;
        } catch (IOException ex) {
            throw new DriveStorageException(
                "Unable to parse Google Drive folder creation response",
                HttpStatus.BAD_GATEWAY,
                true,
                ex
            );
        }
    }

    private DriveHttpResponse<String> executeWithTokenAndRetry(TokenRequestFactory requestFactory) {
        int maxAttempts = properties.getMaxRetryAttempts();
        boolean forcedRefresh = false;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String token = getValidAccessToken(forcedRefresh);
            forcedRefresh = false;

            try {
                DriveHttpResponse<String> response = sendStringRequest(requestFactory.build(token));

                if (response.statusCode() == 401 && attempt < maxAttempts) {
                    invalidateCachedToken();
                    forcedRefresh = true;
                    continue;
                }
                if (isRetryableStatus(response.statusCode()) && attempt < maxAttempts) {
                    backoffQuietly(attempt);
                    continue;
                }
                return response;
            } catch (IOException ex) {
                if (attempt >= maxAttempts) {
                    throw new DriveStorageException(
                        "Google Drive network communication failed. Please retry.",
                        HttpStatus.SERVICE_UNAVAILABLE,
                        true,
                        ex
                    );
                }
                backoffQuietly(attempt);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new DriveStorageException(
                    "Google Drive operation was interrupted",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    true,
                    ex
                );
            }
        }

        throw new DriveStorageException(
            "Google Drive request failed after retries",
            HttpStatus.SERVICE_UNAVAILABLE,
            true
        );
    }

    private DriveHttpResponse<InputStream> executeStreamWithTokenAndRetry(TokenRequestFactory requestFactory) {
        int maxAttempts = properties.getMaxRetryAttempts();
        boolean forcedRefresh = false;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String token = getValidAccessToken(forcedRefresh);
            forcedRefresh = false;

            try {
                DriveHttpResponse<InputStream> response = sendStreamRequest(requestFactory.build(token));

                if (response.statusCode() == 401 && attempt < maxAttempts) {
                    closeQuietly(response.body());
                    invalidateCachedToken();
                    forcedRefresh = true;
                    continue;
                }
                if (isRetryableStatus(response.statusCode()) && attempt < maxAttempts) {
                    closeQuietly(response.body());
                    backoffQuietly(attempt);
                    continue;
                }
                return response;
            } catch (IOException ex) {
                if (attempt >= maxAttempts) {
                    throw new DriveStorageException(
                        "Google Drive stream download failed. Please retry.",
                        HttpStatus.SERVICE_UNAVAILABLE,
                        true,
                        ex
                    );
                }
                backoffQuietly(attempt);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new DriveStorageException(
                    "Google Drive download was interrupted",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    true,
                    ex
                );
            }
        }

        throw new DriveStorageException(
            "Google Drive download failed after retries",
            HttpStatus.SERVICE_UNAVAILABLE,
            true
        );
    }

    private String getValidAccessToken(boolean forceRefresh) {
        Instant now = Instant.now(utcClock);
        AccessTokenState current = cachedToken.get();
        if (!forceRefresh && current != null && current.expiresAt().isAfter(now.plusSeconds(60))) {
            return current.accessToken();
        }

        synchronized (tokenRefreshLock) {
            now = Instant.now(utcClock);
            current = cachedToken.get();
            if (!forceRefresh && current != null && current.expiresAt().isAfter(now.plusSeconds(60))) {
                return current.accessToken();
            }
            AccessTokenState refreshed = refreshAccessToken();
            cachedToken.set(refreshed);
            return refreshed.accessToken();
        }
    }

    private AccessTokenState refreshAccessToken() {
        assertConfigured();
        String formBody = "client_id=" + encodeQueryValue(properties.getClientId())
            + "&client_secret=" + encodeQueryValue(properties.getClientSecret())
            + "&refresh_token=" + encodeQueryValue(properties.getRefreshToken())
            + "&grant_type=refresh_token";

        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getTokenUri()))
            .timeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
            .build();

        try {
            DriveHttpResponse<String> response = sendStringRequest(request);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Google OAuth2 token refresh failed with HTTP {}", response.statusCode());
                throw new DriveStorageException(
                    "Google Drive OAuth authorization failed. Please verify the configured college Drive refresh token.",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    false
                );
            }

            JsonNode root = objectMapper.readTree(response.body());
            String accessToken = root.path("access_token").asText("");
            long expiresIn = root.path("expires_in").asLong(3600L);
            if (accessToken.isBlank()) {
                throw new DriveStorageException(
                    "Google OAuth token endpoint returned an empty access token",
                    HttpStatus.BAD_GATEWAY,
                    false
                );
            }
            return new AccessTokenState(accessToken, Instant.now(utcClock).plusSeconds(Math.max(120L, expiresIn)));
        } catch (IOException ex) {
            throw new DriveStorageException(
                "Unable to reach Google OAuth token endpoint",
                HttpStatus.SERVICE_UNAVAILABLE,
                true,
                ex
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DriveStorageException(
                "Google OAuth token refresh interrupted",
                HttpStatus.SERVICE_UNAVAILABLE,
                true,
                ex
            );
        }
    }

    private void invalidateCachedToken() {
        cachedToken.set(null);
    }

    private DriveFileMetadata parseFileMetadata(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            String id = root.path("id").asText("");
            String name = root.path("name").asText("");
            String mimeType = root.path("mimeType").asText(null);
            Long size = root.hasNonNull("size") ? root.path("size").asLong() : null;
            String md5 = root.path("md5Checksum").asText(null);
            boolean trashed = root.path("trashed").asBoolean(false);

            String ownerEmail = null;
            JsonNode owners = root.path("owners");
            if (owners.isArray() && !owners.isEmpty()) {
                ownerEmail = owners.get(0).path("emailAddress").asText(null);
            }

            List<String> parents = new ArrayList<>();
            JsonNode parentsNode = root.path("parents");
            if (parentsNode.isArray()) {
                for (JsonNode p : parentsNode) {
                    String val = p.asText("");
                    if (!val.isBlank()) {
                        parents.add(val);
                    }
                }
            }

            return new DriveFileMetadata(id, name, mimeType, size, md5, ownerEmail, parents, trashed);
        } catch (IOException ex) {
            throw new DriveStorageException(
                "Unable to parse Google Drive file metadata response",
                HttpStatus.BAD_GATEWAY,
                true,
                ex
            );
        }
    }

    private long parseConfirmedBytesFromRangeHeader(String rangeHeader, long fallbackBytes) {
        if (rangeHeader == null || rangeHeader.isBlank()) {
            return 0L;
        }
        int dashIdx = rangeHeader.indexOf('-');
        if (dashIdx < 0) {
            return fallbackBytes;
        }
        try {
            long end = Long.parseLong(rangeHeader.substring(dashIdx + 1).trim());
            return end + 1L;
        } catch (NumberFormatException ex) {
            return fallbackBytes;
        }
    }

    private DriveStorageException translateDriveError(int statusCode, String body, String operation) {
        String reason = extractDriveReason(body);
        log.warn("Google Drive error during {} (status={}, reason={})", operation, statusCode, reason);

        if ("storageQuotaExceeded".equals(reason) || "teamDriveFileLimitExceeded".equals(reason)) {
            return new DriveStorageException(
                "College Google Drive storage quota is full. Please contact the organizing team.",
                HttpStatus.INSUFFICIENT_STORAGE,
                false
            );
        }
        if (statusCode == 429 || "userRateLimitExceeded".equals(reason) || "rateLimitExceeded".equals(reason)) {
            return new DriveStorageException(
                "Google Drive rate limit reached. Please retry in a few seconds.",
                HttpStatus.TOO_MANY_REQUESTS,
                true
            );
        }
        if (statusCode == 401 || statusCode == 403) {
            return new DriveStorageException(
                "Google Drive authorization failed while attempting to " + operation,
                HttpStatus.SERVICE_UNAVAILABLE,
                false
            );
        }
        if (statusCode == 404) {
            return new DriveStorageException(
                "Requested file was not found in Google Drive",
                HttpStatus.NOT_FOUND,
                false
            );
        }
        return new DriveStorageException(
            "Google Drive storage error while attempting to " + operation,
            HttpStatus.BAD_GATEWAY,
            statusCode >= 500
        );
    }

    private String extractDriveReason(String body) {
        if (body == null || body.isBlank()) {
            return "unknown";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode errors = root.path("error").path("errors");
            if (errors.isArray() && !errors.isEmpty()) {
                return errors.get(0).path("reason").asText("unknown");
            }
        } catch (IOException ignored) {
            // Non-JSON upstream error body
        }
        return "unknown";
    }

    private void assertConfigured() {
        if (!isConfigured()) {
            throw new DriveStorageException(
                "Google Drive integration is not configured on the backend. Configure GOOGLE_DRIVE_CLIENT_ID, GOOGLE_DRIVE_CLIENT_SECRET, and GOOGLE_DRIVE_REFRESH_TOKEN.",
                HttpStatus.SERVICE_UNAVAILABLE,
                false
            );
        }
    }

    private static boolean isRetryableStatus(int statusCode) {
        return statusCode == 429 || statusCode == 500 || statusCode == 502 || statusCode == 503 || statusCode == 504;
    }

    private static void backoffQuietly(int attempt) {
        try {
            Thread.sleep(Math.min(2000L, 250L * (1L << (attempt - 1))));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static void closeQuietly(InputStream is) {
        if (is != null) {
            try {
                is.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }

    private static String stripTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static String sanitizeDriveQueryLiteral(String literal) {
        return literal.replace("\\", "\\\\").replace("'", "\\'");
    }

    private static String encodeQueryValue(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String encodePathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private DriveHttpResponse<String> sendStringRequest(HttpRequest request) throws IOException, InterruptedException {
        if (transport != null) {
            return transport.sendString(request);
        }
        HttpResponse<String> res = getHttpClient().send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new DriveHttpResponse<>(res.statusCode(), res.headers(), res.body());
    }

    private DriveHttpResponse<InputStream> sendStreamRequest(HttpRequest request) throws IOException, InterruptedException {
        if (transport != null) {
            return transport.sendStream(request);
        }
        HttpResponse<InputStream> res = getHttpClient().send(request, HttpResponse.BodyHandlers.ofInputStream());
        return new DriveHttpResponse<>(res.statusCode(), res.headers(), res.body());
    }

    interface DriveHttpTransport {
        DriveHttpResponse<String> sendString(HttpRequest request) throws IOException, InterruptedException;

        DriveHttpResponse<InputStream> sendStream(HttpRequest request) throws IOException, InterruptedException;
    }

    record DriveHttpResponse<T>(int statusCode, java.net.http.HttpHeaders headers, T body) {
    }

    @FunctionalInterface
    private interface TokenRequestFactory {
        HttpRequest build(String accessToken);
    }

    private record AccessTokenState(String accessToken, Instant expiresAt) {
    }
}
