package com.mednexus.pharmacy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CommonMedicationDto {
    private CommonMedicationDto() {}

    public record Request(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 40) String strength,
            @NotNull MedicationForm form,
            @NotBlank @Size(max = 20) String dispensingUnit) {}

    public record Response(Long id, String name, String strength, MedicationForm form,
                           String label, String dispensingUnit) {}

    public record ImportRequest(@NotNull java.util.List<@NotNull Long> medicationIds) {}
    public record ImportResult(int imported, int skipped) {}

    static Response from(CommonMedication item) {
        String form = item.getForm().name();
        String readableForm = form.charAt(0) + form.substring(1).toLowerCase();
        String label = item.getName() + (item.getStrength() == null ? "" : " " + item.getStrength())
                + " " + readableForm;
        return new Response(item.getId(), item.getName(), item.getStrength(), item.getForm(),
                label, item.getDispensingUnit());
    }
}
