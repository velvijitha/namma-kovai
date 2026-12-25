package com.nammakovai.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nammakovai.admin.AdminOverviewService;
import com.nammakovai.audit.AuditService;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.place.AdminImageService;
import com.nammakovai.place.AdminPlaceService;
import com.nammakovai.review.ModerationService;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Both locks in front of the admin features. New admin addresses are checked automatically. */
@IntegrationTest
class AdminAccessTests {

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Autowired
    private TestBrowser browser;

    @Autowired
    private AdminPlaceService places;

    @Autowired
    private AdminOverviewService overview;

    @Autowired
    private AdminImageService images;

    @Autowired
    private ModerationService moderation;

    @Autowired
    private AuditService audit;

    private record Endpoint(HttpMethod method, String uri) {
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void firstLockEveryAdminAddressNeedsTheAdminRole() {
        List<Endpoint> endpoints = new ArrayList<>();
        requestMappingHandlerMapping.getHandlerMethods().keySet().forEach(mapping ->
                mapping.getPatternValues().stream().filter(path -> path.startsWith("/api/v1/admin")).forEach(path ->
                        mapping.getMethodsCondition().getMethods().forEach(method ->
                                endpoints.add(new Endpoint(method.asHttpMethod(), path.replaceAll("\\{\\w+}", "1"))))));
        assertThat(endpoints).hasSizeGreaterThan(15);

        String citizen = browser.registerNewUser().accessToken();
        for (Endpoint endpoint : endpoints) {
            assertThat(browser.send(endpoint.method(), endpoint.uri(), null, "{}"))
                    .as("visitor: " + endpoint).hasStatus(401);
            assertThat(browser.send(endpoint.method(), endpoint.uri(), citizen, "{}"))
                    .as("citizen: " + endpoint).hasStatus(403);
        }
    }

    /** Even if the rule for the address were wrong, the service itself still refuses. */
    @Test
    void secondLockTheServicesCheckTheRoleThemselves() {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("1", null, "ROLE_CITIZEN"));
        PageParams page = new PageParams(0, 10);

        assertThatThrownBy(() -> overview.load()).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> places.list(null, null, null, null, page)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> places.archive(1L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> images.delete(1L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> moderation.unhide(1L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> audit.find(null, null, page)).isInstanceOf(AccessDeniedException.class);
    }
}
