package com.mednexus.attachment;

import java.time.LocalDateTime;

public final class AttachmentDto {

    private AttachmentDto() {}

    public record Response(Long id, OwnerType ownerType, Long ownerId, String fileName, String contentType,
                           long sizeBytes, String uploadedByName, LocalDateTime uploadedAt) {}
}
