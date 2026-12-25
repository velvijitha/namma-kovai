package com.nammakovai.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Asks the application for ALL its addresses and tries each one without a login. When somebody
 * opens a new address by mistake, this test fails until the address is added to the list here.
 */
@IntegrationTest
class OpenAddressesTests {

    private static final Set<String> OPEN = Set.of(
            "GET /api/v1/areas", "GET /api/v1/areas/{slug}", "GET /api/v1/categories", "GET /api/v1/cuisines",
            "GET /api/v1/destinations", "GET /api/v1/events", "GET /api/v1/events/{slug}", "GET /api/v1/places",
            "GET /api/v1/places/did-you-mean", "GET /api/v1/places/filter-options", "GET /api/v1/places/{slug}",
            "GET /api/v1/places/{placeId}/reviews", "GET /api/v1/restaurants",
            "POST /api/v1/auth/login", "POST /api/v1/auth/logout", "POST /api/v1/auth/register");

    @Autowired
    private TestBrowser browser;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    @Test
    void onlyTheseAddressesWorkWithoutALogin() {
        Set<String> open = new TreeSet<>();
        int tried = 0;
        for (var info : mapping.getHandlerMethods().keySet()) {
            for (String path : info.getPatternValues()) {
                if (!path.startsWith("/api/")) {
                    continue; // Swagger UI, which production switches off
                }
                assertThat(info.getMethodsCondition().getMethods()).as(path + " says which methods it accepts").isNotEmpty();
                for (RequestMethod method : info.getMethodsCondition().getMethods()) {
                    tried++;
                    String json = method == RequestMethod.GET || method == RequestMethod.DELETE ? null : "{}";
                    int status = browser.send(HttpMethod.valueOf(method.name()), path.replaceAll("\\{[^}]+}", "1"), null, json)
                            .getResponse().getStatus();
                    if (status != 401) {
                        open.add(method + " " + path);
                    }
                }
            }
        }
        assertThat(open).containsExactlyInAnyOrderElementsOf(OPEN);
        assertThat(tried).as("the list of addresses was really read").isGreaterThan(50);
    }
}
