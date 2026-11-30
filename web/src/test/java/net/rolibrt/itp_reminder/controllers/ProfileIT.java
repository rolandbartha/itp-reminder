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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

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

    /** The profile in English, in the new or the classic design, as maria sees it with two-step login on. */
    private String profileWithTwoFactor(String design) throws Exception {
        maria.setTwoFactorEnabled(true);
        maria.setSecret("JBSWY3DPEHPK3PXP");
        users.save(maria);
        // The session of a user who entered the code (TrafficFilter sends the others to /2fa/enter-code)
        return mvc.perform(get("/profile").with(loggedInAs(maria)).sessionAttr("TWO_FACTOR_AUTHENTICATED", true)
                        .cookie(new Cookie("lang", "en"), new Cookie("design", design)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void withoutATrustedDeviceTheDevicesCardSaysSoInsteadOfShowingAnEmptyList(String design) throws Exception {
        String html = profileWithTwoFactor(design);

        assertThat(html).contains(">Your devices<")
                .containsPattern("<p id=\"no-devices\"[^>]*>You have no trusted devices\\. [^<]+</p>")
                .doesNotContain("class=\"device-list\"", "class=\"table-responsive\"", "/profile/remove-device/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"clarity", "classic"})
    void withATrustedDeviceTheDevicesCardListsItWithoutTheEmptyText(String design) throws Exception {
        TrustedDevice device = device(maria, "token-maria");

        String html = profileWithTwoFactor(design);

        assertThat(html).contains("/profile/remove-device/" + device.getId())
                .doesNotContain("id=\"no-devices\"", "You have no trusted devices");
    }

    @Test
    void theClassicDeviceTableWritesEnglishDatesDayFirst() throws Exception {
        TrustedDevice device = device(maria, "token-maria");
        device.setCreatedAt(LocalDateTime.of(2025, 9, 30, 14, 5).atZone(ZoneId.systemDefault()).toInstant());
        // In the future: the nightly cleanup deletes expired devices
        device.setExpiresAt(LocalDateTime.of(2099, 10, 7, 14, 5).atZone(ZoneId.systemDefault()).toInstant());
        devices.save(device);

        String html = profileWithTwoFactor("classic");

        // Not "September 30, 2025 14:05"
        assertThat(html).contains("<td>30 September 2025, 14:05</td>", "<td>7 October 2099, 14:05</td>");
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
