package com.mednexus.audit;

import com.mednexus.common.PageResponse;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Security monitoring: Super Admin sees the whole platform, an Institution Admin only their institution. */
@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','INSTITUTION_ADMIN')")
@RequiredArgsConstructor
public class AuditController {

    private final AuditLogRepository repository;

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<AuditDto.Response> list(
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        AuthPrincipal p = CurrentUser.get();
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (!p.isSuperAdmin()) ps.add(cb.equal(root.get("institutionId"), p.institutionId()));
            if (action != null && !action.isBlank()) ps.add(cb.equal(root.get("action"), action));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(repository.findAll(spec, pageable).map(AuditDto.Response::from));
    }

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public AuditDto.Summary summary() {
        AuthPrincipal p = CurrentUser.get();
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        if (p.isSuperAdmin()) {
            return new AuditDto.Summary(repository.countByCreatedAtAfter(since),
                    repository.countByActionAndCreatedAtAfter(AuditService.LOGIN_FAILED, since),
                    repository.countByActionAndCreatedAtAfter(AuditService.SHARED_RECORDS_VIEWED, since));
        }
        Long iid = p.institutionId();
        return new AuditDto.Summary(repository.countByInstitutionIdAndCreatedAtAfter(iid, since),
                repository.countByInstitutionIdAndActionAndCreatedAtAfter(iid, AuditService.LOGIN_FAILED, since),
                repository.countByInstitutionIdAndActionAndCreatedAtAfter(iid, AuditService.SHARED_RECORDS_VIEWED, since));
    }
}
