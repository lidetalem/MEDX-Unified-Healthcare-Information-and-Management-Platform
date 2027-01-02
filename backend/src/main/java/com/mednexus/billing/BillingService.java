package com.mednexus.billing;

import com.mednexus.audit.AuditService;
import com.mednexus.clinical.BillingStatus;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.clinical.EncounterStatus;
import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.laboratory.LabOrder;
import com.mednexus.laboratory.LabOrderRepository;
import com.mednexus.laboratory.LabOrderStatus;
import com.mednexus.notification.NotificationService;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.pharmacy.Prescription;
import com.mednexus.pharmacy.PrescriptionItem;
import com.mednexus.pharmacy.PrescriptionItemRepository;
import com.mednexus.pharmacy.PrescriptionRepository;
import com.mednexus.pharmacy.PrescriptionStatus;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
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

@Service
@RequiredArgsConstructor
public class BillingService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository itemRepository;
    private final PaymentRepository paymentRepository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final InstitutionRepository institutionRepository;
    private final LabOrderRepository labOrderRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ChargeService chargeService;
    private final ClearanceEventRepository eventRepository;

    // ================================================================ queries

    /** Finished consultations that do not have an invoice yet. */
    @Transactional(readOnly = true)
    public List<BillingDto.UnbilledResponse> unbilled() {
        Long iid = tenantId(CurrentUser.get());
        Specification<Encounter> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("institutionId"), iid),
                cb.equal(root.get("status"), EncounterStatus.COMPLETED),
                cb.equal(root.get("billingStatus"), BillingStatus.UNBILLED));
        List<Encounter> list = encounterRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "completedAt"));
        Map<Long, Patient> patients = patientRepository
                .findAllById(list.stream().map(Encounter::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, String> doctors = userRepository
                .findAllById(list.stream().map(Encounter::getDoctorId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        return list.stream().map(e -> {
            Patient pt = patients.get(e.getPatientId());
            return new BillingDto.UnbilledResponse(e.getId(), e.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(), doctors.get(e.getDoctorId()), e.getCompletedAt());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<BillingDto.InvoiceResponse> list(InvoiceStatus status, Long patientId, Long encounterId,
                                                         int page, int size) {
        Long iid = tenantId(CurrentUser.get());
        Specification<Invoice> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("institutionId"), iid));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (patientId != null) ps.add(cb.equal(root.get("patientId"), patientId));
            if (encounterId != null) ps.add(cb.equal(root.get("encounterId"), encounterId));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = invoiceRepository.findAll(spec, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        return new PageResponse<>(toResponses(result.getContent(), false), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BillingDto.InvoiceResponse get(Long id) {
        return toResponses(List.of(find(id, tenantId(CurrentUser.get()))), true).get(0);
    }

    @Transactional(readOnly = true)
    public BillingDto.ReceiptResponse receipt(Long paymentId) {
        Long iid = tenantId(CurrentUser.get());
        Payment pay = paymentRepository.findByIdAndInstitutionId(paymentId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        BillingDto.InvoiceResponse inv = toResponses(List.of(find(pay.getInvoiceId(), iid)), true).get(0);
        String institution = institutionRepository.findById(iid).map(Institution::getName).orElse("");
        String receiver = userRepository.findById(pay.getReceivedBy()).map(AppUser::getFullName).orElse(null);
        return new BillingDto.ReceiptResponse(pay.getReceiptNo(), pay.getPaidAt(), pay.getAmount(), pay.getMethod(),
                pay.getReference(), receiver, institution, inv.invoiceNo(), inv.patientName(), inv.patientMrn(),
                inv.total(), inv.paid(), inv.balance(), inv.items());
    }

    /** What each patient still owes this institution, largest first. */
    @Transactional(readOnly = true)
    public List<ClearanceDto.BalanceResponse> balances() {
        Long iid = tenantId(CurrentUser.get());
        Map<Long, List<Invoice>> byPatient = invoiceRepository
                .findByInstitutionIdAndStatusIn(iid, List.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIALLY_PAID)).stream()
                .collect(Collectors.groupingBy(Invoice::getPatientId));
        Map<Long, Patient> patients = patientRepository.findAllById(byPatient.keySet()).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        return byPatient.entrySet().stream().map(e -> {
            Patient pt = patients.get(e.getKey());
            BigDecimal owed = e.getValue().stream().map(i -> i.getTotal().subtract(i.getPaid()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new ClearanceDto.BalanceResponse(e.getKey(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(), e.getValue().size(), owed);
        }).sorted(Comparator.comparing(ClearanceDto.BalanceResponse::balance).reversed()).toList();
    }

    /** Payments, approvals, releases and cancellations of one invoice. */
    @Transactional(readOnly = true)
    public List<ClearanceDto.EventResponse> history(Long invoiceId) {
        Long iid = tenantId(CurrentUser.get());
        find(invoiceId, iid);
        List<ClearanceEvent> events = eventRepository.findByInstitutionIdAndInvoiceIdOrderByIdAsc(iid, invoiceId);
        Map<Long, String> staff = userRepository
                .findAllById(events.stream().map(ClearanceEvent::getStaffId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        Map<Long, String> lines = itemRepository.findByInvoiceIdOrderByIdAsc(invoiceId).stream()
                .collect(Collectors.toMap(InvoiceItem::getId, InvoiceItem::getDescription));
        return events.stream().map(e -> new ClearanceDto.EventResponse(e.getId(), e.getAction(), e.getBasis(),
                e.getInvoiceItemId() == null ? null : lines.get(e.getInvoiceItemId()), e.getAmount(), e.getReason(),
                staff.get(e.getStaffId()), e.getCreatedAt())).toList();
    }

    // ================================================================ commands

    /** Collects every chargeable service of a finished consultation into one invoice. */
    @Transactional
    public BillingDto.InvoiceResponse generate(Long encounterId) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Encounter enc = encounterRepository.findByIdAndInstitutionId(encounterId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", encounterId));
        if (enc.getStatus() != EncounterStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "The consultation must be completed before billing");
        }
        if (invoiceRepository.findFirstByEncounterIdAndStatusNot(enc.getId(), InvoiceStatus.VOID).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This consultation already has an invoice");
        }

        List<InvoiceItem> items = new ArrayList<>();
        Institution inst = institutionRepository.findById(iid)
                .orElseThrow(() -> new ResourceNotFoundException("Institution", iid));
        if (inst.getConsultationFee() != null && inst.getConsultationFee().signum() > 0) {
            items.add(source(item(iid, ItemCategory.CONSULTATION, "Consultation fee", 1, inst.getConsultationFee()),
                    SourceType.CONSULTATION, enc.getId()));
        }
        for (LabOrder o : labOrderRepository.findByEncounterIdAndStatusNot(enc.getId(), LabOrderStatus.CANCELLED)) {
            if (o.getPrice().signum() > 0) items.add(source(
                    item(iid, ItemCategory.LAB, "Lab: " + o.getTestName(), 1, o.getPrice()), SourceType.LAB_ORDER, o.getId()));
        }
        List<Prescription> prescriptions = prescriptionRepository.findByEncounterId(enc.getId()).stream()
                .filter(rx -> rx.getStatus() != PrescriptionStatus.CANCELLED).toList();
        if (!prescriptions.isEmpty()) {
            for (PrescriptionItem pi : prescriptionItemRepository.findByPrescriptionIdInOrderByIdAsc(
                    prescriptions.stream().map(Prescription::getId).toList())) {
                if (pi.getQuantityDispensed() > 0 && pi.getUnitPrice().signum() > 0) {
                    items.add(source(item(iid, ItemCategory.PHARMACY, "Medicine: " + pi.getMedicationName(),
                            pi.getQuantityDispensed(), pi.getUnitPrice()), SourceType.PRESCRIPTION_ITEM, pi.getId()));
                }
            }
        }
        if (items.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "There are no priced services to bill. Set prices in the catalogs or add a charge manually");
        }

        Invoice inv = new Invoice();
        inv.setInstitutionId(iid);
        inv.setPatientId(enc.getPatientId());
        inv.setEncounterId(enc.getId());
        inv.setStatus(InvoiceStatus.UNPAID);
        inv.setCreatedBy(p.userId());
        inv.setTotal(sum(items));
        try {
            inv = invoiceRepository.saveAndFlush(inv);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "This consultation already has an invoice");
        }
        inv.setInvoiceNo(String.format("INV-%06d", inv.getId()));
        invoiceRepository.save(inv);
        for (InvoiceItem it : items) it.setInvoiceId(inv.getId());
        itemRepository.saveAll(items);

        enc.setBillingStatus(BillingStatus.BILLED);
        encounterRepository.save(enc);
        return toResponses(List.of(inv), true).get(0);
    }

    @Transactional
    public BillingDto.InvoiceResponse addItem(Long invoiceId, BillingDto.AddItemRequest req) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = invoiceRepository.findForUpdate(invoiceId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        if (inv.getStatus() == InvoiceStatus.PAID || inv.getStatus() == InvoiceStatus.VOID) {
            throw new ApiException(HttpStatus.CONFLICT, "Charges can no longer be added to this invoice");
        }
        InvoiceItem extra = item(iid, ItemCategory.OTHER, req.description().trim(), req.quantity(), req.unitPrice(), inv.getId());
        extra.setSourceType(SourceType.MANUAL);
        itemRepository.saveAndFlush(extra);
        chargeService.recompute(inv);
        return toResponses(List.of(inv), true).get(0);
    }

    @Transactional
    public BillingDto.InvoiceResponse pay(Long invoiceId, BillingDto.PaymentRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Invoice inv = invoiceRepository.findForUpdate(invoiceId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        if (inv.getStatus() == InvoiceStatus.VOID) throw new ApiException(HttpStatus.CONFLICT, "This invoice is void");
        if (inv.getStatus() == InvoiceStatus.PAID) throw new ApiException(HttpStatus.CONFLICT, "This invoice is already paid");

        BigDecimal balance = inv.getTotal().subtract(inv.getPaid());
        if (req.amount().compareTo(balance) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The amount is higher than the balance of " + balance.toPlainString());
        }
        Payment pay = new Payment();
        pay.setInstitutionId(iid);
        pay.setInvoiceId(inv.getId());
        pay.setAmount(req.amount());
        pay.setMethod(req.method());
        pay.setReference(req.reference() == null || req.reference().isBlank() ? null : req.reference().trim());
        pay.setReceivedBy(p.userId());
        pay.setPaidAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
        pay = paymentRepository.saveAndFlush(pay);
        pay.setReceiptNo(String.format("RCP-%06d", pay.getId()));
        paymentRepository.save(pay);

        var labBefore = chargeService.clearedLabCharges(inv);
        inv.setPaid(inv.getPaid().add(req.amount()));
        boolean full = inv.getPaid().compareTo(inv.getTotal()) >= 0;
        inv.setStatus(full ? InvoiceStatus.PAID : InvoiceStatus.PARTIALLY_PAID);
        invoiceRepository.save(inv);

        if (full && inv.getEncounterId() != null) {
            encounterRepository.findByIdAndInstitutionId(inv.getEncounterId(), iid).ifPresent(e -> {
                e.setBillingStatus(BillingStatus.PAID);
                encounterRepository.save(e);
            });
        }
        patientRepository.findById(inv.getPatientId()).ifPresent(pt ->
                notificationService.notifyPatient(pt.getGlobalPatientId(), "BILLING", "Payment received",
                        "We received your payment for invoice " + inv.getInvoiceNo() + ".", "/my/records"));
        chargeService.record(inv.getId(), null, ClearanceAction.PAYMENT, "PAID", req.amount(),
                "Payment " + pay.getReceiptNo() + " (" + req.method() + ")"
                        + (pay.getReference() == null ? "" : " ref: " + pay.getReference()));
        chargeService.notifyLab(inv, labBefore);
        auditService.log(AuditService.PAYMENT, "Invoice", inv.getId(),
                "Payment " + req.amount().toPlainString() + " (" + req.method() + ")");
        return toResponses(List.of(inv), true).get(0);
    }

    @Transactional
    public BillingDto.InvoiceResponse voidInvoice(Long invoiceId, String reason) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = invoiceRepository.findForUpdate(invoiceId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));
        if (inv.getStatus() != InvoiceStatus.UNPAID) {
            throw new ApiException(HttpStatus.CONFLICT, "Only invoices without payments can be voided");
        }
        inv.setStatus(InvoiceStatus.VOID);
        inv.setVoidReason(reason == null || reason.isBlank() ? null : reason.trim());
        invoiceRepository.save(inv);
        if (inv.getEncounterId() != null) {
            encounterRepository.findByIdAndInstitutionId(inv.getEncounterId(), iid).ifPresent(e -> {
                e.setBillingStatus(BillingStatus.UNBILLED);
                encounterRepository.save(e);
            });
        }
        chargeService.record(inv.getId(), null, ClearanceAction.CANCELLED, null, inv.getTotal(),
                inv.getVoidReason() == null ? "Invoice voided" : inv.getVoidReason());
        auditService.log(AuditService.PAYMENT, "Invoice", inv.getId(), "Invoice voided");
        return toResponses(List.of(inv), true).get(0);
    }

    // ================================================================ helpers

    private InvoiceItem item(Long iid, ItemCategory cat, String desc, int qty, BigDecimal price) {
        return item(iid, cat, desc, qty, price, null);
    }

    private InvoiceItem item(Long iid, ItemCategory cat, String desc, int qty, BigDecimal price, Long invoiceId) {
        InvoiceItem it = new InvoiceItem();
        it.setInstitutionId(iid);
        it.setInvoiceId(invoiceId);
        it.setCategory(cat);
        it.setDescription(desc.length() > 200 ? desc.substring(0, 200) : desc);
        it.setQuantity(qty);
        it.setUnitPrice(price);
        return it;
    }

    private InvoiceItem source(InvoiceItem it, SourceType type, Long sourceId) {
        it.setSourceType(type);
        it.setSourceId(sourceId);
        return it;
    }

    private BigDecimal sum(List<InvoiceItem> items) {
        return items.stream().map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Invoice find(Long id, Long iid) {
        return invoiceRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private List<BillingDto.InvoiceResponse> toResponses(List<Invoice> invoices, boolean details) {
        if (invoices.isEmpty()) return List.of();
        List<Long> ids = invoices.stream().map(Invoice::getId).toList();
        Map<Long, Patient> patients = patientRepository
                .findAllById(invoices.stream().map(Invoice::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, List<InvoiceItem>> items = details
                ? itemRepository.findByInvoiceIdIn(ids).stream().collect(Collectors.groupingBy(InvoiceItem::getInvoiceId))
                : Map.of();
        Map<Long, List<Payment>> payments = new HashMap<>();
        Set<Long> userIds = invoices.stream().map(Invoice::getCreatedBy).collect(Collectors.toSet());
        if (details) {
            for (Long id : ids) {
                List<Payment> list = paymentRepository.findByInvoiceIdOrderByIdAsc(id);
                payments.put(id, list);
                list.forEach(pm -> userIds.add(pm.getReceivedBy()));
            }
        }
        Map<Long, String> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));

        Map<Long, PaymentAllocator.Share> shares = new HashMap<>();
        for (Invoice i : invoices) shares.putAll(chargeService.shares(i, items.getOrDefault(i.getId(), List.of())));

        return invoices.stream().map(i -> {
            Patient pt = patients.get(i.getPatientId());
            List<BillingDto.ItemResponse> itemDtos = items.getOrDefault(i.getId(), List.of()).stream()
                    .filter(it -> !it.isCancelled())
                    .sorted(Comparator.comparing(InvoiceItem::getId))
                    .map(it -> new BillingDto.ItemResponse(it.getId(), it.getCategory(), it.getDescription(),
                            it.getQuantity(), it.getUnitPrice(),
                            it.getUnitPrice().multiply(BigDecimal.valueOf(it.getQuantity())),
                            shares.get(it.getId()).status(), shares.get(it.getId()).covered(), it.getAuthType(),
                            it.getAuthReason())).toList();
            List<BillingDto.PaymentResponse> payDtos = payments.getOrDefault(i.getId(), List.of()).stream()
                    .map(pm -> new BillingDto.PaymentResponse(pm.getId(), pm.getReceiptNo(), pm.getAmount(),
                            pm.getMethod(), pm.getReference(), users.get(pm.getReceivedBy()), pm.getPaidAt())).toList();
            return new BillingDto.InvoiceResponse(i.getId(), i.getInvoiceNo(), i.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(), i.getEncounterId(), i.getStatus(), i.getTotal(), i.getPaid(),
                    i.getTotal().subtract(i.getPaid()), i.getVoidReason(), users.get(i.getCreatedBy()),
                    i.getCreatedAt(), itemDtos, payDtos);
        }).toList();
    }
}
