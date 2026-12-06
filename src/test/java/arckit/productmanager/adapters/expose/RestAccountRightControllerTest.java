// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountProfile;
import arckit.productmanager.domain.service.AccountManager;
import arckit.productmanager.domain.service.AccountRightManager;

@WebMvcTest(RestAccountRightController.class)
@ContextConfiguration(classes = {RestAccountRightController.class, SecurityConfig.class,
        RestAccountRightControllerTest.TestDecoderConfig.class})
@Import(arckit.productmanager.domain.exception.BusinessExceptionHandler.class)
class RestAccountRightControllerTest {

    @TestConfiguration
    static class TestDecoderConfig {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> switch (token) {
                case "publisher" -> jwt(List.of("ARC_PUBLISHER"), null);
                case "reader" -> jwt(List.of("ARC_READER"), null);
                case "owner" -> jwt(List.of("ARC_OWNER"), List.of("Compta"));
                default -> throw new BadJwtException("jeton invalide");
            };
        }

        private static Jwt jwt(List<String> roles, List<String> products) {
            Jwt.Builder builder = Jwt.withTokenValue("t").header("alg", "RS256").subject("carol")
                    .claim("roles", roles);
            if (products != null) {
                builder.claim("products", products);
            }
            return builder.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        }
    }

    private static final String BODY = "{\"profile\":\"compta-lecture\",\"endDate\":\"2099-12-31\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AccountRightManager rights;

    @MockitoBean
    private AccountManager accounts;

    private static Account account(String product) {
        Account account = new Account();
        account.setIdentifier("svc-compta-batch");
        account.setProduct(product);
        return account;
    }

    private static AccountProfile assignment() {
        AccountProfile assignment = new AccountProfile();
        assignment.setAccount("svc-compta-batch");
        assignment.setProduct("compta");
        assignment.setProfile("compta-lecture");
        return assignment;
    }

    @BeforeEach
    void accountExists() {
        when(accounts.getAccount("svc-compta-batch")).thenReturn(account("compta"));
        when(accounts.getAccount("foreign")).thenReturn(account("paie"));
    }

    @Test
    void theOwnerAssignsAndReadsTheRightsOfItsAccountsAndSigns() throws Exception {
        when(rights.assign(eq("svc-compta-batch"), eq("compta-lecture"), any(), any(), eq("carol")))
                .thenReturn(assignment());
        when(rights.getRights("svc-compta-batch")).thenReturn(List.of(assignment()));

        mvc.perform(post("/accounts/svc-compta-batch/profiles").header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.profile").value("compta-lecture"));
        mvc.perform(get("/accounts/svc-compta-batch/profiles").header("Authorization", "Bearer owner"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].product").value("compta"));
        mvc.perform(delete("/accounts/svc-compta-batch/profiles/compta-lecture")
                .header("Authorization", "Bearer owner"))
                .andExpect(status().isNoContent());
        verify(rights).revoke("svc-compta-batch", "compta-lecture");
    }

    @Test
    void theOwnerCannotTouchTheAccountsOfAnotherProduct() throws Exception {
        mvc.perform(post("/accounts/foreign/profiles").header("Authorization", "Bearer owner")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/accounts/foreign/profiles/x").header("Authorization", "Bearer owner"))
                .andExpect(status().isNotFound());
        verify(rights, never()).assign(any(), any(), any(), any(), any());
    }

    @Test
    void aReaderSeesButCannotWrite() throws Exception {
        when(rights.getRights("svc-compta-batch")).thenReturn(List.of(assignment()));

        mvc.perform(get("/accounts/svc-compta-batch/profiles").header("Authorization", "Bearer reader"))
                .andExpect(status().isOk());
        mvc.perform(post("/accounts/svc-compta-batch/profiles").header("Authorization", "Bearer reader")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(post("/accounts/svc-compta-batch/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }
}
