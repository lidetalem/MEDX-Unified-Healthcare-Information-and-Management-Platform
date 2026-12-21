package com.mednexus.attachment;

import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.laboratory.LabOrder;
import com.mednexus.laboratory.LabOrderRepository;
import com.mednexus.laboratory.LabOrderStatus;
import com.mednexus.radiology.RadiologyOrder;
import com.mednexus.radiology.RadiologyOrderRepository;
import com.mednexus.radiology.RadiologyStatus;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Result reports and diagnostic images, stored on disk and described in the database. */
@Service
public class AttachmentService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "application/pdf", "image/png", "image/jpeg", "image/gif", "image/webp",
            "application/dicom", "application/octet-stream", "text/plain");
    private static final Set<Role> LAB_UPLOADERS = EnumSet.of(Role.LAB_TECHNICIAN);
    private static final Set<Role> RADIOLOGY_UPLOADERS = EnumSet.of(Role.RADIOLOGY_TECHNICIAN, Role.RADIOLOGIST);

    private final AttachmentRepository repository;
    private final LabOrderRepository labOrderRepository;
    private final RadiologyOrderRepository radiologyOrderRepository;
    private final UserRepository userRepository;
    private final Path root;

    public AttachmentService(AttachmentRepository repository, LabOrderRepository labOrderRepository,
                             RadiologyOrderRepository radiologyOrderRepository, UserRepository userRepository,
                             @Value("${app.storage.dir:uploads}") String storageDir) {
        this.repository = repository;
        this.labOrderRepository = labOrderRepository;
        this.radiologyOrderRepository = radiologyOrderRepository;
        this.userRepository = userRepository;
        this.root = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    // ------------------------------------------------------------ upload / list

    @Transactional
    public AttachmentDto.Response upload(OwnerType type, Long ownerId, MultipartFile file) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        requireUploader(type, p.role());
        requireOpenOwner(type, ownerId, iid);

        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a file to upload");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        if (!ALLOWED_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only PDF, image, DICOM and text files are allowed");
        }

        String key = iid + "-" + UUID.randomUUID();
        try {
            Files.createDirectories(root);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, root.resolve(key), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The file could not be stored");
        }

        Attachment a = new Attachment();
        a.setInstitutionId(iid);
        a.setOwnerType(type);
        a.setOwnerId(ownerId);
        a.setFileName(cleanName(file.getOriginalFilename()));
        a.setContentType(contentType);
        a.setSizeBytes(file.getSize());
        a.setStorageKey(key);
        a.setUploadedBy(p.userId());
        return toResponses(List.of(repository.save(a))).get(0);
    }

    @Transactional(readOnly = true)
    public List<AttachmentDto.Response> list(OwnerType type, Long ownerId) {
        Long iid = tenantId(CurrentUser.get());
        requireOwnerExists(type, ownerId, iid);
        return toResponses(repository.findByOwnerTypeAndOwnerIdAndInstitutionIdOrderByIdAsc(type, ownerId, iid));
    }

    // ------------------------------------------------------------ download / delete

    public record Download(Resource resource, String fileName, String contentType) {}

    @Transactional(readOnly = true)
    public Download download(Long id) {
        Attachment a = find(id, tenantId(CurrentUser.get()));
        Path file = root.resolve(a.getStorageKey()).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) {
            throw new ResourceNotFoundException("File", id);
        }
        return new Download(new FileSystemResource(file), a.getFileName(), a.getContentType());
    }

    @Transactional
    public void delete(Long id) {
        AuthPrincipal p = CurrentUser.get();
        Attachment a = find(id, tenantId(p));
        if (!a.getUploadedBy().equals(p.userId()) && p.role() != Role.INSTITUTION_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the person who uploaded the file can remove it");
        }
        if (a.getOwnerType() == OwnerType.RADIOLOGY_ORDER) {
            radiologyOrderRepository.findByIdAndInstitutionId(a.getOwnerId(), a.getInstitutionId()).ifPresent(o -> {
                if (o.getStatus() == RadiologyStatus.REPORTED) {
                    throw new ApiException(HttpStatus.CONFLICT, "Images of a reported study cannot be removed");
                }
            });
        }
        repository.delete(a);
        try {
            Files.deleteIfExists(root.resolve(a.getStorageKey()).normalize());
        } catch (IOException ignored) {
            // the database record is gone; a stray file is harmless
        }
    }

    // ------------------------------------------------------------ helpers

    private void requireUploader(OwnerType type, Role role) {
        boolean ok = type == OwnerType.LAB_ORDER ? LAB_UPLOADERS.contains(role) : RADIOLOGY_UPLOADERS.contains(role);
        if (!ok) throw new ApiException(HttpStatus.FORBIDDEN, "You cannot upload files here");
    }

    private void requireOwnerExists(OwnerType type, Long ownerId, Long iid) {
        boolean exists = type == OwnerType.LAB_ORDER
                ? labOrderRepository.findByIdAndInstitutionId(ownerId, iid).isPresent()
                : radiologyOrderRepository.findByIdAndInstitutionId(ownerId, iid).isPresent();
        if (!exists) throw new ResourceNotFoundException("Order", ownerId);
    }

    /** Files can be attached while the order is active, or after a lab result is in (supporting report). */
    private void requireOpenOwner(OwnerType type, Long ownerId, Long iid) {
        if (type == OwnerType.LAB_ORDER) {
            LabOrder o = labOrderRepository.findByIdAndInstitutionId(ownerId, iid)
                    .orElseThrow(() -> new ResourceNotFoundException("Lab order", ownerId));
            if (o.getStatus() == LabOrderStatus.CANCELLED) {
                throw new ApiException(HttpStatus.CONFLICT, "This order was cancelled");
            }
        } else {
            RadiologyOrder o = radiologyOrderRepository.findByIdAndInstitutionId(ownerId, iid)
                    .orElseThrow(() -> new ResourceNotFoundException("Radiology order", ownerId));
            if (o.getStatus() == RadiologyStatus.CANCELLED || o.getStatus() == RadiologyStatus.REPORTED) {
                throw new ApiException(HttpStatus.CONFLICT, "Files can no longer be added to this study");
            }
        }
    }

    private Attachment find(Long id, Long iid) {
        return repository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("File", id));
    }

    private String cleanName(String original) {
        String name = original == null ? "file" : Paths.get(original).getFileName().toString();
        name = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        if (name.isEmpty()) name = "file";
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private List<AttachmentDto.Response> toResponses(List<Attachment> list) {
        Map<Long, String> users = userRepository
                .findAllById(list.stream().map(Attachment::getUploadedBy).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        return list.stream().map(a -> new AttachmentDto.Response(a.getId(), a.getOwnerType(), a.getOwnerId(),
                a.getFileName(), a.getContentType(), a.getSizeBytes(), users.get(a.getUploadedBy()),
                a.getCreatedAt())).toList();
    }
}
