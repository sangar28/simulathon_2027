package com.simulathon.entity;

public enum SubmissionFileUploadStatus {
    PENDING_UPLOAD,
    UPLOADING,
    UPLOADED,
    FAILED,
    CANCELLED,
    DELETED,
    REPLACED;

    public boolean consumesActiveSlot() {
        return this == PENDING_UPLOAD || this == UPLOADING || this == UPLOADED;
    }

    public boolean isInProgress() {
        return this == PENDING_UPLOAD || this == UPLOADING;
    }
}
