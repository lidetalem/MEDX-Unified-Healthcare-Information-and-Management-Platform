package com.mednexus.ai;

import java.util.List;

public final class ClinicalSupportDto {

    private ClinicalSupportDto() {}

    public record Alert(String severity, String message) {}

    public record Response(List<Alert> alerts, boolean aiAvailable, String aiSummary, String disclaimer) {}
}
