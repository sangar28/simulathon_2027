package com.simulathon.dto;

public record InitiateRound2UploadResponse(
    Round2SubmissionFileDto file,
    long chunkSizeBytes,
    long confirmedBytes,
    int activeFileCount,
    int remainingFileSlots
) {
}
