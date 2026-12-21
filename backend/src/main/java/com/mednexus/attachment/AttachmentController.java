package com.mednexus.attachment;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private static final String VIEW =
            "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE','LAB_TECHNICIAN','RADIOLOGY_TECHNICIAN','RADIOLOGIST')";
    private static final String UPLOAD = "hasAnyRole('LAB_TECHNICIAN','RADIOLOGY_TECHNICIAN','RADIOLOGIST')";

    private final AttachmentService service;

    @GetMapping
    @PreAuthorize(VIEW)
    public List<AttachmentDto.Response> list(@RequestParam OwnerType ownerType, @RequestParam Long ownerId) {
        return service.list(ownerType, ownerId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(UPLOAD)
    @ResponseStatus(HttpStatus.CREATED)
    public AttachmentDto.Response upload(@RequestParam OwnerType ownerType, @RequestParam Long ownerId,
                                         @RequestPart("file") MultipartFile file) {
        return service.upload(ownerType, ownerId, file);
    }

    @GetMapping("/{id}/download")
    @PreAuthorize(VIEW)
    public ResponseEntity<org.springframework.core.io.Resource> download(@PathVariable Long id) {
        AttachmentService.Download d = service.download(id);
        MediaType type;
        try {
            type = MediaType.parseMediaType(d.contentType());
        } catch (Exception ex) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(d.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(d.resource());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(UPLOAD + " or hasRole('INSTITUTION_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
