package com.mednexus.billing;

import com.mednexus.clinical.EncounterStatus;
import jakarta.persistence.LockModeType;
import com.mednexus.patient.Patient;
import com.mednexus.audit.AuditService;
import com.mednexus.clinical.BillingStatus;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.notification.NotificationService;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.Role;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The one place where clinical services become charges on the existing invoices, and where it is decided whether
 * a service may be performed. Every lookup is limited to the caller's institution.
 */
@Service
@RequiredArgsConstructor
public class ChargeService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository itemRepository;
    private final ClearanceEventRepository eventRepository;
    private final EncounterRepository encounterRepository;
    private final InstitutionRepository institutionRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final EntityManager entityManager;

    // ================================================================ posting charges

    /** Sends the consultation fee to billing. Does nothing when the institution charges no fee. */
    @Transactional
    public void postConsultation(Long encounterId) {
        Long iid = tenantId();
        Encounter visit = encounterRepository.lockByIdAndInstitutionId(encounterId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", encounterId));
        if (adoptVisitFee(visit)) return;
        BigDecimal fee = institutionRepository.findById(iid)
                .orElseThrow(() -> new ResourceNotFoundException("Institution", iid)).getConsultationFee();
        if (fee != null) {
            post(encounterId, SourceType.CONSULTATION, encounterId, ItemCategory.CONSULTATION, "Consultation fee", 1, fee);
        }
    }

    /**
     * Bills the consultation fee when the patient checks in, before the consultation exists. It is keyed by the
     * patient (VISIT) and moves to the consultation when that starts, so the fee is charged once.
     */
    @Transactional
    public void postVisitFee(Long patientId) {
        Long iid = tenantId();
        BigDecimal fee = institutionRepository.findById(iid)
                .orElseThrow(() -> new ResourceNotFoundException("Institution", iid)).getConsultationFee();
        if (fee == null || fee.signum() <= 0) return;
        lockPatient(patientId);
        // a consultation that is still open has already been charged
        if (encounterRepository.existsByInstitutionIdAndPatientIdAndStatus(iid, patientId, EncounterStatus.OPEN)) return;
        if (findLive(SourceType.VISIT, patientId).isPresent()) return;

        Invoice inv = new Invoice();
        inv.setInstitutionId(iid);
        inv.setPatientId(patientId);
        inv.setStatus(InvoiceStatus.UNPAID);
        inv.setCreatedBy(CurrentUser.get().userId());
        inv = invoiceRepository.saveAndFlush(inv);
        inv.setInvoiceNo(String.format("INV-%06d", inv.getId()));

        InvoiceItem item = new InvoiceItem();
        item.setInstitutionId(iid);
        item.setInvoiceId(inv.getId());
        item.setCategory(ItemCategory.CONSULTATION);
        item.setDescription("Consultation fee");
        item.setQuantity(1);
        item.setUnitPrice(fee);
        item.setSourceType(SourceType.VISIT);
        item.setSourceId(patientId);
        itemRepository.saveAndFlush(item);
        recompute(inv);
        notificationService.notifyRoles(iid, List.of(Role.CASHIER), "BILLING", "New charge awaiting payment",
                "Consultation fee (" + inv.getInvoiceNo() + ")", "/billing");
    }

    /** Removes a check-in fee when the visit is called off. Money already received stays for the next visit. */
    @Transactional
    public void dropVisitFee(Long patientId, String reason) {
        lockPatient(patientId);
        InvoiceItem item = findLive(SourceType.VISIT, patientId).orElse(null);
        if (item == null) return;
        if (lock(item.getInvoiceId(), tenantId()).getPaid().signum() > 0) return;
        cancel(SourceType.VISIT, patientId, 0, reason);
    }

    private boolean adoptVisitFee(Encounter enc) {
        lockPatient(enc.getPatientId());
        InvoiceItem item = findLive(SourceType.VISIT, enc.getPatientId()).orElse(null);
        if (item == null) return false;
        Invoice inv = lock(item.getInvoiceId(), tenantId());
        entityManager.refresh(item);
        inv.setEncounterId(enc.getId());
        item.setSourceType(SourceType.CONSULTATION);
        item.setSourceId(enc.getId());
        itemRepository.saveAndFlush(item);
        recompute(inv);
        return true;
    }

    private void lockPatient(Long patientId) {
        entityManager.find(Patient.class, patientId, LockModeType.PESSIMISTIC_WRITE);
    }

    // ================================================================ telling the laboratory

    /** Ids of the laboratory charges on this invoice that are paid or approved. */
    public Set<Long> clearedLabCharges(Invoice inv) {
        List<InvoiceItem> items = itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId());
        Map<Long, PaymentAllocator.Share> shares = shares(inv, items);
        return items.stream()
                .filter(i -> i.getSourceType() == SourceType.LAB_ORDER && !i.isCancelled()
                        && shares.get(i.getId()).cleared())
                .map(InvoiceItem::getId).collect(Collectors.toSet());
    }

    /** Notifies the laboratory about requests that have just become ready. */
    public void notifyLab(Invoice inv, Set<Long> clearedBefore) {
        Set<Long> ready = new java.util.HashSet<>(clearedLabCharges(inv));
        ready.removeAll(clearedBefore);
        if (ready.isEmpty()) return;
        notificationService.notifyRoles(inv.getInstitutionId(), List.of(Role.LAB_TECHNICIAN), "LAB",
                "New laboratory request", ready.size() + " test(s) ready", "/lab");
    }

    /**
     * Adds a charge to the consultation's invoice, once per service. Returns the live charge, or null when the
     * service is free.
     */
    @Transactional
    public InvoiceItem post(Long encounterId, SourceType type, Long sourceId, ItemCategory category,
                            String description, int quantity, BigDecimal unitPrice) {
        if (unitPrice == null || unitPrice.signum() <= 0 || quantity <= 0) return null;
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId();
        // one writer per consultation at a time, so a service is never charged twice
        Encounter enc = encounterRepository.lockByIdAndInstitutionId(encounterId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", encounterId));
        String text = description.length() > 200 ? description.substring(0, 200) : description;

        Invoice inv = invoiceRepository.findFirstByEncounterIdAndStatusNot(encounterId, InvoiceStatus.VOID)
                .orElse(null);
        if (inv != null) inv = lock(inv.getId(), iid);

        InvoiceItem existing = findLive(type, sourceId).orElse(null);
        if (existing == null && inv != null) {
            // invoices made before this feature have no source: adopt the matching line instead of charging again
            existing = itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId()).stream()
                    .filter(i -> i.getSourceType() == null && !i.isCancelled()
                            && i.getCategory() == category && i.getDescription().equals(text))
                    .findFirst().orElse(null);
            if (existing != null) {
                existing.setSourceType(type);
                existing.setSourceId(sourceId);
                itemRepository.save(existing);
            }
        }
        if (existing != null) {
            if (existing.getQuantity() < quantity && type == SourceType.PRESCRIPTION_ITEM) {
                existing.setQuantity(quantity);
                itemRepository.save(existing);
                recompute(inv != null ? inv : lock(existing.getInvoiceId(), iid));
            }
            return existing;
        }

        if (inv == null) {
            inv = new Invoice();
            inv.setInstitutionId(iid);
            inv.setPatientId(enc.getPatientId());
            inv.setEncounterId(enc.getId());
            inv.setStatus(InvoiceStatus.UNPAID);
            inv.setCreatedBy(p.userId());
            inv = invoiceRepository.saveAndFlush(inv);
            inv.setInvoiceNo(String.format("INV-%06d", inv.getId()));
        }
        InvoiceItem item = new InvoiceItem();
        item.setInstitutionId(iid);
        item.setInvoiceId(inv.getId());
        item.setCategory(category);
        item.setDescription(text);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setSourceType(type);
        item.setSourceId(sourceId);
        item = itemRepository.saveAndFlush(item);
        recompute(inv);
        notificationService.notifyRoles(iid, List.of(Role.CASHIER), "BILLING", "New charge awaiting payment",
                text + " (" + inv.getInvoiceNo() + ")", "/billing");
        return item;
    }

    /** Reduces a charge to the part that was really delivered (0 removes it) when a service is cancelled. */
    @Transactional
    public void cancel(SourceType type, Long sourceId, int delivered, String reason) {
        Long iid = tenantId();
        InvoiceItem item = findLive(type, sourceId).orElse(null);
        if (item == null) return;
        Invoice inv = lock(item.getInvoiceId(), iid);
        entityManager.refresh(item);
        if (delivered <= 0) item.setCancelled(true);
        else item.setQuantity(Math.min(delivered, item.getQuantity()));
        itemRepository.saveAndFlush(item);
        record(inv.getId(), item.getId(), ClearanceAction.CANCELLED, null, null,
                reason == null || reason.isBlank() ? "Service cancelled" : reason.trim());
        recompute(inv);
    }

    /** Recalculates total and status from the active lines and keeps the consultation's billing status in step. */
    @Transactional
    public void recompute(Invoice inv) {
        BigDecimal total = itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId()).stream()
                .filter(i -> !i.isCancelled()).map(ChargeService::amountOf)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        inv.setTotal(total);
        if (total.signum() == 0 && inv.getPaid().signum() == 0) {
            inv.setStatus(InvoiceStatus.VOID);
            inv.setVoidReason("All charges were cancelled");
        } else if (inv.getPaid().compareTo(total) >= 0) {
            inv.setStatus(InvoiceStatus.PAID);
        } else {
            inv.setStatus(inv.getPaid().signum() > 0 ? InvoiceStatus.PARTIALLY_PAID : InvoiceStatus.UNPAID);
        }
        invoiceRepository.save(inv);
        if (inv.getEncounterId() != null) {
            encounterRepository.findByIdAndInstitutionId(inv.getEncounterId(), inv.getInstitutionId()).ifPresent(e -> {
                e.setBillingStatus(inv.getStatus() == InvoiceStatus.PAID ? BillingStatus.PAID : BillingStatus.BILLED);
                encounterRepository.save(e);
            });
        }
    }

    // ================================================================ the payment gate

    /** Blocks the consultation until its fee is paid or approved. Consultations with no fee charge are free. */
    @Transactional(noRollbackFor = PaymentRequiredException.class)
    public void requireConsultationCleared(Long encounterId) {
        Long iid = tenantId();
        List<InvoiceItem> charges = itemRepository.findByInstitutionIdAndSourceTypeAndSourceIdIn(
                iid, SourceType.CONSULTATION, List.of(encounterId));
        if (charges.isEmpty()) return;
        InvoiceItem live = findLive(SourceType.CONSULTATION, encounterId).orElse(null);
        if (live == null) {
            // the invoice was voided: the fee is still owed, so send it to billing again
            live = post(encounterId, SourceType.CONSULTATION, encounterId, ItemCategory.CONSULTATION,
                    "Consultation fee", 1, charges.get(0).getUnitPrice());
        }
        requireCleared(live);
    }

    @Transactional(noRollbackFor = PaymentRequiredException.class)
    public void requireCleared(InvoiceItem item) {
        if (item == null) return;
        if (!shareOf(item).cleared()) {
            throw new PaymentRequiredException("Payment required before this service: " + item.getDescription());
        }
    }

    /** Allows dispensing only as many units as have been paid for or approved. */
    @Transactional(noRollbackFor = PaymentRequiredException.class)
    public void requireUnits(InvoiceItem item, int totalUnits) {
        if (item == null) return;
        int covered = PaymentAllocator.coveredUnits(shareOf(item), item.getUnitPrice(), item.getQuantity());
        if (totalUnits > covered) {
            throw new PaymentRequiredException("Payment required before this service: " + item.getDescription());
        }
    }

    /** Notes who performed a service and on what basis it was allowed. */
    @Transactional
    public void released(InvoiceItem item, String reason) {
        if (item == null) return;
        PaymentAllocator.Share share = shareOf(item);
        String basis = share.status() == ChargeStatus.APPROVED ? item.getAuthType().name() : "PAID";
        record(item.getInvoiceId(), item.getId(), ClearanceAction.RELEASED, basis, null, reason);
    }

    // ================================================================ approvals

    @Transactional
    public ClearanceDto.ChargeResponse authorize(Long itemId, ClearanceDto.AuthorizeRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId();
        if (!mayGrant(p.role(), req.type())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your role cannot grant this approval");
        }
        InvoiceItem item = findItem(itemId, iid);
        Invoice inv = lock(item.getInvoiceId(), iid);
        entityManager.refresh(item);
        if (item.isCancelled() || inv.getStatus() == InvoiceStatus.VOID) {
            throw new ApiException(HttpStatus.CONFLICT, "This charge is no longer active");
        }
        PaymentAllocator.Share share = shareOf(item);
        if (share.cleared()) {
            throw new ApiException(HttpStatus.CONFLICT, "This service is already paid or approved");
        }
        String reference = req.reference() == null || req.reference().isBlank() ? null : req.reference().trim();
        if (reference == null && (req.type() == AuthorizationType.INSURANCE || req.type() == AuthorizationType.CREDIT)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "A written reference (policy, claim or credit agreement number) is required");
        }
        if (req.type() == AuthorizationType.PARTIAL_PAYMENT && inv.getPaid().signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Record the partial payment first");
        }
        Set<Long> labBefore = clearedLabCharges(inv);
        item.setAuthType(req.type());
        item.setAuthReason(req.reason().trim());
        item.setAuthReference(reference);
        item.setAuthBy(p.userId());
        item.setAuthAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
        itemRepository.saveAndFlush(item);
        record(inv.getId(), item.getId(), ClearanceAction.AUTHORIZED, req.type().name(), amountOf(item),
                req.reason().trim() + (reference == null ? "" : " [ref: " + reference + "]"));
        auditService.log(AuditService.PAYMENT, "InvoiceItem", item.getId(), "Approved " + req.type());
        notifyLab(inv, labBefore);
        return toResponses(List.of(item)).get(0);
    }

    @Transactional
    public ClearanceDto.ChargeResponse revoke(Long itemId, String reason) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId();
        InvoiceItem item = findItem(itemId, iid);
        lock(item.getInvoiceId(), iid);
        entityManager.refresh(item);
        AuthorizationType type = item.getAuthType();
        if (type == null) throw new ApiException(HttpStatus.CONFLICT, "This charge has no approval");
        if (!mayGrant(p.role(), type)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your role cannot revoke this approval");
        }
        if (eventRepository.existsByInvoiceItemIdAndAction(item.getId(), ClearanceAction.RELEASED)) {
            throw new ApiException(HttpStatus.CONFLICT, "The service was already provided on this approval");
        }
        item.setAuthType(null);
        item.setAuthReason(null);
        item.setAuthReference(null);
        item.setAuthBy(null);
        item.setAuthAt(null);
        itemRepository.saveAndFlush(item);
        record(item.getInvoiceId(), item.getId(), ClearanceAction.REVOKED, type.name(), null, reason.trim());
        auditService.log(AuditService.PAYMENT, "InvoiceItem", item.getId(), "Approval revoked");
        return toResponses(List.of(item)).get(0);
    }

    /** Emergencies are a clinical decision, credit is a management decision. */
    static boolean mayGrant(Role role, AuthorizationType type) {
        return switch (type) {
            case EMERGENCY -> role == Role.DOCTOR || role == Role.INSTITUTION_ADMIN;
            case INSURANCE, PARTIAL_PAYMENT -> role == Role.CASHIER || role == Role.INSTITUTION_ADMIN;
            case CREDIT -> role == Role.INSTITUTION_ADMIN;
        };
    }

    // ================================================================ queries

    @Transactional(readOnly = true)
    public List<ClearanceDto.ChargeResponse> bySource(SourceType type, List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return toResponses(liveOnly(itemRepository.findByInstitutionIdAndSourceTypeAndSourceIdIn(tenantId(), type, ids)));
    }

    @Transactional(readOnly = true)
    public List<ClearanceDto.ChargeResponse> byEncounter(Long encounterId) {
        Long iid = tenantId();
        return invoiceRepository.findFirstByEncounterIdAndStatusNot(encounterId, InvoiceStatus.VOID)
                .filter(i -> iid.equals(i.getInstitutionId()))
                .map(i -> toResponses(itemRepository.findByInvoiceIdOrderByIdAsc(i.getId()).stream()
                        .filter(x -> !x.isCancelled()).toList()))
                .orElse(List.of());
    }

    public void record(Long invoiceId, Long itemId, ClearanceAction action, String basis, BigDecimal amount,
                       String reason) {
        ClearanceEvent e = new ClearanceEvent();
        e.setInstitutionId(tenantId());
        e.setInvoiceId(invoiceId);
        e.setInvoiceItemId(itemId);
        e.setAction(action);
        e.setBasis(basis);
        e.setAmount(amount);
        e.setReason(reason.length() > 300 ? reason.substring(0, 300) : reason);
        e.setStaffId(CurrentUser.get().userId());
        eventRepository.save(e);
    }

    /** The share of the invoice's payments and approvals for each active line. */
    public Map<Long, PaymentAllocator.Share> shares(Invoice inv, List<InvoiceItem> items) {
        return PaymentAllocator.allocate(inv.getPaid(), items.stream().filter(i -> !i.isCancelled())
                .map(i -> new PaymentAllocator.Line(i.getId(), amountOf(i), i.getAuthType() != null)).toList());
    }

    // ================================================================ helpers

    private PaymentAllocator.Share shareOf(InvoiceItem item) {
        Invoice inv = invoiceRepository.findByIdAndInstitutionId(item.getInvoiceId(), tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", item.getInvoiceId()));
        return shares(inv, itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId())).get(item.getId());
    }

    public Optional<InvoiceItem> findLive(SourceType type, Long sourceId) {
        return liveOnly(itemRepository.findByInstitutionIdAndSourceTypeAndSourceIdIn(tenantId(), type, List.of(sourceId)))
                .stream().findFirst();
    }

    private List<InvoiceItem> liveOnly(List<InvoiceItem> items) {
        Set<Long> voided = invoiceRepository
                .findAllById(items.stream().map(InvoiceItem::getInvoiceId).collect(Collectors.toSet())).stream()
                .filter(i -> i.getStatus() == InvoiceStatus.VOID).map(Invoice::getId).collect(Collectors.toSet());
        return items.stream().filter(i -> !i.isCancelled() && !voided.contains(i.getInvoiceId())).toList();
    }

    private List<ClearanceDto.ChargeResponse> toResponses(List<InvoiceItem> items) {
        Map<Long, PaymentAllocator.Share> shares = new HashMap<>();
        for (Invoice inv : invoiceRepository
                .findAllById(items.stream().map(InvoiceItem::getInvoiceId).collect(Collectors.toSet()))) {
            shares.putAll(shares(inv, itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId())));
        }
        return items.stream().filter(i -> shares.containsKey(i.getId())).map(i -> {
            PaymentAllocator.Share s = shares.get(i.getId());
            return new ClearanceDto.ChargeResponse(i.getId(), i.getInvoiceId(), i.getSourceType(), i.getSourceId(),
                    i.getDescription(), i.getQuantity(), amountOf(i), s.covered(), s.status(), i.getAuthType(),
                    i.getAuthReason());
        }).toList();
    }

    static BigDecimal amountOf(InvoiceItem i) {
        return i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()));
    }

    private Invoice lock(Long id, Long iid) {
        Invoice inv = invoiceRepository.findForUpdate(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
        // it may have been read before the lock: re-read so a payment recorded meanwhile is not overwritten
        entityManager.refresh(inv);
        return inv;
    }

    private InvoiceItem findItem(Long id, Long iid) {
        return itemRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Charge", id));
    }

    private Long tenantId() {
        Long iid = CurrentUser.get().institutionId();
        if (iid == null) throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        return iid;
    }
}
