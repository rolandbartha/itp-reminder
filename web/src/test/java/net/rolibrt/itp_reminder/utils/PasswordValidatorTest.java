package net.rolibrt.itp_reminder.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordValidatorTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Short1A", "alllowercase1", "ALLUPPERCASE1", "NoDigitsHere"})
    void passwordsWithoutEightCharactersUpperLowerAndDigitAreWeak(String password) {
        assertThat(PasswordValidator.isWeakPassword(password)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Passw0rd1", "Abcdefg1", "Longer and Strong 42"})
    void passwordsWithEightCharactersUpperLowerAndDigitAreStrong(String password) {
        assertThat(PasswordValidator.isWeakPassword(password)).isFalse();
    }
}
