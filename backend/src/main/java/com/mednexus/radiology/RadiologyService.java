package com.mednexus.radiology;

import com.mednexus.attachment.AttachmentRepository;
import com.mednexus.attachment.OwnerType;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.clinical.EncounterStatus;
import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.laboratory.LabPriority;
import com.mednexus.notification.NotificationService;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mednexus.radiology.RadiologyStatus.*;

@Service
@RequiredArgsConstructor
public class RadiologyService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    private static final List<RadiologyStatus> PENDING = List.of(ORDERED, SCHEDULED, PERFORMED);
    private static final List<RadiologyStatus> BEFORE_EXAM = List.of(ORDERED, SCHEDULED);

    private record Seed(String name, Modality modality) {}

    private static final List<Seed> DEFAULT_EXAMS = List.of(
            new Seed("Chest X-ray (PA)", Modality.XRAY),
            new Seed("Abdominal X-ray", Modality.XRAY),
            new Seed("Limb X-ray", Modality.XRAY),
            new Seed("Spine X-ray", Modality.XRAY),
            new Seed("CT head", Modality.CT),
            new Seed("CT chest", Modality.CT),
            new Seed("CT abdomen and pelvis", Modality.CT),
            new Seed("MRI brain", Modality.MRI),
            new Seed("MRI spine", Modality.MRI),
            new Seed("Abdominal ultrasound", Modality.ULTRASOUND),
            new Seed("Obstetric ultrasound", Modality.ULTRASOUND));

    private final RadiologyExamRepository examRepository;
    private final RadiologyOrderRepository orderRepository;
    private final AttachmentRepository attachmentRepository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    // ================================================================ catalog

    @Transactional(readOnly = true)
    public List<RadiologyDto.ExamResponse> listExams(boolean includeInactive) {
        Long iid = tenantId(CurrentUser.get());
        return (includeInactive ? examRepository.findByInstitutionIdOrderByModalityAscNameAsc(iid)
                : examRepository.findByInstitutionIdAndActiveTrueOrderByModalityAscNameAsc(iid))
                .stream().map(RadiologyDto.ExamResponse::from).toList();
    }

    @Transactional
    public RadiologyDto.ExamResponse createExam(RadiologyDto.ExamRequest req) {
        Long iid = tenantId(CurrentUser.get());
        String name = req.name().trim();
        if (examRepository.existsByInstitutionIdAndNameIgnoreCase(iid, name)) {
            throw new ApiException(HttpStatus.CONFLICT, "An examination with this name already exists");
        }
        RadiologyExam e = new RadiologyExam();
        e.setInstitutionId(iid);
        e.setName(name);
        e.setModality(req.modality());
        e.setPrice(req.price());
        return RadiologyDto.ExamResponse.from(examRepository.save(e));
    }

    @Transactional
    public RadiologyDto.ExamResponse updateExam(Long id, RadiologyDto.ExamRequest req) {
        Long iid = tenantId(CurrentUser.get());
        RadiologyExam e = findExam(id, iid);
        String name = req.name().trim();
        if (examRepository.existsByInstitutionIdAndNameIgnoreCaseAndIdNot(iid, name, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "An examination with this name already exists");
        }
        e.setName(name);
        e.setModality(req.modality());
        e.setPrice(req.price());
        return RadiologyDto.ExamResponse.from(examRepository.save(e));
    }

    @Transactional
    public RadiologyDto.ExamResponse setExamActive(Long id, boolean active) {
        RadiologyExam e = findExam(id, tenantId(CurrentUser.get()));
        e.setActive(active);
        return RadiologyDto.ExamResponse.from(examRepository.save(e));
    }

    @Transactional
    public Map<String, Integer> seedDefaults() {
        Long iid = tenantId(CurrentUser.get());
        int added = 0;
        for (Seed s : DEFAULT_EXAMS) {
            if (examRepository.existsByInstitutionIdAndNameIgnoreCase(iid, s.name())) continue;
            RadiologyExam e = new RadiologyExam();
            e.setInstitutionId(iid);
            e.setName(s.name());
            e.setModality(s.modality());
            examRepository.save(e);
            added++;
        }
        return Map.of("added", added);
    }

    // ================================================================ order queries

    @Transactional(readOnly = true)
    public PageResponse<RadiologyDto.OrderResponse> list(Long encounterId, Long patientId, RadiologyStatus status,
                                                         boolean pending, int page, int size) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Long orderedByFilter = (p.role() == Role.DOCTOR && encounterId == null && patientId == null)
                ? p.userId() : null;

        Specification<RadiologyOrder> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("institutionId"), iid));
            if (encounterId != null) ps.add(cb.equal(root.get("encounterId"), encounterId));
            if (patientId != null) ps.add(cb.equal(root.get("patientId"), patientId));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (pending) ps.add(root.get("status").in(PENDING));
            if (orderedByFilter != null) ps.add(cb.equal(root.get("orderedBy"), orderedByFilter));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Sort sort = (encounterId != null || patientId != null)
                ? Sort.by(Sort.Direction.DESC, "orderedAt").and(Sort.by(Sort.Direction.DESC, "id"))
                : Sort.by(Sort.Direction.DESC, "priority").and(Sort.by(Sort.Direction.ASC, "orderedAt"));
        Page<RadiologyOrder> result = orderRepository.findAll(spec, PageRequest.of(page, size, sort));
        return new PageResponse<>(toResponses(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public RadiologyDto.OrderResponse get(Long id) {
        return toResponses(List.of(findOrder(id, tenantId(CurrentUser.get())))).get(0);
    }

    // ================================================================ order commands

    @Transactional
    public RadiologyDto.OrderResponse create(RadiologyDto.OrderRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Encounter enc = encounterRepository.findByIdAndInstitutionId(req.encounterId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", req.encounterId()));
        if (enc.getStatus() != EncounterStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Imaging can only be requested during an open consultation");
        }
        if (!enc.getDoctorId().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the assigned doctor can request imaging");
        }
        RadiologyExam exam = findExam(req.examId(), iid);
        if (!exam.isActive()) throw new ApiException(HttpStatus.BAD_REQUEST, "This examination is not available");

        RadiologyOrder o = new RadiologyOrder();
        o.setInstitutionId(iid);
        o.setEncounterId(enc.getId());
        o.setPatientId(enc.getPatientId());
        o.setExamId(exam.getId());
        o.setExamName(exam.getName());
        o.setModality(exam.getModality());
        o.setPrice(exam.getPrice());
        o.setBodyPart(req.bodyPart().trim());
        o.setClinicalReason(req.clinicalReason().trim());
        o.setPriority(req.priority() == null ? LabPriority.ROUTINE : req.priority());
        o.setStatus(ORDERED);
        o.setOrderedBy(p.userId());
        o.setOrderedAt(now());
        o = orderRepository.save(o);

        notificationService.notifyRoles(iid, List.of(Role.RADIOLOGY_TECHNICIAN), "RADIOLOGY",
                "New imaging request", exam.getName() + " (" + o.getBodyPart() + ")"
                        + (o.getPriority() == LabPriority.URGENT ? " - URGENT" : ""), "/radiology");
        return toResponses(List.of(o)).get(0);
    }

    @Transactional
    public RadiologyDto.OrderResponse schedule(Long id, RadiologyDto.ScheduleRequest req) {
        Long iid = tenantId(CurrentUser.get());
        RadiologyOrder o = findOrder(id, iid);
        if (!BEFORE_EXAM.contains(o.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only orders waiting for the examination can be scheduled");
        }
        if (req.scheduledAt().isBefore(now().minusMinutes(5))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The appointment cannot be in the past");
        }
        o.setScheduledAt(req.scheduledAt().withNano(0));
        o.setStatus(SCHEDULED);
        RadiologyOrder saved = orderRepository.save(o);
        patientRepository.findById(saved.getPatientId()).ifPresent(pt ->
                notificationService.notifyPatient(pt.getGlobalPatientId(), "RADIOLOGY", "Imaging appointment",
                        "Your " + saved.getExamName() + " is scheduled for " + display(saved.getScheduledAt()) + ".",
                        "/my"));
        return toResponses(List.of(saved)).get(0);
    }

    /** The technician has examined the patient. At least one image must be uploaded first. */
    @Transactional
    public RadiologyDto.OrderResponse perform(Long id, RadiologyDto.PerformRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        RadiologyOrder o = findOrder(id, iid);
        if (!BEFORE_EXAM.contains(o.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "This examination is already done or closed");
        }
        if (attachmentRepository.countByOwnerTypeAndOwnerId(OwnerType.RADIOLOGY_ORDER, o.getId()) == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload at least one image before completing the examination");
        }
        o.setStatus(PERFORMED);
        o.setPerformedAt(now());
        o.setPerformedBy(p.userId());
        o.setTechniqueNotes(req == null || req.techniqueNotes() == null || req.techniqueNotes().isBlank()
                ? null : req.techniqueNotes().trim());
        o = orderRepository.save(o);
        notificationService.notifyRoles(iid, List.of(Role.RADIOLOGIST), "RADIOLOGY", "Images ready for reporting",
                o.getExamName() + " (" + o.getBodyPart() + ")", "/radiology");
        return toResponses(List.of(o)).get(0);
    }

    @Transactional
    public RadiologyDto.OrderResponse report(Long id, RadiologyDto.ReportRequest req) {
        AuthPrincipal p = CurrentUser.get();
        RadiologyOrder o = findOrder(id, tenantId(p));
        if (o.getStatus() != PERFORMED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only examinations with uploaded images can be reported");
        }
        o.setFindings(req.findings().trim());
        o.setImpression(req.impression().trim());
        o.setReportedAt(now());
        o.setReportedBy(p.userId());
        o.setStatus(REPORTED);
        o = orderRepository.save(o);

        RadiologyDto.OrderResponse out = toResponses(List.of(o)).get(0);
        notificationService.notifyUser(o.getOrderedBy(), "RADIOLOGY", "Radiology report ready",
                o.getExamName() + " for " + out.patientName() + " has been reported.",
                "/encounters/" + o.getEncounterId());
        RadiologyOrder done = o;
        patientRepository.findById(o.getPatientId()).ifPresent(pt ->
                notificationService.notifyPatient(pt.getGlobalPatientId(), "RADIOLOGY", "New imaging report",
                        "The report of your " + done.getExamName() + " is available.", "/my/records"));
        return out;
    }

    @Transactional
    public RadiologyDto.OrderResponse cancel(Long id, String reason) {
        AuthPrincipal p = CurrentUser.get();
        RadiologyOrder o = findOrder(id, tenantId(p));
        if (!PENDING.contains(o.getStatus()) || o.getStatus() == PERFORMED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only orders waiting for the examination can be cancelled");
        }
        boolean owner = p.role() == Role.DOCTOR && o.getOrderedBy().equals(p.userId());
        boolean staff = p.role() == Role.RADIOLOGY_TECHNICIAN || p.role() == Role.RADIOLOGIST;
        if (!owner && !staff) throw new ApiException(HttpStatus.FORBIDDEN, "You cannot cancel this order");
        o.setStatus(CANCELLED);
        o.setCancelReason(reason == null || reason.isBlank() ? null : reason.trim());
        return toResponses(List.of(orderRepository.save(o))).get(0);
    }

    // ================================================================ helpers

    private String display(LocalDateTime t) {
        return t.toLocalDate() + " " + t.toLocalTime().withSecond(0);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CLINIC_ZONE).withNano(0);
    }

    private RadiologyExam findExam(Long id, Long iid) {
        return examRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Examination", id));
    }

    private RadiologyOrder findOrder(Long id, Long iid) {
        return orderRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Radiology order", id));
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private List<RadiologyDto.OrderResponse> toResponses(List<RadiologyOrder> orders) {
        if (orders.isEmpty()) return List.of();
        Map<Long, Patient> patients = patientRepository
                .findAllById(orders.stream().map(RadiologyOrder::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Set<Long> userIds = new HashSet<>();
        for (RadiologyOrder o : orders) {
            userIds.add(o.getOrderedBy());
            if (o.getPerformedBy() != null) userIds.add(o.getPerformedBy());
            if (o.getReportedBy() != null) userIds.add(o.getReportedBy());
        }
        Map<Long, String> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));

        return orders.stream().map(o -> {
            Patient pt = patients.get(o.getPatientId());
            return new RadiologyDto.OrderResponse(o.getId(), o.getEncounterId(), o.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(),
                    o.getExamId(), o.getExamName(), o.getModality(), o.getBodyPart(), o.getClinicalReason(),
                    o.getPriority(), o.getStatus(), o.getCancelReason(),
                    o.getOrderedBy(), users.get(o.getOrderedBy()), o.getOrderedAt(), o.getScheduledAt(),
                    o.getPerformedAt(), o.getPerformedBy() == null ? null : users.get(o.getPerformedBy()),
                    o.getTechniqueNotes(), o.getFindings(), o.getImpression(), o.getReportedAt(),
                    o.getReportedBy() == null ? null : users.get(o.getReportedBy()),
                    attachmentRepository.countByOwnerTypeAndOwnerId(OwnerType.RADIOLOGY_ORDER, o.getId()));
        }).toList();
    }
}
