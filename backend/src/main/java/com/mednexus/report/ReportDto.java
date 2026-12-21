package com.mednexus.report;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class ReportDto {

    private ReportDto() {}

    public record Summary(LocalDate from, LocalDate to, long newPatients, long consultations, long labOrders,
                          long radiologyStudies, long prescriptions, long referralsSent, long referralsReceived,
                          long invoices, BigDecimal revenue, BigDecimal outstanding) {}
}
