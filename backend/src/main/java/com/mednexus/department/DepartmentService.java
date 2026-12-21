package com.mednexus.department;

import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository repository;

    @Transactional(readOnly = true)
    public List<DepartmentDto.Response> list(boolean includeInactive) {
        Long iid = tenantId();
        return (includeInactive ? repository.findByInstitutionIdOrderByNameAsc(iid)
                : repository.findByInstitutionIdAndActiveTrueOrderByNameAsc(iid))
                .stream().map(DepartmentDto.Response::from).toList();
    }

    @Transactional
    public DepartmentDto.Response create(DepartmentDto.Request req) {
        Long iid = tenantId();
        String name = req.name().trim();
        if (repository.existsByInstitutionIdAndNameIgnoreCase(iid, name)) {
            throw new ApiException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
        Department d = new Department();
        d.setInstitutionId(iid);
        d.setName(name);
        return DepartmentDto.Response.from(repository.save(d));
    }

    @Transactional
    public DepartmentDto.Response update(Long id, DepartmentDto.Request req) {
        Long iid = tenantId();
        Department d = find(id, iid);
        String name = req.name().trim();
        if (repository.existsByInstitutionIdAndNameIgnoreCaseAndIdNot(iid, name, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "A department with this name already exists");
        }
        d.setName(name);
        return DepartmentDto.Response.from(repository.save(d));
    }

    @Transactional
    public DepartmentDto.Response setActive(Long id, boolean active) {
        Department d = find(id, tenantId());
        d.setActive(active);
        return DepartmentDto.Response.from(repository.save(d));
    }

    private Department find(Long id, Long iid) {
        return repository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id));
    }

    private Long tenantId() {
        Long id = CurrentUser.institutionId();
        if (id == null) throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        return id;
    }
}
