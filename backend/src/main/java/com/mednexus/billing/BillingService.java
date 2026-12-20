package com.mednexus.billing;

import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.laboratory.LabOrder;
import com.mednexus.laboratory.LabOrderRepository;
import com.mednexus.laboratory.LabOrderStatus;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.pharmacy.Prescription;
import com.mednexus.pharmacy.PrescriptionItem;
import com.mednexus.pharmacy.PrescriptionItemRepository;
import com.mednexus.pharmacy.PrescriptionRepository;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BillingService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    private static final List<InvoiceStatus> UNPAID_STATUSES =
            List.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIALLY_PAID);

    private final ServiceItemRepository serviceRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository itemRepository;
    private final PaymentRepository paymentRepository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final LabOrderRepository labOrderRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;

    // ================================================================ service catalog

    @Transactional(readOnly = true)
    public List<BillingDto.ServiceResponse> listServices(boolean includeInactive) {
        AuthPrincipal user = CurrentUser.get();
        Long iid = tenantId(user);
        boolean all = includeInactive && user.role() == Role.INSTITUTION_ADMIN;
        List<ServiceItem> list = all
                ? serviceRepository.findByInstitutionIdOrderByNameAsc(iid)
                : serviceRepository.findByInstitutionIdAndActiveTrueOrderByNameAsc(iid);
        return list.stream().map(BillingDto.ServiceResponse::from).toList();
    }

    @Transactional
    public BillingDto.ServiceResponse createService(BillingDto.ServiceRequest req) {
        Long iid = tenantId(CurrentUser.get());
        String name = req.name().trim();
        if (serviceRepository.existsByInstitutionIdAndNameIgnoreCase(iid, name)) {
            throw new ApiException(HttpStatus.CONFLICT, "A service with this name already exists");
        }
        ServiceItem s = new ServiceItem();
        s.setInstitutionId(iid);
        s.setName(name);
        s.setPrice(money(req.price()));
        s.setAutoAdd(req.autoAdd());
        return BillingDto.ServiceResponse.from(serviceRepository.save(s));
    }

    @Transactional
    public BillingDto.ServiceResponse updateService(Long id, BillingDto.ServiceRequest req) {
        Long iid = tenantId(CurrentUser.get());
        ServiceItem s = findService(id, iid);
        String name = req.name().trim();
        if (serviceRepository.existsByInstitutionIdAndNameIgnoreCaseAndIdNot(iid, name, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "A service with this name already exists");
        }
        s.setName(name);
        s.setPrice(money(req.price()));
        s.setAutoAdd(req.autoAdd());
        return BillingDto.ServiceResponse.from(serviceRepository.save(s));
    }

    @Transactional
    public BillingDto.ServiceResponse setServiceActive(Long id, boolean active) {
        ServiceItem s = findService(id, tenantId(CurrentUser.get()));
        s.setActive(active);
        return BillingDto.ServiceResponse.from(serviceRepository.save(s));
    }

    // ================================================================ queries

    @Transactional(readOnly = true)
    public List<BillingDto.ToBill> toBill() {
        Long iid = tenantId(CurrentUser.get());
        List<Encounter> encounters = invoiceRepository.findEncountersToBill(iid, PageRequest.of(0, 50));
        if (encounters.isEmpty()) return List.of();

        Map<Long, Patient> patients = patientRepository
                .findAllById(encounters.stream().map(Encounter::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, AppUser> doctors = userRepository
                .findAllById(encounters.stream().map(Encounter::getDoctorId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        return encounters.stream().map(e -> {
            Patient pt = patients.get(e.getPatientId());
            AppUser doctor = doctors.get(e.getDoctorId());
            return new BillingDto.ToBill(e.getId(), e.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(),
                    doctor == null ? null : doctor.getFullName(), e.getVisitDate(), e.getStatus());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<BillingDto.InvoiceSummary> list(String search, Long patientId, InvoiceStatus status,
                                                        boolean unpaid, int page, int size) {
        Long iid = tenantId(CurrentUser.get());

        String pattern = (search == null || search.isBlank()) ? null : "%" + search.trim().toLowerCase() + "%";
        List<Long> matchingPatients = pattern == null ? List.of()
                : patientRepository.search(iid, pattern, true, PageRequest.of(0, 50)).getContent().stream()
                    .map(Patient::getId).toList();

        Specification<Invoice> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("institutionId"), iid));
            if (patientId != null) ps.add(cb.equal(root.get("patientId"), patientId));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (unpaid) ps.add(root.get("status").in(UNPAID_STATUSES));
            if (pattern != null) {
                ps.add(cb.or(
                        cb.like(cb.lower(root.<String>get("invoiceNo")), pattern),
                        matchingPatients.isEmpty() ? cb.disjunction() : root.get("patientId").in(matchingPatients)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };

        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Page<Invoice> result = invoiceRepository.findAll(spec, PageRequest.of(page, size, sort));
        return new PageResponse<>(toSummaries(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public BillingDto.InvoiceResponse get(Long id) {
        Long iid = tenantId(CurrentUser.get());
        return toDetail(invoiceRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id)));
    }

    @Transactional(readOnly = true)
    public BillingDto.Summary summary(LocalDate date) {
        Long iid = tenantId(CurrentUser.get());
        LocalDate day = date == null ? LocalDate.now(CLINIC_ZONE) : date;

        Map<String, BigDecimal> byMethod = new LinkedHashMap<>();
        for (PaymentMethod m : PaymentMethod.values()) byMethod.put(m.name(), BigDecimal.ZERO.setScale(2));
        BigDecimal collected = BigDecimal.ZERO.setScale(2);
        long count = 0;
        for (Object[] row : paymentRepository.summarize(iid, day.atStartOfDay(), day.plusDays(1).atStartOfDay())) {
            BigDecimal amount = money((BigDecimal) row[1]);
            byMethod.put(((PaymentMethod) row[0]).name(), amount);
            collected = collected.add(amount);
            count += ((Number) row[2]).longValue();
        }
        BigDecimal outstanding = invoiceRepository.outstanding(iid, UNPAID_STATUSES);
        return new BillingDto.Summary(day, collected, count, byMethod,
                outstanding == null ? BigDecimal.ZERO.setScale(2) : money(outstanding));
    }

    // ================================================================ invoices: commands

    @Transactional
    public BillingDto.InvoiceResponse createInvoice(BillingDto.CreateInvoiceRequest req) {
        AuthPrincipal user = CurrentUser.get();
        Long iid = tenantId(user);

        Encounter enc = encounterRepository.findByIdAndInstitutionId(req.encounterId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", req.encounterId()));
        if (invoiceRepository.existsByEncounterIdAndStatusNot(enc.getId(), InvoiceStatus.VOID)) {
            throw new ApiException(HttpStatus.CONFLICT, "An invoice already exists for this consultation");
        }
        patientRepository.findByIdAndInstitutionId(enc.getPatientId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", enc.getPatientId()));

        // Services: the auto-add ones plus any the cashier selected
        Map<Long, ServiceItem> chosen = new LinkedHashMap<>();
        serviceRepository.findByInstitutionIdAndActiveTrueAndAutoAddTrueOrderByNameAsc(iid)
                .forEach(s -> chosen.put(s.getId(), s));
        if (req.serviceIds() != null) {
            for (Long sid : req.serviceIds()) {
                ServiceItem s = serviceRepository.findByIdAndInstitutionId(sid, iid)
                        .filter(ServiceItem::isActive)
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                                "A selected service is not available"));
                chosen.putIfAbsent(s.getId(), s);
            }
        }

        Invoice inv = new Invoice();
        inv.setInstitutionId(iid);
        inv.setInvoiceNo(String.format("INV-%06d", invoiceRepository.nextNumber(iid, "INV")));
        inv.setPatientId(enc.getPatientId());
        inv.setEncounterId(enc.getId());
        inv.setStatus(InvoiceStatus.UNPAID);
        inv.setCreatedBy(user.userId());
        try {
            inv = invoiceRepository.saveAndFlush(inv);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "An invoice already exists for this consultation");
        }

        for (ServiceItem s : chosen.values()) {
            addLine(inv, iid, ItemType.SERVICE, null, s.getName(), 1, s.getPrice());
        }
        syncClinicalCharges(inv, iid);
        refresh(inv);
        return toDetail(inv);
    }

    /** Adds charges that appeared after the invoice was created (new lab results, newly dispensed medicines). */
    @Transactional
    public BillingDto.InvoiceResponse sync(Long id) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = lockOpen(id, iid);
        syncClinicalCharges(inv, iid);
        refresh(inv);
        return toDetail(inv);
    }

    @Transactional
    public BillingDto.InvoiceResponse addService(Long id, BillingDto.AddItemRequest req) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = lockOpen(id, iid);
        ServiceItem s = serviceRepository.findByIdAndInstitutionId(req.serviceId(), iid)
                .filter(ServiceItem::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected service is not available"));
        addLine(inv, iid, ItemType.SERVICE, null, s.getName(), req.quantity(), s.getPrice());
        refresh(inv);
        return toDetail(inv);
    }

    @Transactional
    public BillingDto.InvoiceResponse removeItem(Long id, Long itemId) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = lockOpen(id, iid);
        InvoiceItem item = itemRepository.findByIdAndInvoiceId(itemId, inv.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice item", itemId));
        if (item.getItemType() != ItemType.SERVICE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Laboratory and medicine charges come from the clinical record and cannot be removed");
        }
        BigDecimal paid = nz(paymentRepository.sumByInvoiceId(inv.getId()));
        BigDecimal newTotal = inv.getTotal().subtract(item.getLineTotal());
        if (paid.compareTo(newTotal) > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Payments already received exceed the new total. This line cannot be removed");
        }
        itemRepository.delete(item);
        itemRepository.flush();
        refresh(inv);
        return toDetail(inv);
    }

    @Transactional
    public BillingDto.InvoiceResponse pay(Long id, BillingDto.PaymentRequest req) {
        AuthPrincipal user = CurrentUser.get();
        Long iid = tenantId(user);
        Invoice inv = lockOpen(id, iid);
        refresh(inv);

        BigDecimal amount = money(req.amount());
        BigDecimal balance = inv.getTotal().subtract(inv.getAmountPaid());
        if (balance.signum() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "This invoice has no outstanding balance");
        }
        if (amount.compareTo(balance) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The amount exceeds the outstanding balance of " + balance.toPlainString());
        }
        String reference = blankToNull(req.reference());
        if (req.method() != PaymentMethod.CASH && reference == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A transaction reference is required for this method");
        }

        Payment pay = new Payment();
        pay.setInstitutionId(iid);
        pay.setInvoiceId(inv.getId());
        pay.setAmount(amount);
        pay.setMethod(req.method());
        pay.setReference(reference);
        pay.setReceiptNo(String.format("RCT-%06d", invoiceRepository.nextNumber(iid, "RCT")));
        pay.setReceivedBy(user.userId());
        pay.setPaidAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
        try {
            paymentRepository.saveAndFlush(pay);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "The payment could not be recorded. Please try again");
        }
        refresh(inv);
        return toDetail(inv);
    }

    @Transactional
    public BillingDto.InvoiceResponse voidInvoice(Long id, String reason) {
        Long iid = tenantId(CurrentUser.get());
        Invoice inv = lockOpen(id, iid);
        if (nz(paymentRepository.sumByInvoiceId(inv.getId())).signum() > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "An invoice with payments cannot be voided");
        }
        inv.setStatus(InvoiceStatus.VOID);
        inv.setVoidReason(reason.trim());
        inv.setVoidedAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
        invoiceRepository.save(inv);
        return toDetail(inv);
    }

    // ================================================================ helpers

    private Invoice lockOpen(Long id, Long iid) {
        Invoice inv = invoiceRepository.findForUpdate(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
        if (inv.getStatus() == InvoiceStatus.VOID) {
            throw new ApiException(HttpStatus.CONFLICT, "This invoice is void");
        }
        return inv;
    }

    private ServiceItem findService(Long id, Long iid) {
        return serviceRepository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Service", id));
    }

    private Long tenantId(AuthPrincipal user) {
        if (user.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return user.institutionId();
    }

    private InvoiceItem addLine(Invoice inv, Long iid, ItemType type, Long sourceId, String description,
                                int quantity, BigDecimal unitPrice) {
        InvoiceItem item = new InvoiceItem();
        item.setInstitutionId(iid);
        item.setInvoiceId(inv.getId());
        item.setItemType(type);
        item.setSourceId(sourceId);
        item.setDescription(description.length() > 200 ? description.substring(0, 200) : description);
        item.setQuantity(quantity);
        item.setUnitPrice(money(unitPrice));
        item.setLineTotal(money(unitPrice.multiply(BigDecimal.valueOf(quantity))));
        return itemRepository.save(item);
    }

    /**
     * Bills what was actually delivered: completed lab tests and dispensed medicine quantities.
     * Only the difference since the last sync is added, so nothing is billed twice.
     */
    private void syncClinicalCharges(Invoice inv, Long iid) {
        Long encounterId = inv.getEncounterId();

        Map<String, Integer> billed = new HashMap<>();
        for (InvoiceItem i : itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId())) {
            if (i.getSourceId() != null) billed.merge(i.getItemType() + ":" + i.getSourceId(), i.getQuantity(), Integer::sum);
        }

        // Laboratory: completed orders, quantity 1
        Specification<LabOrder> labSpec = (root, query, cb) -> cb.and(
                cb.equal(root.get("institutionId"), iid),
                cb.equal(root.get("encounterId"), encounterId),
                cb.equal(root.get("status"), LabOrderStatus.COMPLETED));
        for (LabOrder o : labOrderRepository.findAll(labSpec)) {
            if (billed.getOrDefault(ItemType.LAB + ":" + o.getId(), 0) < 1) {
                addLine(inv, iid, ItemType.LAB, o.getId(), o.getTestName(), 1, o.getPrice());
            }
        }

        // Pharmacy: dispensed quantity minus what is already billed
        Specification<Prescription> rxSpec = (root, query, cb) -> cb.and(
                cb.equal(root.get("institutionId"), iid),
                cb.equal(root.get("encounterId"), encounterId));
        List<Long> rxIds = prescriptionRepository.findAll(rxSpec).stream().map(Prescription::getId).toList();
        if (!rxIds.isEmpty()) {
            for (PrescriptionItem it : prescriptionItemRepository.findByPrescriptionIdInOrderByIdAsc(rxIds)) {
                int delta = it.getQuantityDispensed()
                        - billed.getOrDefault(ItemType.MEDICATION + ":" + it.getId(), 0);
                if (delta > 0) {
                    addLine(inv, iid, ItemType.MEDICATION, it.getId(), it.getMedicationName(), delta, it.getUnitPrice());
                }
            }
        }
    }

    /** Recalculates total, amount paid and status from the items and payments. */
    private void refresh(Invoice inv) {
        if (inv.getStatus() == InvoiceStatus.VOID) return;
        List<InvoiceItem> items = itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId());
        BigDecimal total = items.stream().map(InvoiceItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paid = nz(paymentRepository.sumByInvoiceId(inv.getId()));
        inv.setTotal(money(total));
        inv.setAmountPaid(money(paid));
        if (!items.isEmpty() && paid.compareTo(total) >= 0) inv.setStatus(InvoiceStatus.PAID);
        else if (paid.signum() > 0) inv.setStatus(InvoiceStatus.PARTIALLY_PAID);
        else inv.setStatus(InvoiceStatus.UNPAID);
        invoiceRepository.save(inv);
    }

    private List<BillingDto.InvoiceSummary> toSummaries(List<Invoice> invoices) {
        if (invoices.isEmpty()) return List.of();
        Map<Long, Patient> patients = patientRepository
                .findAllById(invoices.stream().map(Invoice::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
        return invoices.stream().map(i -> {
            Patient pt = patients.get(i.getPatientId());
            return new BillingDto.InvoiceSummary(i.getId(), i.getInvoiceNo(), i.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(), i.getStatus(), i.getTotal(), i.getAmountPaid(),
                    i.getTotal().subtract(i.getAmountPaid()), i.getCreatedAt());
        }).toList();
    }

    private BillingDto.InvoiceResponse toDetail(Invoice inv) {
        Patient pt = patientRepository.findById(inv.getPatientId()).orElse(null);
        Encounter enc = encounterRepository.findById(inv.getEncounterId()).orElse(null);
        List<InvoiceItem> items = itemRepository.findByInvoiceIdOrderByIdAsc(inv.getId());
        List<Payment> payments = paymentRepository.findByInvoiceIdOrderByIdAsc(inv.getId());

        Set<Long> userIds = new HashSet<>();
        if (inv.getCreatedBy() != null) userIds.add(inv.getCreatedBy());
        if (enc != null) userIds.add(enc.getDoctorId());
        payments.forEach(pay -> { if (pay.getReceivedBy() != null) userIds.add(pay.getReceivedBy()); });
        Map<Long, AppUser> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));

        List<BillingDto.PaymentResponse> paymentResponses = payments.stream().map(pay -> new BillingDto.PaymentResponse(
                pay.getId(), pay.getReceiptNo(), pay.getAmount(), pay.getMethod(), pay.getReference(), pay.getPaidAt(),
                pay.getReceivedBy() != null && users.containsKey(pay.getReceivedBy())
                        ? users.get(pay.getReceivedBy()).getFullName() : null)).toList();

        return new BillingDto.InvoiceResponse(
                inv.getId(), inv.getInvoiceNo(), inv.getPatientId(),
                pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                pt == null ? null : pt.getMrn(), inv.getEncounterId(),
                enc != null && users.containsKey(enc.getDoctorId()) ? users.get(enc.getDoctorId()).getFullName() : null,
                enc == null ? null : enc.getVisitDate(), inv.getStatus(), inv.getTotal(), inv.getAmountPaid(),
                inv.getTotal().subtract(inv.getAmountPaid()), inv.getCreatedAt(),
                inv.getCreatedBy() != null && users.containsKey(inv.getCreatedBy())
                        ? users.get(inv.getCreatedBy()).getFullName() : null,
                inv.getVoidReason(), inv.getVoidedAt(),
                items.stream().map(BillingDto.ItemResponse::from).toList(), paymentResponses);
    }

    private BigDecimal money(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}