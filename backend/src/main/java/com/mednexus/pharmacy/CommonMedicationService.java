package com.mednexus.pharmacy;

import com.mednexus.common.ApiException;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CommonMedicationService {

    private final CommonMedicationRepository commonRepository;
    private final MedicationRepository medicationRepository;

    @Transactional(readOnly = true)
    public List<CommonMedicationDto.Response> list() {
        return commonRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(CommonMedicationDto::from).toList();
    }

    @Transactional
    public CommonMedicationDto.Response create(CommonMedicationDto.Request request) {
        requireSuperAdmin();
        String strength = request.strength() == null ? "" : request.strength().trim();
        if (commonRepository.existsByNameIgnoreCaseAndStrengthIgnoreCaseAndForm(
                request.name().trim(), strength, request.form())) {
            throw new ApiException(HttpStatus.CONFLICT, "This medicine already exists in the common catalogue");
        }
        CommonMedication item = new CommonMedication();
        item.setName(request.name().trim());
        item.setStrength(strength.isBlank() ? null : strength);
        item.setForm(request.form());
        item.setDispensingUnit(request.dispensingUnit().trim());
        item.setActive(true);
        return CommonMedicationDto.from(commonRepository.save(item));
    }

    @Transactional
    public CommonMedicationDto.ImportResult importIntoInstitution(List<Long> ids) {
        var user = CurrentUser.get();
        if (user.role() != Role.INSTITUTION_ADMIN && user.role() != Role.PHARMACIST) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only institution administrators and pharmacists can import medicines");
        }
        if (user.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "An institution account is required");
        }
        if (ids == null || ids.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select at least one medicine to import");
        }

        int imported = 0;
        int skipped = 0;
        for (Long id : ids.stream().distinct().toList()) {
            CommonMedication common = commonRepository.findById(id)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Common medicine not found: " + id));
            if (!common.isActive()) {
                skipped++;
                continue;
            }
            String strength = common.getStrength() == null ? "" : common.getStrength();
            if (medicationRepository.existsDuplicate(user.institutionId(), common.getName(),
                    strength, common.getForm(), -1L)) {
                skipped++;
                continue;
            }
            Medication medication = new Medication();
            medication.setInstitutionId(user.institutionId());
            medication.setName(common.getName());
            medication.setStrength(common.getStrength());
            medication.setForm(common.getForm());
            medication.setDispensingUnit(common.getDispensingUnit());
            medication.setReorderLevel(0);
            medication.setUnitPrice(java.math.BigDecimal.ZERO);
            medication.setActive(true);
            medicationRepository.save(medication);
            imported++;
        }
        return new CommonMedicationDto.ImportResult(imported, skipped);
    }

    private void requireSuperAdmin() {
        if (CurrentUser.get().role() != Role.SUPER_ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the platform administrator can manage the common catalogue");
        }
    }
}
