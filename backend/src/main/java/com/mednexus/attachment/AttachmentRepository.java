package com.mednexus.attachment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    Optional<Attachment> findByIdAndInstitutionId(Long id, Long institutionId);

    List<Attachment> findByOwnerTypeAndOwnerIdAndInstitutionIdOrderByIdAsc(OwnerType type, Long ownerId, Long institutionId);

    long countByOwnerTypeAndOwnerId(OwnerType type, Long ownerId);

    List<Attachment> findByOwnerTypeAndOwnerIdIn(OwnerType type, Collection<Long> ownerIds);
}
