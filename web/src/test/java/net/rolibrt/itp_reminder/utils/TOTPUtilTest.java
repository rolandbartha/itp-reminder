package net.rolibrt.itp_reminder.utils;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class TOTPUtilTest {

    private static final GoogleAuthenticator AUTHENTICATOR_APP = new GoogleAuthenticator();

    @Test
    void theCodeFromTheAuthenticatorAppIsAccepted() {
        String secret = TOTPUtil.generateSecretKey().getKey();

        assertThat(TOTPUtil.isCodeValid(secret, AUTHENTICATOR_APP.getTotpPassword(secret))).isTrue();
    }

    @Test
    void aCodeForAnotherSecretIsRefused() {
        String secret = TOTPUtil.generateSecretKey().getKey();
        String otherSecret = TOTPUtil.generateSecretKey().getKey();

        assertThat(TOTPUtil.isCodeValid(secret, AUTHENTICATOR_APP.getTotpPassword(otherSecret))).isFalse();
    }

    @Test
    void theQrCodeLinkNamesTheAppAndTheUser() {
        assertThat(TOTPUtil.getQRBarcodeURL("maria", "ABCDEF"))
                .isEqualTo("otpauth://totp/ITP+Reminder%3Amaria?secret=ABCDEF&issuer=ITP+Reminder");
    }

    @Test
    void theClientAddressComesFromTheProxyHeaderWhenThereIsOne() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        assertThat(TOTPUtil.getClientIp(request)).isEqualTo("10.0.0.1");

        request.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.1");
        assertThat(TOTPUtil.getClientIp(request)).isEqualTo("203.0.113.7");
    }
}
