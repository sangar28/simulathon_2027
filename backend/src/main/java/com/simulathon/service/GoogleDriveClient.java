package com.simulathon.service;

import java.io.InputStream;
import java.util.List;

/**
 * Abstraction for private backend-managed Google Drive file operations.
 */
public interface GoogleDriveClient {

    boolean isConfigured();

    String ensureTeamFolder(String teamRegistrationId);

    String initiateResumableUpload(
        String parentFolderId,
        String filename,
        String mimeType,
        long totalSizeBytes
    );

    DriveUploadChunkResult uploadChunk(
        String resumableSessionUri,
        byte[] chunkData,
        int chunkLength,
        long offset,
        long totalSizeBytes
    );

    DriveUploadChunkResult queryUploadProgress(String resumableSessionUri, long totalSizeBytes);

    DriveFileMetadata getFileMetadata(String driveFileId);

    InputStream openDownloadStream(String driveFileId);

    void trashFile(String driveFileId);

    record DriveFileMetadata(
        String id,
        String name,
        String mimeType,
        Long sizeBytes,
        String md5Checksum,
        String ownerEmail,
        List<String> parents,
        boolean trashed
    ) {
    }

    record DriveUploadChunkResult(
        boolean completed,
        long confirmedBytes,
        DriveFileMetadata fileMetadata
    ) {
    }
}
