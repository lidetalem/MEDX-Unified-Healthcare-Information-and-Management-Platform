package com.mednexus.queue;

import com.mednexus.billing.ChargeService;
import com.mednexus.appointment.Appointment;
import com.mednexus.appointment.AppointmentRepository;
import com.mednexus.appointment.AppointmentStatus;
import com.mednexus.clinical.ClinicalDto;
import com.mednexus.clinical.ClinicalService;
import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.department.Department;
import com.mednexus.department.DepartmentRepository;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mednexus.queue.QueueStatus.*;

/** Daily waiting lists: reception puts patients in a doctor's queue, the doctor calls them in. */
@Service
@RequiredArgsConstructor
public class QueueService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    private static final List<QueueStatus> ACTIVE = List.of(WAITING, CALLED, IN_CONSULTATION);
    private static final List<QueueStatus> OPEN = List.of(WAITING, CALLED);
    private static final Comparator<QueueEntry> ORDER = Comparator
            .comparingInt((QueueEntry q) -> q.getPriority() == QueuePriority.EMERGENCY ? 0 : 1)
            .thenComparingInt(QueueEntry::getTicketNumber);

    private final QueueEntryRepository repository;
    private final PatientRepository patientRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;
    private final InstitutionRepository institutionRepository;
    private final ClinicalService clinicalService;
    private final NotificationService notificationService;
    private final ChargeService chargeService;

    // ================================================================ queries

    @Transactional(readOnly = true)
    public List<QueueDto.Response> list(Long departmentId, Long doctorId, boolean activeOnly) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        LocalDate today = today();
        Long doctorFilter = (p.role() == Role.DOCTOR && doctorId == null) ? p.userId() : doctorId;

        Specification<QueueEntry> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("institutionId"), iid));
            ps.add(cb.equal(root.get("queueDate"), today));
            if (departmentId != null) ps.add(cb.equal(root.get("departmentId"), departmentId));
            if (doctorFilter != null) ps.add(cb.equal(root.get("doctorId"), doctorFilter));
            if (activeOnly) ps.add(root.get("status").in(ACTIVE));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        List<QueueEntry> entries = new ArrayList<>(repository.findAll(spec, Sort.by("ticketNumber")));
        entries.sort(ORDER);
        return toResponses(entries);
    }

    @Transactional(readOnly = true)
    public List<QueueDto.DoctorOption> doctors(Long departmentId) {
        Long iid = tenantId(CurrentUser.get());
        LocalDate today = today();
        return userRepository.findByInstitutionIdAndRoleAndActiveTrueOrderByFullNameAsc(iid, Role.DOCTOR).stream()
                .filter(d -> departmentId == null || d.getDepartmentId() == null
                        || d.getDepartmentId().equals(departmentId))
                .map(d -> new QueueDto.DoctorOption(d.getId(), d.getFullName(), d.getDepartmentId(),
                        repository.findByInstitutionIdAndDoctorIdAndQueueDateAndStatusIn(iid, d.getId(), today,
                                List.of(WAITING)).size()))
                .toList();
    }

    /** Today's open tickets of the given patient records (any institution), with the people ahead in line. */
    @Transactional(readOnly = true)
    public List<QueueDto.TicketResponse> activeTicketsFor(Collection<Long> patientIds) {
        if (patientIds.isEmpty()) return List.of();
        LocalDate today = today();
        List<QueueEntry> entries = repository.findByPatientIdInAndQueueDateAndStatusIn(patientIds, today, ACTIVE);
        if (entries.isEmpty()) return List.of();

        Map<Long, String> institutions = institutionRepository
                .findAllById(entries.stream().map(QueueEntry::getInstitutionId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Institution::getId, Institution::getName));
        Map<Long, String> departments = departmentRepository
                .findAllById(entries.stream().map(QueueEntry::getDepartmentId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Department::getId, Department::getName));
        Map<Long, String> doctors = userRepository
                .findAllById(entries.stream().map(QueueEntry::getDoctorId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));

        return entries.stream().map(q -> new QueueDto.TicketResponse(q.getId(),
                institutions.get(q.getInstitutionId()), departments.get(q.getDepartmentId()),
                doctors.get(q.getDoctorId()),
                QueueDto.ticketLabel(departments.get(q.getDepartmentId()), q.getTicketNumber()),
                q.getStatus(), q.getPriority(), aheadOf(q))).toList();
    }

    // ================================================================ reception commands

    @Transactional
    public QueueDto.Response join(QueueDto.JoinRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);

        Patient patient = patientRepository.findByIdAndInstitutionId(req.patientId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", req.patientId()));
        if (!patient.isActive()) throw new ApiException(HttpStatus.BAD_REQUEST, "This patient is inactive");
        Department dept = activeDepartment(req.departmentId(), iid);
        AppUser doctor = doctorOf(req.doctorId(), iid, dept.getId());

        Long appointmentId = null;
        if (req.appointmentId() != null) {
            Appointment a = appointmentRepository.findByIdAndInstitutionId(req.appointmentId(), iid)
                    .orElseThrow(() -> new ResourceNotFoundException("Appointment", req.appointmentId()));
            if (!a.getPatientId().equals(patient.getId()) || !a.getDoctorId().equals(doctor.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "The appointment does not match this patient and doctor");
            }
            if (a.getStatus() == AppointmentStatus.SCHEDULED) {
                a.setStatus(AppointmentStatus.CHECKED_IN);   // arriving at reception = checking in
                appointmentRepository.save(a);
            } else if (a.getStatus() != AppointmentStatus.CHECKED_IN) {
                throw new ApiException(HttpStatus.CONFLICT, "This appointment is closed");
            }
            appointmentId = a.getId();
        }

        LocalDate today = today();
        QueueEntry q = new QueueEntry();
        q.setInstitutionId(iid);
        q.setPatientId(patient.getId());
        q.setDepartmentId(dept.getId());
        q.setDoctorId(doctor.getId());
        q.setAppointmentId(appointmentId);
        q.setQueueDate(today);
        q.setTicketNumber(repository.nextTicket(iid, dept.getId(), today));
        q.setPriority(req.priority() == null ? QueuePriority.NORMAL : req.priority());
        q.setStatus(WAITING);
        q.setReason(blankToNull(req.reason()));
        q.setCreatedBy(p.userId());
        try {
            q = repository.saveAndFlush(q);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "This patient is already waiting in this department");
        }

        chargeService.postVisitFee(patient.getId());
        String ticket = QueueDto.ticketLabel(dept.getName(), q.getTicketNumber());
        notificationService.notifyUser(doctor.getId(), "QUEUE", "New patient in your queue",
                patient.getFirstName() + " " + patient.getLastName() + " (" + ticket + ")"
                        + (q.getPriority() == QueuePriority.EMERGENCY ? " - EMERGENCY" : ""), "/queue");
        notificationService.notifyPatient(patient.getGlobalPatientId(), "QUEUE", "Your queue number is " + ticket,
                "You are registered with " + doctor.getFullName() + " (" + dept.getName() + ").", "/my");
        return toResponses(List.of(q)).get(0);
    }

    @Transactional
    public QueueDto.Response transfer(Long id, QueueDto.TransferRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        QueueEntry q = find(id, iid);
        requireOpen(q);

        Long deptId = req.departmentId() == null ? q.getDepartmentId() : req.departmentId();
        Department dept = activeDepartment(deptId, iid);
        AppUser doctor = doctorOf(req.doctorId(), iid, dept.getId());

        if (!dept.getId().equals(q.getDepartmentId())) {
            q.setDepartmentId(dept.getId());
            q.setTicketNumber(repository.nextTicket(iid, dept.getId(), q.getQueueDate()));
        }
        q.setDoctorId(doctor.getId());
        q.setStatus(WAITING);
        q.setCalledAt(null);
        try {
            q = repository.saveAndFlush(q);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "This patient is already waiting in that department");
        }
        Patient patient = patientRepository.findById(q.getPatientId()).orElse(null);
        String ticket = QueueDto.ticketLabel(dept.getName(), q.getTicketNumber());
        notificationService.notifyUser(doctor.getId(), "QUEUE", "Patient transferred to you",
                (patient == null ? "A patient" : patient.getFirstName() + " " + patient.getLastName())
                        + " (" + ticket + ")", "/queue");
        if (patient != null) {
            notificationService.notifyPatient(patient.getGlobalPatientId(), "QUEUE",
                    "Your queue details changed", "New ticket " + ticket + " with " + doctor.getFullName() + ".", "/my");
        }
        return toResponses(List.of(q)).get(0);
    }

    @Transactional
    public QueueDto.Response setPriority(Long id, QueuePriority priority) {
        QueueEntry q = find(id, tenantId(CurrentUser.get()));
        if (q.getStatus() != WAITING) {
            throw new ApiException(HttpStatus.CONFLICT, "Only waiting patients can be re-prioritised");
        }
        q.setPriority(priority);
        return toResponses(List.of(repository.save(q))).get(0);
    }

    @Transactional
    public QueueDto.Response cancel(Long id) {
        QueueEntry q = find(id, tenantId(CurrentUser.get()));
        requireOpen(q);
        q.setStatus(CANCELLED);
        dropFeeIfGone(q);
        return toResponses(List.of(repository.save(q))).get(0);
    }

    @Transactional
    public QueueDto.Response noShow(Long id) {
        AuthPrincipal p = CurrentUser.get();
        QueueEntry q = find(id, tenantId(p));
        requireOpen(q);
        if (p.role() == Role.DOCTOR && !q.getDoctorId().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This patient is in another doctor's queue");
        }
        q.setStatus(NO_SHOW);
        dropFeeIfGone(q);
        return toResponses(List.of(repository.save(q))).get(0);
    }

    // ================================================================ doctor commands

    @Transactional
    public QueueDto.Response callNext() {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        QueueEntry next = repository.findByInstitutionIdAndDoctorIdAndQueueDateAndStatusIn(
                        iid, p.userId(), today(), List.of(WAITING)).stream().min(ORDER)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No patients are waiting"));
        return markCalled(next);
    }

    @Transactional
    public QueueDto.Response call(Long id) {
        AuthPrincipal p = CurrentUser.get();
        QueueEntry q = ownEntry(id, p);
        requireOpen(q);
        return markCalled(q);
    }

    /** Opens the consultation for a called patient and links it to the queue ticket. */
    @Transactional
    public QueueDto.Response start(Long id) {
        AuthPrincipal p = CurrentUser.get();
        QueueEntry q = ownEntry(id, p);
        if (q.getStatus() == IN_CONSULTATION && q.getEncounterId() != null) {
            return toResponses(List.of(q)).get(0);
        }
        requireOpen(q);
        ClinicalDto.Response enc = clinicalService.start(new ClinicalDto.StartRequest(q.getPatientId(), q.getAppointmentId()));
        q.setEncounterId(enc.id());
        q.setStatus(IN_CONSULTATION);
        return toResponses(List.of(repository.save(q))).get(0);
    }

    // ================================================================ helpers

    private QueueDto.Response markCalled(QueueEntry q) {
        q.setStatus(CALLED);
        q.setCalledAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
        q = repository.save(q);
        Patient patient = patientRepository.findById(q.getPatientId()).orElse(null);
        AppUser doctor = userRepository.findById(q.getDoctorId()).orElse(null);
        Department dept = departmentRepository.findById(q.getDepartmentId()).orElse(null);
        if (patient != null) {
            notificationService.notifyPatient(patient.getGlobalPatientId(), "QUEUE", "It is your turn",
                    "Please go to " + (doctor == null ? "your doctor" : doctor.getFullName()) + " now (ticket "
                            + QueueDto.ticketLabel(dept == null ? null : dept.getName(), q.getTicketNumber()) + ").",
                    "/my");
        }
        return toResponses(List.of(q)).get(0);
    }

    private QueueEntry ownEntry(Long id, AuthPrincipal p) {
        QueueEntry q = find(id, tenantId(p));
        if (!q.getDoctorId().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This patient is in another doctor's queue");
        }
        return q;
    }

    private void requireOpen(QueueEntry q) {
        if (!OPEN.contains(q.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "This queue entry is already closed");
        }
    }

    private QueueEntry find(Long id, Long iid) {
        return repository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Queue entry", id));
    }

    private Department activeDepartment(Long id, Long iid) {
        Department d = departmentRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id));
        if (!d.isActive()) throw new ApiException(HttpStatus.BAD_REQUEST, "This department is inactive");
        return d;
    }

    private AppUser doctorOf(Long doctorId, Long iid, Long departmentId) {
        AppUser d = userRepository.findById(doctorId)
                .filter(u -> iid.equals(u.getInstitutionId()) && u.getRole() == Role.DOCTOR && u.isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected doctor is not available"));
        if (d.getDepartmentId() != null && !d.getDepartmentId().equals(departmentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This doctor works in another department");
        }
        return d;
    }

    private int aheadOf(QueueEntry q) {
        if (q.getStatus() != WAITING) return 0;
        return (int) repository.findByInstitutionIdAndDoctorIdAndQueueDateAndStatusIn(
                        q.getInstitutionId(), q.getDoctorId(), q.getQueueDate(), List.of(WAITING)).stream()
                .filter(o -> ORDER.compare(o, q) < 0).count();
    }

    private List<QueueDto.Response> toResponses(List<QueueEntry> entries) {
        if (entries.isEmpty()) return List.of();
        Map<Long, Patient> patients = patientRepository
                .findAllById(entries.stream().map(QueueEntry::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, String> departments = departmentRepository
                .findAllById(entries.stream().map(QueueEntry::getDepartmentId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Department::getId, Department::getName));
        Map<Long, String> doctors = userRepository
                .findAllById(entries.stream().map(QueueEntry::getDoctorId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));

        return entries.stream().map(q -> {
            Patient pt = patients.get(q.getPatientId());
            String dept = departments.get(q.getDepartmentId());
            return new QueueDto.Response(q.getId(), q.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(),
                    q.getDepartmentId(), dept, q.getDoctorId(), doctors.get(q.getDoctorId()),
                    q.getAppointmentId(), q.getEncounterId(), q.getQueueDate(), q.getTicketNumber(),
                    QueueDto.ticketLabel(dept, q.getTicketNumber()), q.getPriority(), q.getStatus(),
                    q.getReason(), q.getCreatedAt(), q.getCalledAt(), aheadOf(q));
        }).toList();
    }

    private LocalDate today() {
        return LocalDate.now(CLINIC_ZONE);
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    /** A walk-in who leaves the queue should not keep an unpaid fee. */
    private void dropFeeIfGone(QueueEntry q) {
        if (q.getAppointmentId() != null) return;
        repository.flush();
        if (repository.findByPatientIdInAndQueueDateAndStatusIn(List.of(q.getPatientId()), today(), ACTIVE).isEmpty()) {
            chargeService.dropVisitFee(q.getPatientId(), "Left the queue");
        }
    }
}
