package net.rolibrt.itp_reminder.config;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import net.rolibrt.itp_reminder.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.servlet.resource.ResourceUrlProvider;

import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CSS, JavaScript and WebJars: hashed URLs, long cache, compression, and no login needed. */
class StaticResourcesIT extends IntegrationTest {

    private static final String BOOTSTRAP_CSS = "/webjars/bootstrap/css/bootstrap.min.css";
    private static final String BOOTSTRAP_JS = "/webjars/bootstrap/js/bootstrap.bundle.min.js";
    private static final String ICONS_CSS = "/webjars/bootstrap-icons/font/bootstrap-icons.min.css";
    private static final String HASH = "-[0-9a-f]{32}";
    private static final String ONE_YEAR = "max-age=31536000, public";

    @Autowired
    private ResourceUrlProvider urls;

    @Autowired
    private WebUserRepository users;

    /** The URL that pages get for a plain path, the same way ResourceUrlEncodingFilter does it. */
    private String hashed(String path) {
        String url = urls.getForLookupPath(path);
        assertThat(url).as("hashed URL of " + path).isNotNull();
        return url;
    }

    private HttpResponse<String> fetch(String path) throws Exception {
        return send(request(path));
    }

    private static String header(HttpResponse<?> response, String name) {
        return response.headers().firstValue(name).orElse("");
    }

    @Test
    void assetUrlsCarryTheLibraryVersionAndAContentHash() {
        assertThat(hashed(BOOTSTRAP_CSS)).matches("/webjars/bootstrap/\\d+\\.\\d+\\.\\d+/css/bootstrap\\.min" + HASH + "\\.css");
        assertThat(hashed(BOOTSTRAP_JS)).matches("/webjars/bootstrap/\\d+\\.\\d+\\.\\d+/js/bootstrap\\.bundle\\.min" + HASH + "\\.js");
        assertThat(hashed("/css/style.css")).matches("/css/style" + HASH + "\\.css");
        assertThat(hashed("/js/details.js")).matches("/js/details" + HASH + "\\.js");
    }

    @Test
    void hashedAssetsAreServedWithoutLoginAndCachedForAYear() throws Exception {
        for (String path : new String[]{BOOTSTRAP_CSS, BOOTSTRAP_JS, ICONS_CSS, "/css/style.css", "/images/logo.png"}) {
            HttpResponse<String> response = fetch(hashed(path));

            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(header(response, "Cache-Control")).as(path).isEqualTo(ONE_YEAR);
        }
    }

    @Test
    void theServedBootstrapIsTheVersionInTheUrl() throws Exception {
        String url = hashed(BOOTSTRAP_CSS);
        String version = url.split("/")[3];

        assertThat(fetch(url).body()).containsPattern("Bootstrap\\s+v" + Pattern.quote(version) + "\\b");
    }

    @Test
    void theIconFontLinksInsideTheCssAreHashedAndServed() throws Exception {
        String cssUrl = hashed(ICONS_CSS);
        String css = fetch(cssUrl).body();
        Matcher font = Pattern.compile("url\\(\"?(/webjars/bootstrap-icons/[^\")?]+/bootstrap-icons" + HASH + "\\.woff2)").matcher(css);
        assertThat(font.find()).as("hashed woff2 link in " + cssUrl).isTrue();

        HttpResponse<String> response = fetch(font.group(1));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(header(response, "Cache-Control")).isEqualTo(ONE_YEAR);
    }

    @Test
    void largeTextFilesAreCompressed() throws Exception {
        HttpResponse<String> response = send(request(hashed(BOOTSTRAP_CSS)).header("Accept-Encoding", "gzip"));

        assertThat(header(response, "Content-Encoding")).isEqualTo("gzip");
    }

    @Test
    void pagesLinkTheHashedLocalAssets() throws Exception {
        String page = fetch("/login").body();

        assertThat(page)
                .contains(hashed(BOOTSTRAP_CSS), hashed(ICONS_CSS), hashed("/css/style.css"), hashed(BOOTSTRAP_JS))
                .doesNotContain("cdn.jsdelivr.net/npm/bootstrap");
    }

    @Test
    void pagesAreNotCached() throws Exception {
        assertThat(header(fetch("/login"), "Cache-Control")).contains("no-store");
    }

    @Test
    void plainAssetUrlsAreCheckedAgainEachTime() throws Exception {
        HttpResponse<String> response = fetch("/css/style.css");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(header(response, "Cache-Control")).isEqualTo("no-cache");
        String lastModified = header(response, "Last-Modified");
        assertThat(lastModified).isNotBlank();
        assertThat(send(request("/css/style.css").header("If-Modified-Since", lastModified)).statusCode()).isEqualTo(304);
    }

    @Test
    void anUnknownAssetIsNotFound() throws Exception {
        assertThat(fetch("/webjars/bootstrap/css/no-such-file.css").statusCode()).isEqualTo(404);
    }

    @Test
    void aMissingHashedAssetIsNotCached() throws Exception {
        HttpResponse<String> response = fetch("/css/style-0123456789abcdef0123456789abcdef.css");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
    }

    @Test
    void assetsLoadWhileTheUserStillHasToEnterTheTwoFactorCode() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);
        maria.setSecret(new GoogleAuthenticator().createCredentials().getKey());
        maria.setTwoFactorEnabled(true);
        users.save(maria);
        MockHttpSession session = (MockHttpSession) mvc.perform(formLogin("/login").user("maria").password(TestData.PASSWORD))
                .andReturn().getRequest().getSession(false);

        mvc.perform(get("/home").session(session)).andExpect(redirectedUrl("/2fa/enter-code"));
        mvc.perform(get("/2fa/enter-code").session(session))
                .andExpect(content().string(containsString(hashed(BOOTSTRAP_CSS))));
        mvc.perform(get(BOOTSTRAP_CSS).session(session)).andExpect(status().isOk());
        mvc.perform(get("/css/style.css").session(session)).andExpect(status().isOk());
    }
}
