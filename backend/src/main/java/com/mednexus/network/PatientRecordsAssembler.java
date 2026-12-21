package com.mednexus.network;

import com.mednexus.billing.Invoice;
import com.mednexus.billing.InvoiceRepository;
import com.mednexus.billing.InvoiceStatus;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.laboratory.LabOrder;
import com.mednexus.laboratory.LabOrderRepository;
import com.mednexus.laboratory.LabOrderStatus;
import com.mednexus.laboratory.LabResult;
import com.mednexus.laboratory.LabResultRepository;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.pharmacy.Prescription;
import com.mednexus.pharmacy.PrescriptionItem;
import com.mednexus.pharmacy.PrescriptionItemRepository;
import com.mednexus.pharmacy.PrescriptionRepository;
import com.mednexus.radiology.RadiologyOrder;
import com.mednexus.radiology.RadiologyOrderRepository;
import com.mednexus.radiology.RadiologyStatus;
import com.mednexus.user.AppUser;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Collects a person's medical history from one or more institution-level patient records. */
@Component
@RequiredArgsConstructor
public class PatientRecordsAssembler {

    private final PatientRepository patientRepository;
    private final EncounterRepository encounterRepository;
    private final LabOrderRepository labOrderRepository;
    private final LabResultRepository labResultRepository;
    private final RadiologyOrderRepository radiologyOrderRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository itemRepository;
    private final InvoiceRepository invoiceRepository;
    private final InstitutionRepository institutionRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public NetworkDto.RecordsResponse assemble(Collection<Long> patientIds, Set<AccessScope> scopes,
                                               boolean includeInvoices) {
        List<AccessScope> scopeList = scopes.stream().sorted().toList();
        if (patientIds.isEmpty()) {
            return new NetworkDto.RecordsResponse(scopeList, List.of(), List.of(), List.of(), List.of(), List.of());
        }

        Map<Long, Long> institutionOfPatient = new HashMap<>();
        for (Patient p : patientRepository.findAllById(patientIds)) {
            institutionOfPatient.put(p.getId(), p.getInstitutionId());
        }
        Map<Long, String> institutionNames = institutionRepository
                .findAllById(new HashSet<>(institutionOfPatient.values())).stream()
                .collect(Collectors.toMap(Institution::getId, Institution::getName));
        Function<Long, String> nameOf = patientId ->
                institutionNames.getOrDefault(institutionOfPatient.get(patientId), "");

        List<NetworkDto.EncounterRecord> encounters = List.of();
        if (scopes.contains(AccessScope.DIAGNOSES)) {
            List<Encounter> list = encounterRepository.findByPatientIdInOrderByVisitDateDesc(patientIds);
            Map<Long, AppUser> doctors = users(list.stream().map(Encounter::getDoctorId).collect(Collectors.toSet()));
            encounters = list.stream().map(e -> new NetworkDto.EncounterRecord(
                    e.getId(), nameOf.apply(e.getPatientId()), e.getVisitDate(),
                    doctors.containsKey(e.getDoctorId()) ? doctors.get(e.getDoctorId()).getFullName() : null,
                    e.getChiefComplaint(), e.getDiagnosis(), e.getNotes(), e.getStatus())).toList();
        }

        List<NetworkDto.LabRecord> labs = List.of();
        if (scopes.contains(AccessScope.LAB_RESULTS)) {
            List<LabOrder> orders = labOrderRepository
                    .findByPatientIdInAndStatusOrderByOrderedAtDesc(patientIds, LabOrderStatus.COMPLETED);
            Map<Long, LabResult> results = orders.isEmpty() ? Map.of()
                    : labResultRepository.findByLabOrderIdIn(orders.stream().map(LabOrder::getId).toList()).stream()
                        .collect(Collectors.toMap(LabResult::getLabOrderId, Function.identity()));
            labs = orders.stream().filter(o -> results.containsKey(o.getId())).map(o -> {
                LabResult r = results.get(o.getId());
                return new NetworkDto.LabRecord(nameOf.apply(o.getPatientId()), o.getTestName(),
                        r.getResultValue(), r.getUnit(), r.getReferenceRange(), r.getFlag(), r.getResultedAt());
            }).toList();
        }

        List<NetworkDto.ImagingRecord> imaging = List.of();
        if (scopes.contains(AccessScope.IMAGING)) {
            imaging = radiologyOrderRepository
                    .findByPatientIdInAndStatusOrderByReportedAtDesc(patientIds, RadiologyStatus.REPORTED).stream()
                    .map((RadiologyOrder o) -> new NetworkDto.ImagingRecord(nameOf.apply(o.getPatientId()),
                            o.getExamName(), o.getModality(), o.getBodyPart(), o.getFindings(),
                            o.getImpression(), o.getReportedAt())).toList();
        }

        List<NetworkDto.PrescriptionRecord> prescriptions = List.of();
        if (scopes.contains(AccessScope.PRESCRIPTIONS)) {
            List<Prescription> list = prescriptionRepository.findByPatientIdInOrderByPrescribedAtDesc(patientIds);
            Map<Long, List<PrescriptionItem>> items = list.isEmpty() ? Map.of()
                    : itemRepository.findByPrescriptionIdInOrderByIdAsc(
                            list.stream().map(Prescription::getId).toList()).stream()
                        .collect(Collectors.groupingBy(PrescriptionItem::getPrescriptionId));
            Map<Long, AppUser> doctors = users(list.stream().map(Prescription::getDoctorId).collect(Collectors.toSet()));
            prescriptions = list.stream().map(rx -> new NetworkDto.PrescriptionRecord(
                    nameOf.apply(rx.getPatientId()), rx.getPrescribedAt(),
                    doctors.containsKey(rx.getDoctorId()) ? doctors.get(rx.getDoctorId()).getFullName() : null,
                    rx.getStatus(),
                    items.getOrDefault(rx.getId(), List.of()).stream().map(i ->
                            i.getMedicationName() + " - " + i.getDosage() + ", " + i.getFrequency()
                                    + ", " + i.getDuration() + " (qty " + i.getQuantity() + ")").toList())).toList();
        }

        List<NetworkDto.InvoiceRecord> invoices = List.of();
        if (includeInvoices) {
            invoices = invoiceRepository.findByPatientIdInOrderByCreatedAtDescIdDesc(patientIds).stream()
                    .filter(i -> i.getStatus() != InvoiceStatus.VOID)
                    .map((Invoice i) -> new NetworkDto.InvoiceRecord(nameOf.apply(i.getPatientId()),
                            i.getInvoiceNo(), i.getTotal(), i.getPaid(), i.getStatus().name(), i.getCreatedAt()))
                    .toList();
        }
        return new NetworkDto.RecordsResponse(scopeList, encounters, labs, imaging, prescriptions, invoices);
    }

    private Map<Long, AppUser> users(Set<Long> ids) {
        return userRepository.findAllById(ids).stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
    }
}
