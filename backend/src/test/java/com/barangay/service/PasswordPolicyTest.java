package com.barangay.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.barangay.exception.ApiException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Guards the birth-date and password rules (ISS-01 regression coverage). */
class PasswordPolicyTest {

    @Test
    void rejectsFutureBirthDate() {
        assertThrows(ApiException.class,
                () -> PasswordPolicy.validateDob(LocalDate.now().plusDays(1)));
    }

    @Test
    void rejectsUnrealisticBirthYear() {
        assertThrows(ApiException.class,
                () -> PasswordPolicy.validateDob(LocalDate.of(1800, 1, 1)));
    }

    @Test
    void rejectsNullBirthDate() {
        assertThrows(ApiException.class, () -> PasswordPolicy.validateDob(null));
    }

    @Test
    void acceptsReasonableBirthDate() {
        assertDoesNotThrow(() -> PasswordPolicy.validateDob(LocalDate.of(1995, 3, 14)));
    }

    @Test
    void rejectsWeakNewPassword() {
        assertThrows(ApiException.class,
                () -> PasswordPolicy.validateNewPassword("weak", "weak"));
    }

    @Test
    void rejectsMismatchedConfirmation() {
        assertThrows(ApiException.class,
                () -> PasswordPolicy.validateNewPassword("StrongPass1!", "StrongPass2!"));
    }

    @Test
    void acceptsStrongMatchingPassword() {
        assertDoesNotThrow(
                () -> PasswordPolicy.validateNewPassword("StrongPass1!", "StrongPass1!"));
    }

    @Test
    void normalizesAndValidatesPhone() {
        assertEquals("+639171234567", PasswordPolicy.normalizeAndValidatePhone("+63 917 123 4567"));
        assertThrows(ApiException.class,
                () -> PasswordPolicy.normalizeAndValidatePhone("0917"));
    }
}
