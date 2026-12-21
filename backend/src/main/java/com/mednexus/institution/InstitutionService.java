package com.mednexus.institution;

import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.notification.NotificationService;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InstitutionService {

    private final InstitutionRepository repository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public List<InstitutionDto.Response> list() {
        return repository.findAll(Sort.by("name")).stream().map(InstitutionDto.Response::from).toList();
    }

    @Transactional(readOnly = true)
    public InstitutionDto.Response get(Long id) {
        return InstitutionDto.Response.from(find(id));
    }

    @Transactional
    public InstitutionDto.Response create(InstitutionDto.Request req) {
        String license = blankToNull(req.licenseNo());
        if (license != null && repository.existsByLicenseNo(license)) {
            throw new ApiException(HttpStatus.CONFLICT, "License number already registered");
        }
        Institution i = new Institution();
        apply(i, req, license);
        return InstitutionDto.Response.from(repository.save(i));
    }

    @Transactional
    public InstitutionDto.Response update(Long id, InstitutionDto.Request req) {
        Institution i = find(id);
        String license = blankToNull(req.licenseNo());
        if (license != null && repository.existsByLicenseNoAndIdNot(license, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "License number already registered");
        }
        apply(i, req, license);
        return InstitutionDto.Response.from(repository.save(i));
    }

    @Transactional
    public InstitutionDto.Response setActive(Long id, boolean active) {
        Institution i = find(id);
        i.setActive(active);
        return InstitutionDto.Response.from(repository.save(i));
    }

    /** Public self-registration. The institution and its administrator stay disabled until a Super Admin approves. */
    @Transactional
    public InstitutionDto.Response register(InstitutionDto.RegisterRequest req) {
        String license = req.licenseNo().trim();
        if (repository.existsByLicenseNo(license)) {
            throw new ApiException(HttpStatus.CONFLICT, "This license number is already registered");
        }
        String username = req.adminUsername().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        Institution i = new Institution();
        i.setName(req.name().trim());
        i.setType(blankToNull(req.type()));
        i.setRegion(blankToNull(req.region()));
        i.setCity(blankToNull(req.city()));
        i.setPhone(blankToNull(req.phone()));
        i.setLicenseNo(license);
        i.setContactEmail(req.contactEmail().trim());
        i.setStatus(InstitutionStatus.PENDING);
        i.setActive(false);
        i = repository.save(i);

        AppUser admin = new AppUser();
        admin.setInstitutionId(i.getId());
        admin.setUsername(username);
        admin.setEmail(req.contactEmail().trim());
        admin.setPassword(passwordEncoder.encode(req.adminPassword()));
        admin.setFullName(req.adminFullName().trim());
        admin.setRole(Role.INSTITUTION_ADMIN);
        admin.setActive(false);
        userRepository.save(admin);
        return InstitutionDto.Response.from(i);
    }

    @Transactional
    public InstitutionDto.Response approve(Long id) {
        Institution i = find(id);
        if (i.getStatus() == InstitutionStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "This institution is already approved");
        }
        i.setStatus(InstitutionStatus.APPROVED);
        i.setActive(true);
        repository.save(i);
        for (AppUser u : userRepository.findByInstitutionIdOrderByFullNameAsc(id)) {
            if (u.getRole() == Role.INSTITUTION_ADMIN && !u.isActive()) {
                u.setActive(true);
                userRepository.save(u);
                notificationService.notifyUser(u.getId(), "INSTITUTION", "Institution approved",
                        i.getName() + " is now an active member of the MedNexus network.", "/dashboard");
            }
        }
        return InstitutionDto.Response.from(i);
    }

    @Transactional
    public InstitutionDto.Response reject(Long id) {
        Institution i = find(id);
        if (i.getStatus() == InstitutionStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "An approved institution cannot be rejected; deactivate it instead");
        }
        i.setStatus(InstitutionStatus.REJECTED);
        i.setActive(false);
        return InstitutionDto.Response.from(repository.save(i));
    }

    private Institution find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Institution", id));
    }

    private void apply(Institution i, InstitutionDto.Request r, String license) {
        i.setName(r.name().trim());
        i.setType(blankToNull(r.type()));
        i.setRegion(blankToNull(r.region()));
        i.setCity(blankToNull(r.city()));
        i.setPhone(blankToNull(r.phone()));
        i.setLicenseNo(license);
        i.setContactEmail(blankToNull(r.contactEmail()));
        if (r.consultationFee() != null) i.setConsultationFee(r.consultationFee());
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}