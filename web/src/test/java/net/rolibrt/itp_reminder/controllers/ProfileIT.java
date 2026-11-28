package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.TrustedDevice;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.TrustedDeviceRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The profile page: two-factor setup and trusted devices. */
class ProfileIT extends IntegrationTest {

    @Autowired
    private WebUserRepository users;

    @Autowired
    private TrustedDeviceRepository devices;

    private WebUser maria;

    @BeforeEach
    void createUser() {
        maria = data.user("maria", Role.MODERATOR);
    }

    private TrustedDevice device(WebUser owner, String token) {
        TrustedDevice device = new TrustedDevice();
        device.setUserId(owner.getId());
        device.setToken(token);
        device.setCreatedAt(Instant.now());
        device.setExpiresAt(Instant.now().plus(Duration.ofDays(30)));
        return devices.save(device);
    }

    private String storedSecret() {
        return users.findById(maria.getId()).orElseThrow().getSecret();
    }

    @Test
    void withoutTwoFactorTheProfileShowsASetupQrCodeWithAStableSecret() throws Exception {
        mvc.perform(get("/profile").with(loggedInAs(maria)))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("qrCodeBase64"));
        String secret = storedSecret();

        mvc.perform(get("/profile").with(loggedInAs(maria)));

        assertThat(secret).isNotBlank();
        assertThat(storedSecret()).isEqualTo(secret);
    }

    @Test
    void theProfileMarksTheDeviceInUse() throws Exception {
        TrustedDevice thisDevice = device(maria, "token-this");
        device(maria, "token-other");

        mvc.perform(get("/profile").with(loggedInAs(maria)).cookie(new Cookie("trusted_device", "token-this")))
                .andExpect(model().attribute("currentDevice", thisDevice.getId()));
    }

    @Test
    void aUserRemovesTheirOwnTrustedDevice() throws Exception {
        TrustedDevice device = device(maria, "token-maria");

        mvc.perform(post("/profile/remove-device/" + device.getId()).with(loggedInAs(maria)).with(csrf()))
                .andExpect(redirectedUrl("/profile"));

        assertThat(devices.findById(device.getId())).isEmpty();
    }

    @Test
    void aUserCannotRemoveTheDeviceOfSomeoneElse() throws Exception {
        TrustedDevice device = device(data.user("ion", Role.MODERATOR), "token-ion");

        mvc.perform(post("/profile/remove-device/" + device.getId()).with(loggedInAs(maria)).with(csrf()))
                .andExpect(redirectedUrl("/profile"));

        assertThat(devices.findById(device.getId())).isPresent();
    }
}
