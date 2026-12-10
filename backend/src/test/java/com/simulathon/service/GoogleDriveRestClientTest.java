package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simulathon.config.GoogleDriveProperties;
import com.simulathon.exception.DriveStorageException;
import com.simulathon.service.GoogleDriveClient.DriveFileMetadata;
import com.simulathon.service.GoogleDriveClient.DriveUploadChunkResult;
import com.simulathon.service.GoogleDriveRestClient.DriveHttpResponse;
import com.simulathon.service.GoogleDriveRestClient.DriveHttpTransport;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class GoogleDriveRestClientTest {

    @Test
    void throwsClearErrorWhenCredentialsAreMissing() {
        GoogleDriveProperties props = new GoogleDriveProperties();
        props.setEnabled(true);
        GoogleDriveRestClient client = new GoogleDriveRestClient(
            props,
            new ObjectMapper(),
            Clock.fixed(Instant.parse("2027-01-20T10:00:00Z"), ZoneOffset.UTC)
        );

        assertThat(client.isConfigured()).isFalse();
        assertThatThrownBy(() -> client.ensureTeamFolder("TH27-SIM-0001"))
            .isInstanceOf(DriveStorageException.class)
            .hasMessageContaining("GOOGLE_DRIVE_CLIENT_ID");
    }

    @Test
    void refreshesAccessTokenCreatesNestedTeamFolderAndStreamsChunkedUpload() throws Exception {
        AtomicInteger tokenCalls = new AtomicInteger();
        AtomicInteger folderListCalls = new AtomicInteger();
        AtomicInteger folderCreateCalls = new AtomicInteger();
        AtomicInteger uploadPutCalls = new AtomicInteger();
        byte[] samplePayload = "%PDF-1.7 sample round 2 content".getBytes(StandardCharsets.UTF_8);

        DriveHttpTransport mockTransport = new DriveHttpTransport() {
            @Override
            public DriveHttpResponse<String> sendString(HttpRequest request) {
                String path = request.uri().getPath();
                String query = request.uri().getRawQuery();
                String method = request.method();
                String auth = request.headers().firstValue("Authorization").orElse("");

                if (path.equals("/oauth/token")) {
                    int count = tokenCalls.incrementAndGet();
                    return jsonResponse(200, "{\"access_token\":\"access-" + count + "\",\"expires_in\":3600}");
                }

                // Simulate expired token on very first Drive API call
                if ("Bearer access-1".equals(auth) && folderListCalls.get() == 0) {
                    folderListCalls.incrementAndGet();
                    return jsonResponse(401, "{\"error\":{\"message\":\"Invalid Credentials\"}}");
                }

                if ("GET".equals(method) && path.equals("/drive/v3/files")) {
                    if (query != null && query.contains("TH27-SIM-0001") && folderCreateCalls.get() >= 3) {
                        return jsonResponse(200, "{\"files\":[{\"id\":\"folder-3\",\"name\":\"TH27-SIM-0001\"}]}");
                    }
                    return jsonResponse(200, "{\"files\":[]}");
                }

                if ("POST".equals(method) && path.equals("/drive/v3/files")) {
                    int createdIdx = folderCreateCalls.incrementAndGet();
                    return jsonResponse(200, "{\"id\":\"folder-" + createdIdx + "\",\"name\":\"folder\"}");
                }

                if ("POST".equals(method) && path.equals("/upload/drive/v3/files")) {
                    return new DriveHttpResponse<>(
                        200,
                        HttpHeaders.of(
                            Map.of("Location", List.of("https://drive.test/resumable-session/abc")),
                            (k, v) -> true
                        ),
                        "{}"
                    );
                }

                if ("PUT".equals(method) && path.equals("/resumable-session/abc")) {
                    String contentRange = request.headers().firstValue("Content-Range").orElse("");
                    if (("bytes */" + samplePayload.length).equals(contentRange)) {
                        return new DriveHttpResponse<>(
                            308,
                            HttpHeaders.of(Map.of("Range", List.of("bytes=0-15")), (k, v) -> true),
                            ""
                        );
                    }
                    int call = uploadPutCalls.incrementAndGet();
                    byte[] bodyBytes = readPublisherBytes(request);
                    if (call == 1) {
                        return new DriveHttpResponse<>(
                            308,
                            HttpHeaders.of(
                                Map.of("Range", List.of("bytes=0-" + (bodyBytes.length - 1))),
                                (k, v) -> true
                            ),
                            ""
                        );
                    }
                    return jsonResponse(
                        200,
                        "{\"id\":\"drive-file-99\",\"name\":\"concept.pdf\",\"mimeType\":\"application/pdf\",\"size\":\""
                            + samplePayload.length
                            + "\",\"md5Checksum\":\"abc\",\"owners\":[{\"emailAddress\":\"simulathon@sece.ac.in\"}],\"parents\":[\"folder-3\"],\"trashed\":false}"
                    );
                }

                if ("GET".equals(method) && path.equals("/drive/v3/files/drive-file-99")) {
                    return jsonResponse(
                        200,
                        "{\"id\":\"drive-file-99\",\"name\":\"concept.pdf\",\"mimeType\":\"application/pdf\",\"size\":\""
                            + samplePayload.length
                            + "\",\"md5Checksum\":\"abc\",\"owners\":[{\"emailAddress\":\"simulathon@sece.ac.in\"}],\"parents\":[\"folder-3\"],\"trashed\":false}"
                    );
                }

                if ("PATCH".equals(method) && path.equals("/drive/v3/files/drive-file-99")) {
                    return jsonResponse(200, "{\"id\":\"drive-file-99\",\"trashed\":true}");
                }

                return jsonResponse(404, "{\"error\":{\"errors\":[{\"reason\":\"notFound\"}]}}");
            }

            @Override
            public DriveHttpResponse<InputStream> sendStream(HttpRequest request) {
                return new DriveHttpResponse<>(
                    200,
                    HttpHeaders.of(Map.of(), (k, v) -> true),
                    new ByteArrayInputStream(samplePayload)
                );
            }
        };

        GoogleDriveProperties props = new GoogleDriveProperties();
        props.setEnabled(true);
        props.setClientId("client-id");
        props.setClientSecret("client-secret");
        props.setRefreshToken("refresh-token");
        props.setTokenUri("https://drive.test/oauth/token");
        props.setApiBaseUrl("https://drive.test/drive/v3");
        props.setUploadBaseUrl("https://drive.test/upload/drive/v3");

        GoogleDriveRestClient client = new GoogleDriveRestClient(
            props,
            new ObjectMapper(),
            Clock.fixed(Instant.parse("2027-01-20T10:00:00Z"), ZoneOffset.UTC),
            mockTransport
        );

        String folderId = client.ensureTeamFolder("TH27-SIM-0001");
        assertThat(folderId).isEqualTo("folder-3");
        assertThat(tokenCalls.get()).isEqualTo(2);
        assertThat(client.ensureTeamFolder("TH27-SIM-0001")).isEqualTo("folder-3");

        String sessionUri = client.initiateResumableUpload(folderId, "concept.pdf", "application/pdf", samplePayload.length);
        assertThat(sessionUri).isEqualTo("https://drive.test/resumable-session/abc");

        DriveUploadChunkResult chunk1 = client.uploadChunk(sessionUri, samplePayload, 16, 0, samplePayload.length);
        assertThat(chunk1.completed()).isFalse();
        assertThat(chunk1.confirmedBytes()).isEqualTo(16);

        DriveUploadChunkResult progress = client.queryUploadProgress(sessionUri, samplePayload.length);
        assertThat(progress.completed()).isFalse();
        assertThat(progress.confirmedBytes()).isEqualTo(16);

        byte[] secondSlice = new byte[samplePayload.length - 16];
        System.arraycopy(samplePayload, 16, secondSlice, 0, secondSlice.length);
        DriveUploadChunkResult chunk2 = client.uploadChunk(sessionUri, secondSlice, secondSlice.length, 16, samplePayload.length);
        assertThat(chunk2.completed()).isTrue();
        assertThat(chunk2.fileMetadata().id()).isEqualTo("drive-file-99");
        assertThat(chunk2.fileMetadata().ownerEmail()).isEqualTo("simulathon@sece.ac.in");

        DriveFileMetadata fetched = client.getFileMetadata("drive-file-99");
        assertThat(fetched.sizeBytes()).isEqualTo(samplePayload.length);

        try (InputStream downloaded = client.openDownloadStream("drive-file-99")) {
            assertThat(downloaded.readAllBytes()).isEqualTo(samplePayload);
        }

        client.trashFile("drive-file-99");
    }

    @Test
    void translatesQuotaRateLimitAndNetworkErrorsCleanly() {
        AtomicInteger attemptCounter = new AtomicInteger();
        DriveHttpTransport errorTransport = new DriveHttpTransport() {
            @Override
            public DriveHttpResponse<String> sendString(HttpRequest request) throws IOException {
                String path = request.uri().getPath();
                if (path.equals("/oauth/token")) {
                    return jsonResponse(200, "{\"access_token\":\"tok\",\"expires_in\":3600}");
                }
                if (path.equals("/drive/v3/files")) {
                    return jsonResponse(403, "{\"error\":{\"errors\":[{\"reason\":\"storageQuotaExceeded\"}]}}");
                }
                if (path.equals("/upload/drive/v3/files")) {
                    int call = attemptCounter.incrementAndGet();
                    if (call == 1) {
                        return jsonResponse(429, "{\"error\":{\"errors\":[{\"reason\":\"rateLimitExceeded\"}]}}");
                    }
                    throw new IOException("Simulated network drop");
                }
                return jsonResponse(500, "{}");
            }

            @Override
            public DriveHttpResponse<InputStream> sendStream(HttpRequest request) {
                return new DriveHttpResponse<>(503, HttpHeaders.of(Map.of(), (k, v) -> true), InputStream.nullInputStream());
            }
        };

        GoogleDriveProperties props = new GoogleDriveProperties();
        props.setEnabled(true);
        props.setClientId("cid");
        props.setClientSecret("csec");
        props.setRefreshToken("rtok");
        props.setMaxRetryAttempts(2);
        props.setTokenUri("https://drive.test/oauth/token");
        props.setApiBaseUrl("https://drive.test/drive/v3");
        props.setUploadBaseUrl("https://drive.test/upload/drive/v3");

        GoogleDriveRestClient client = new GoogleDriveRestClient(
            props,
            new ObjectMapper(),
            Clock.fixed(Instant.parse("2027-01-20T10:00:00Z"), ZoneOffset.UTC),
            errorTransport
        );

        assertThatThrownBy(() -> client.ensureTeamFolder("TH27-SIM-0001"))
            .isInstanceOf(DriveStorageException.class)
            .satisfies(ex -> assertThat(((DriveStorageException) ex).getHttpStatus()).isEqualTo(HttpStatus.INSUFFICIENT_STORAGE));

        assertThatThrownBy(() -> client.initiateResumableUpload("f1", "a.pdf", "application/pdf", 100))
            .isInstanceOf(DriveStorageException.class)
            .satisfies(ex -> {
                DriveStorageException dse = (DriveStorageException) ex;
                assertThat(dse.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                assertThat(dse.isRetryable()).isTrue();
            });
    }

    private static DriveHttpResponse<String> jsonResponse(int status, String body) {
        return new DriveHttpResponse<>(
            status,
            HttpHeaders.of(Map.of("Content-Type", List.of("application/json")), (k, v) -> true),
            body
        );
    }

    private static byte[] readPublisherBytes(HttpRequest request) {
        HttpRequest.BodyPublisher publisher = request.bodyPublisher().orElse(null);
        if (publisher == null) {
            return new byte[0];
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        CountDownLatch done = new CountDownLatch(1);
        publisher.subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer item) {
                byte[] arr = new byte[item.remaining()];
                item.get(arr);
                out.writeBytes(arr);
            }

            @Override
            public void onError(Throwable throwable) {
                done.countDown();
            }

            @Override
            public void onComplete() {
                done.countDown();
            }
        });
        try {
            done.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        return out.toByteArray();
    }
}
