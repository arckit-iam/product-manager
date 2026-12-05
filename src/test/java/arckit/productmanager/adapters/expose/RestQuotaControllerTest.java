// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import arckit.productmanager.domain.exception.QuotaExceededException;
import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;
import arckit.productmanager.domain.model.QuotaUsage;
import arckit.productmanager.domain.service.QuotaManager;

@WebMvcTest(RestQuotaController.class)
@ContextConfiguration(classes = {RestQuotaController.class, SecurityConfig.class,
        RestQuotaControllerTest.TestDecoderConfig.class})
@Import(arckit.productmanager.domain.exception.BusinessExceptionHandler.class)
class RestQuotaControllerTest {

    private static final String RULE = "{\"kind\":\"ACCOUNT\",\"accountType\":\"batch\",\"max\":3}";

    @TestConfiguration
    static class TestDecoderConfig {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> switch (token) {
                case "admin" -> jwt(List.of("ARC_ADMIN"), null);
                case "publisher" -> jwt(List.of("ARC_PUBLISHER"), null);
                case "reader" -> jwt(List.of("ARC_READER"), null);
                case "owner" -> jwt(List.of("ARC_OWNER"), List.of("Compta"));
                default -> throw new BadJwtException("jeton invalide");
            };
        }

        private static Jwt jwt(List<String> roles, List<String> products) {
            Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "RS256").subject("alice")
                    .claim("roles", roles);
            if (products != null) {
                builder.claim("products", products);
            }
            return builder.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        }
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private QuotaManager manager;

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static QuotaRequest request(String product) {
        QuotaRequest request = new QuotaRequest();
        request.setId(7L);
        request.setProduct(product);
        request.setKind(QuotaKind.ACCOUNT);
        request.setAccountType("batch");
        request.setCurrentMax(3);
        request.setRequestedMax(8);
        return request;
    }

    @Test
    void ownerReadsTheUsageOfItsProductsOnly() throws Exception {
        when(manager.getUsage("compta")).thenReturn(List.of(
                new QuotaUsage(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 3), 3)));

        mvc.perform(get("/products/compta/quotas").header("Authorization", bearer("owner")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].max").value(3))
                .andExpect(jsonPath("$[0].used").value(3))
                .andExpect(jsonPath("$[0].reached").value(true));
        mvc.perform(get("/products/paie/quotas").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyAdministratorsChangeQuotasAndDefaults() throws Exception {
        when(manager.setRule(eq("compta"), any())).thenReturn(
                new QuotaUsage(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 3), 0));
        when(manager.setDefault(any())).thenReturn(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 3));

        mvc.perform(put("/products/compta/quotas").header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isOk());
        mvc.perform(put("/quota-defaults").header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isOk());
        mvc.perform(delete("/products/compta/quotas?kind=ACCOUNT&accountType=batch")
                        .header("Authorization", bearer("admin")))
                .andExpect(status().isNoContent());
        verify(manager).deleteRule("compta", QuotaKind.ACCOUNT, "batch", null);

        for (String caller : List.of("owner", "publisher")) {
            mvc.perform(put("/products/compta/quotas").header("Authorization", bearer(caller))
                            .contentType(MediaType.APPLICATION_JSON).content(RULE))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/quota-defaults").header("Authorization", bearer(caller))
                            .contentType(MediaType.APPLICATION_JSON).content(RULE))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/quota-defaults?kind=GROUP").header("Authorization", bearer(caller)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/products/compta/quotas").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isForbidden());
    }

    @Test
    void defaultsAreReadableByEveryone() throws Exception {
        when(manager.getDefaults()).thenReturn(List.of(new QuotaRule(QuotaKind.GROUP, null, null, 5)));

        mvc.perform(get("/quota-defaults").header("Authorization", bearer("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].max").value(5));
    }

    @Test
    void ownerRequestsAnIncreaseOnItsProductOnly() throws Exception {
        when(manager.requestIncrease(eq("compta"), eq(QuotaKind.ACCOUNT), eq("batch"), isNull(), eq(8),
                eq("nouveau lot"), eq("alice"))).thenReturn(request("compta"));
        String body = "{\"kind\":\"ACCOUNT\",\"accountType\":\"batch\",\"requestedMax\":8,\"reason\":\"nouveau lot\"}";

        mvc.perform(post("/products/compta/quota-requests").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requestedMax").value(8));
        mvc.perform(post("/products/paie/quota-requests").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(post("/products/compta/quota-requests").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void requestsAndNotificationsAreFilteredByPerimeter() throws Exception {
        when(manager.getRequests(null, QuotaStatus.PENDING)).thenReturn(List.of(request("compta"), request("paie")));
        QuotaNotification mine = new QuotaNotification();
        mine.setProduct("compta");
        mine.setEventType("REACHED");
        mine.setKind(QuotaKind.GROUP);
        QuotaNotification other = new QuotaNotification();
        other.setProduct("paie");
        other.setEventType("REACHED");
        other.setKind(QuotaKind.GROUP);
        when(manager.getNotifications(null, true)).thenReturn(List.of(mine, other));

        mvc.perform(get("/quota-requests?status=PENDING").header("Authorization", bearer("owner")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/quota-requests?status=PENDING").header("Authorization", bearer("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/quota-notifications?unread=true").header("Authorization", bearer("owner")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventType").value("REACHED"));
    }

    @Test
    void onlyAdministratorsDecideOnRequests() throws Exception {
        QuotaRequest approved = request("compta");
        approved.setStatus(QuotaStatus.APPROVED);
        when(manager.approve(eq(7L), eq(6), eq("ok"), eq("alice"))).thenReturn(approved);
        QuotaRequest rejected = request("compta");
        rejected.setStatus(QuotaStatus.REJECTED);
        when(manager.reject(eq(7L), isNull(), eq("alice"))).thenReturn(rejected);

        mvc.perform(post("/quota-requests/7/approve").header("Authorization", bearer("admin"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"max\":6,\"comment\":\"ok\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/quota-requests/7/reject").header("Authorization", bearer("admin")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(post("/quota-requests/7/approve").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerMarksItsNotificationsAsRead() throws Exception {
        QuotaNotification read = new QuotaNotification();
        read.setId(3L);
        read.setProduct("compta");
        read.setEventType("REACHED");
        read.setKind(QuotaKind.ACCOUNT);
        when(manager.markRead("compta", 3L)).thenReturn(read);

        mvc.perform(post("/products/compta/quota-notifications/3/read").header("Authorization", bearer("owner")))
                .andExpect(status().isOk());
        mvc.perform(post("/products/paie/quota-notifications/3/read").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
    }

    @Test
    void aQuotaExceededErrorIsAConflict() throws Exception {
        when(manager.getUsage("compta")).thenThrow(new QuotaExceededException("Quota reached"));

        mvc.perform(get("/products/compta/quotas").header("Authorization", bearer("admin")))
                .andExpect(status().isConflict());
    }
}
