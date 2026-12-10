package com.simulathon.dto;

public record UploadChunkResponse(
    Round2SubmissionFileDto file,
    long confirmedBytes,
    boolean driveUploadCompleted,
    long chunkSizeBytes
) {
}
