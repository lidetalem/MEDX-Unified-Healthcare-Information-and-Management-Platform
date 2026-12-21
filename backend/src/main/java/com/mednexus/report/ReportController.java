package com.mednexus.report;

import com.mednexus.billing.Invoice;
import com.mednexus.billing.InvoiceRepository;
import com.mednexus.billing.InvoiceStatus;
import com.mednexus.billing.PaymentRepository;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.clinical.EncounterStatus;
import com.mednexus.common.ApiException;
import com.mednexus.laboratory.LabOrder;
import com.mednexus.laboratory.LabOrderRepository;
import com.mednexus.patient.PatientRepository;
import com.mednexus.pharmacy.Prescription;
import com.mednexus.pharmacy.PrescriptionRepository;
import com.mednexus.radiology.RadiologyOrder;
import com.mednexus.radiology.RadiologyOrderRepository;
import com.mednexus.referral.Referral;
import com.mednexus.referral.ReferralRepository;
import com.mednexus.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Management figures for an institution over a date range (defaults to the last 30 days). */
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasRole('INSTITUTION_ADMIN')")
@RequiredArgsConstructor
public class ReportController {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");

    private final PatientRepository patientRepository;
    private final EncounterRepository encounterRepository;
    private final LabOrderRepository labOrderRepository;
    private final RadiologyOrderRepository radiologyOrderRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ReferralRepository referralRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public ReportDto.Summary summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Long iid = CurrentUser.institutionId();
        if (iid == null) throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        LocalDate end = to == null ? LocalDate.now(CLINIC_ZONE) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) throw new ApiException(HttpStatus.BAD_REQUEST, "The start date is after the end date");
        LocalDateTime a = start.atStartOfDay();
        LocalDateTime b = end.plusDays(1).atStartOfDay();

        long consultations = encounterRepository.count(
                Specification.<Encounter>where(range(iid, "completedAt", a, b))
                        .and((root, q, cb) -> cb.equal(root.get("status"), EncounterStatus.COMPLETED)));
        long referralsSent = referralRepository.count(
                Specification.<Referral>where(range(iid, "createdAt", a, b))
                        .and((root, q, cb) -> cb.isNotNull(root.get("toInstitutionId"))));
        long referralsReceived = referralRepository.count((root, q, cb) -> cb.and(
                cb.equal(root.get("toInstitutionId"), iid),
                cb.greaterThanOrEqualTo(root.<LocalDateTime>get("createdAt"), a),
                cb.lessThan(root.<LocalDateTime>get("createdAt"), b)));
        long invoices = invoiceRepository.count(
                Specification.<Invoice>where(range(iid, "createdAt", a, b))
                        .and((root, q, cb) -> cb.notEqual(root.get("status"), InvoiceStatus.VOID)));

        return new ReportDto.Summary(start, end,
                patientRepository.countByInstitutionIdAndCreatedAtBetween(iid, a, b),
                consultations,
                labOrderRepository.count(ReportController.<LabOrder>range(iid, "orderedAt", a, b)),
                radiologyOrderRepository.count(ReportController.<RadiologyOrder>range(iid, "orderedAt", a, b)),
                prescriptionRepository.count(ReportController.<Prescription>range(iid, "prescribedAt", a, b)),
                referralsSent, referralsReceived, invoices,
                paymentRepository.totalBetween(iid, a, b),
                invoiceRepository.outstanding(iid, List.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIALLY_PAID)));
    }

    private static <T> Specification<T> range(Long iid, String field, LocalDateTime from, LocalDateTime to) {
        return (root, q, cb) -> cb.and(
                cb.equal(root.get("institutionId"), iid),
                cb.greaterThanOrEqualTo(root.<LocalDateTime>get(field), from),
                cb.lessThan(root.<LocalDateTime>get(field), to));
    }
}
