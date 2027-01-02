package com.mednexus.billing;

import com.mednexus.user.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApprovalRulesTest {

    @Test
    void onlyTheRightRolesGrantEachException() {
        assertTrue(ChargeService.mayGrant(Role.DOCTOR, AuthorizationType.EMERGENCY));
        assertFalse(ChargeService.mayGrant(Role.DOCTOR, AuthorizationType.CREDIT));
        assertFalse(ChargeService.mayGrant(Role.CASHIER, AuthorizationType.CREDIT));
        assertTrue(ChargeService.mayGrant(Role.CASHIER, AuthorizationType.INSURANCE));
        assertTrue(ChargeService.mayGrant(Role.INSTITUTION_ADMIN, AuthorizationType.CREDIT));
        for (AuthorizationType type : AuthorizationType.values()) {
            assertFalse(ChargeService.mayGrant(Role.PHARMACIST, type));
            assertFalse(ChargeService.mayGrant(Role.LAB_TECHNICIAN, type));
        }
    }
}
