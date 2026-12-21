package com.mednexus.ai;

import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.clinical.VitalSign;
import com.mednexus.clinical.VitalSignRepository;
import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.laboratory.*;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.pharmacy.*;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Decision support for the consulting doctor. Rule based safety alerts always work; a short written summary is
 * added when a local language model (Ollama) is configured. It never replaces the doctor's judgement.
 */
@Slf4j
@Service
public class ClinicalSupportService {

    private static final String DISCLAIMER =
            "Decision support only. It can be wrong or incomplete. The doctor remains responsible for every clinical decision.";

    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final VitalSignRepository vitalSignRepository;
    private final LabOrderRepository labOrderRepository;
    private final LabResultRepository labResultRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository itemRepository;
    private final String ollamaUrl;
    private final String model;

    public ClinicalSupportService(EncounterRepository encounterRepository, PatientRepository patientRepository,
                                  VitalSignRepository vitalSignRepository, LabOrderRepository labOrderRepository,
                                  LabResultRepository labResultRepository, PrescriptionRepository prescriptionRepository,
                                  PrescriptionItemRepository itemRepository,
                                  @Value("${app.ai.ollama-url:}") String ollamaUrl,
                                  @Value("${app.ai.model:llama3.1}") String model) {
        this.encounterRepository = encounterRepository;
        this.patientRepository = patientRepository;
        this.vitalSignRepository = vitalSignRepository;
        this.labOrderRepository = labOrderRepository;
        this.labResultRepository = labResultRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.itemRepository = itemRepository;
        this.ollamaUrl = ollamaUrl == null ? "" : ollamaUrl.trim();
        this.model = model;
    }

    @Transactional(readOnly = true)
    public ClinicalSupportDto.Response analyse(Long encounterId, boolean withSummary) {
        AuthPrincipal p = CurrentUser.get();
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        Encounter enc = encounterRepository.findByIdAndInstitutionId(encounterId, p.institutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", encounterId));
        if (!enc.getDoctorId().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the assigned doctor can use clinical support");
        }
        Patient patient = patientRepository.findById(enc.getPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", enc.getPatientId()));

        List<ClinicalSupportDto.Alert> alerts = new ArrayList<>();
        List<String> vitalLines = new ArrayList<>();
        List<String> labLines = new ArrayList<>();
        List<String> drugLines = new ArrayList<>();

        // ---- vital signs (most recent measurement)
        VitalSign v = vitalSignRepository.findByEncounterIdInOrderByCreatedAtDesc(List.of(enc.getId()))
                .stream().findFirst().orElse(null);
        if (v != null) {
            if (v.getTemperature() != null) {
                vitalLines.add("Temperature " + v.getTemperature() + " C");
                if (v.getTemperature().doubleValue() >= 38.0) alerts.add(a("WARNING", "Fever: temperature " + v.getTemperature() + " C"));
                if (v.getTemperature().doubleValue() < 35.0) alerts.add(a("CRITICAL", "Low body temperature: " + v.getTemperature() + " C"));
            }
            if (v.getPulse() != null) {
                vitalLines.add("Pulse " + v.getPulse() + "/min");
                if (v.getPulse() > 100) alerts.add(a("WARNING", "Fast pulse: " + v.getPulse() + "/min"));
                if (v.getPulse() < 50) alerts.add(a("WARNING", "Slow pulse: " + v.getPulse() + "/min"));
            }
            if (v.getBpSystolic() != null && v.getBpDiastolic() != null) {
                vitalLines.add("Blood pressure " + v.getBpSystolic() + "/" + v.getBpDiastolic());
                if (v.getBpSystolic() >= 180 || v.getBpDiastolic() >= 120) {
                    alerts.add(a("CRITICAL", "Very high blood pressure: " + v.getBpSystolic() + "/" + v.getBpDiastolic()));
                } else if (v.getBpSystolic() >= 140 || v.getBpDiastolic() >= 90) {
                    alerts.add(a("WARNING", "High blood pressure: " + v.getBpSystolic() + "/" + v.getBpDiastolic()));
                } else if (v.getBpSystolic() < 90 || v.getBpDiastolic() < 60) {
                    alerts.add(a("WARNING", "Low blood pressure: " + v.getBpSystolic() + "/" + v.getBpDiastolic()));
                }
            }
            if (v.getRespiratoryRate() != null) {
                vitalLines.add("Respiratory rate " + v.getRespiratoryRate() + "/min");
                if (v.getRespiratoryRate() > 24) alerts.add(a("WARNING", "Fast breathing: " + v.getRespiratoryRate() + "/min"));
            }
            if (v.getOxygenSaturation() != null) {
                vitalLines.add("SpO2 " + v.getOxygenSaturation() + "%");
                if (v.getOxygenSaturation() < 90) alerts.add(a("CRITICAL", "Low oxygen saturation: " + v.getOxygenSaturation() + "%"));
                else if (v.getOxygenSaturation() < 94) alerts.add(a("WARNING", "Borderline oxygen saturation: " + v.getOxygenSaturation() + "%"));
            }
        } else {
            alerts.add(a("INFO", "No vital signs recorded for this consultation yet"));
        }

        // ---- laboratory
        List<LabOrder> labs = labOrderRepository.findByEncounterIdAndStatusNot(enc.getId(), LabOrderStatus.CANCELLED);
        Map<Long, LabResult> results = labs.isEmpty() ? Map.of()
                : labResultRepository.findByLabOrderIdIn(labs.stream().map(LabOrder::getId).toList()).stream()
                    .collect(Collectors.toMap(LabResult::getLabOrderId, r -> r));
        long pending = 0;
        for (LabOrder o : labs) {
            LabResult r = results.get(o.getId());
            if (r == null) { pending++; continue; }
            labLines.add(o.getTestName() + ": " + r.getResultValue() + (r.getUnit() == null ? "" : " " + r.getUnit())
                    + (r.getFlag() == null ? "" : " (" + r.getFlag() + ")"));
            if (r.getFlag() == ResultFlag.HIGH || r.getFlag() == ResultFlag.LOW || r.getFlag() == ResultFlag.ABNORMAL) {
                alerts.add(a("WARNING", "Abnormal result: " + o.getTestName() + " " + r.getResultValue()
                        + (r.getUnit() == null ? "" : " " + r.getUnit()) + " (" + r.getFlag() + ")"));
            }
        }
        if (pending > 0) alerts.add(a("INFO", pending + " laboratory result(s) still pending"));

        // ---- prescriptions
        List<Prescription> rx = prescriptionRepository.findByEncounterId(enc.getId()).stream()
                .filter(x -> x.getStatus() != PrescriptionStatus.CANCELLED).toList();
        if (!rx.isEmpty()) {
            List<PrescriptionItem> items = itemRepository.findByPrescriptionIdInOrderByIdAsc(
                    rx.stream().map(Prescription::getId).toList());
            Set<Long> seen = new HashSet<>();
            for (PrescriptionItem it : items) {
                drugLines.add(it.getMedicationName() + " " + it.getDosage() + " " + it.getFrequency() + " " + it.getDuration());
                if (!seen.add(it.getMedicationId())) {
                    alerts.add(a("WARNING", "Duplicate prescription: " + it.getMedicationName() + " is prescribed more than once"));
                }
            }
            if (items.size() >= 5) alerts.add(a("INFO", items.size() + " medicines prescribed: review for interactions"));
        }
        if (enc.getChiefComplaint() == null || enc.getChiefComplaint().isBlank()) {
            alerts.add(a("INFO", "The chief complaint is not recorded yet"));
        }

        int age = Period.between(patient.getDateOfBirth(), LocalDate.now()).getYears();
        String summary = null;
        boolean aiAvailable = !ollamaUrl.isEmpty();
        if (aiAvailable && withSummary) {
            summary = askModel(age, patient, enc, vitalLines, labLines, drugLines);
        }
        alerts.sort(Comparator.comparingInt(x -> switch (x.severity()) { case "CRITICAL" -> 0; case "WARNING" -> 1; default -> 2; }));
        return new ClinicalSupportDto.Response(alerts, aiAvailable, summary, DISCLAIMER);
    }

    private String askModel(int age, Patient patient, Encounter enc, List<String> vitals, List<String> labs,
                            List<String> drugs) {
        String prompt = """
                You are a clinical decision support assistant helping a licensed doctor. Do NOT state a definitive
                diagnosis and do NOT give treatment orders. In under 150 words, list (1) possible conditions to consider,
                (2) useful further questions or tests, (3) medication safety points. Be concise and cautious.

                Patient: %d years old, %s
                Chief complaint: %s
                Doctor's working diagnosis: %s
                Vital signs: %s
                Laboratory: %s
                Prescribed: %s
                """.formatted(age, patient.getGender(),
                nz(enc.getChiefComplaint()), nz(enc.getDiagnosis()),
                vitals.isEmpty() ? "none" : String.join("; ", vitals),
                labs.isEmpty() ? "none" : String.join("; ", labs),
                drugs.isEmpty() ? "none" : String.join("; ", drugs));
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(3000);
            factory.setReadTimeout(90000);
            RestClient client = RestClient.builder().baseUrl(ollamaUrl).requestFactory(factory).build();
            Map<?, ?> body = client.post().uri("/api/generate")
                    .body(Map.of("model", model, "prompt", prompt, "stream", false))
                    .retrieve().body(Map.class);
            Object text = body == null ? null : body.get("response");
            return text == null ? null : text.toString().trim();
        } catch (Exception ex) {
            log.warn("Clinical support model unavailable: {}", ex.getMessage());
            return null;
        }
    }

    private static ClinicalSupportDto.Alert a(String severity, String message) {
        return new ClinicalSupportDto.Alert(severity, message);
    }

    private static String nz(String s) {
        return s == null || s.isBlank() ? "not recorded" : s;
    }
}
