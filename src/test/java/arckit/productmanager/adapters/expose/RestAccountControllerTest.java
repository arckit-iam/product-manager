// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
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

import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountKind;
import arckit.productmanager.domain.model.AccountSource;
import arckit.productmanager.domain.model.AccountType;
import arckit.productmanager.domain.model.MetadataField;
import arckit.productmanager.domain.model.MetadataType;
import arckit.productmanager.domain.service.AccountManager;

@WebMvcTest(RestAccountController.class)
@ContextConfiguration(classes = {RestAccountController.class, AccountDtoMapper.class, SecurityConfig.class,
        RestAccountControllerTest.TestDecoderConfig.class})
@Import(arckit.productmanager.domain.exception.BusinessExceptionHandler.class)
class RestAccountControllerTest {

    private static final String BODY = "{\"identifier\":\"svc-compta-batch\",\"metadata\":{\"owner\":\"alice\"}}";

    @TestConfiguration
    static class TestDecoderConfig {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> switch (token) {
                case "publisher" -> jwt(List.of("ARC_PUBLISHER"));
                case "reader" -> jwt(List.of("ARC_READER"));
                case "owner" -> jwt(List.of("ARC_OWNER"), List.of("Compta"));
                case "readerowner" -> jwt(List.of("ARC_READER", "ARC_OWNER"), List.of("compta"));
                case "ownerwithoutproduct" -> jwt(List.of("ARC_OWNER"), List.of());
                default -> throw new BadJwtException("jeton invalide");
            };
        }

        private static Jwt jwt(List<String> roles) {
            return jwt(roles, null);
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
    private AccountManager manager;

    @BeforeEach
    void accountsExist() {
        when(manager.getAccount(anyString())).thenReturn(account());
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private Account account() {
        return account("compta");
    }

    private Account account(String product) {
        Account account = new Account();
        account.setIdentifier("svc-compta-batch");
        account.setType("service-account");
        account.setProduct(product);
        account.setSource(AccountSource.API);
        account.setMetadata(Map.of("owner", "alice"));
        return account;
    }

    @Test
    void ownerOnlySeesAndWritesAccountsOfItsProducts() throws Exception {
        when(manager.getAccounts(null, null, false))
                .thenReturn(List.of(account("compta"), account("paie"), account(null)));
        when(manager.getAccount("foreign")).thenReturn(account("paie"));
        when(manager.getAccount("free")).thenReturn(account(null));
        when(manager.updateMetadata(eq("a"), any())).thenReturn(account());

        mvc.perform(get("/accounts").header("Authorization", bearer("owner")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].product").value("compta"));
        mvc.perform(get("/accounts/a").header("Authorization", bearer("owner"))).andExpect(status().isOk());
        mvc.perform(get("/accounts/foreign").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/accounts/free").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        mvc.perform(put("/accounts/a/metadata").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/accounts/foreign").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        verify(manager, never()).deleteAccount("foreign");
    }

    @Test
    void ownerListsProductAccountsOnlyInsideItsPerimeter() throws Exception {
        when(manager.getAccounts("compta", null, false)).thenReturn(List.of(account()));

        mvc.perform(get("/products/compta/accounts").header("Authorization", bearer("owner")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/products/paie/accounts").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
    }

    @Test
    void ownerCreatesOnlyInsideItsPerimeter() throws Exception {
        when(manager.createAccount(any(), any(), any(), any(), any(), any())).thenReturn(account());
        String body = "{\"identifier\":\"svc-compta-batch\",\"product\":\"%s\"}";

        mvc.perform(post("/accounts").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.formatted("compta")))
                .andExpect(status().isCreated());
        mvc.perform(post("/accounts").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.formatted("paie")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/accounts").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(manager, times(1)).createAccount(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ownerCannotCorrelateEverythingNorMoveAnAccountOutOfItsPerimeter() throws Exception {
        mvc.perform(post("/accounts/correlate").header("Authorization", bearer("owner")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/accounts/a/product").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"paie\"}"))
                .andExpect(status().isNotFound());
        verify(manager, never()).correlateAll();
        verify(manager, never()).correlate(any(), any());
    }

    @Test
    void readerWhoOwnsAProductWritesOnlyThere() throws Exception {
        when(manager.getAccount("foreign")).thenReturn(account("paie"));

        mvc.perform(get("/accounts/foreign").header("Authorization", bearer("readerowner")))
                .andExpect(status().isOk());
        mvc.perform(delete("/accounts/foreign").header("Authorization", bearer("readerowner")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/accounts/a").header("Authorization", bearer("readerowner")))
                .andExpect(status().isNoContent());
    }

    @Test
    void ownerWithoutProductSeesNothing() throws Exception {
        when(manager.getAccounts(null, null, false)).thenReturn(List.of(account()));

        mvc.perform(get("/accounts").header("Authorization", bearer("ownerwithoutproduct")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void requiresAToken() throws Exception {
        mvc.perform(get("/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/account-types")).andExpect(status().isUnauthorized());
        mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readerReadsButCannotWrite() throws Exception {
        when(manager.getAccounts(null, null, false)).thenReturn(List.of(account()));

        mvc.perform(get("/accounts").header("Authorization", bearer("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].identifier").value("svc-compta-batch"))
                .andExpect(jsonPath("$[0].source").value("API"))
                .andExpect(jsonPath("$[0].metadata.owner").value("alice"));
        mvc.perform(post("/accounts").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/accounts/x").header("Authorization", bearer("reader")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/accounts/x/metadata").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsFilteredAccountsAndProductAccounts() throws Exception {
        when(manager.getAccounts("compta", "service-account", true)).thenReturn(List.of(account()));
        when(manager.getAccounts("compta", null, false)).thenReturn(List.of(account()));

        mvc.perform(get("/accounts?product=compta&type=service-account&uncorrelated=true")
                        .header("Authorization", bearer("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/products/compta/accounts").header("Authorization", bearer("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void exposesAccountTypes() throws Exception {
        when(manager.getAccountTypes()).thenReturn(List.of(new AccountType("service-account",
                AccountKind.NON_USER, Pattern.compile("svc-(?<product>[a-z]+)"),
                List.of(new MetadataField("owner", MetadataType.STRING, true)))));

        mvc.perform(get("/account-types").header("Authorization", bearer("reader")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("service-account"))
                .andExpect(jsonPath("$[0].kind").value("NON_USER"))
                .andExpect(jsonPath("$[0].pattern").value("svc-(?<product>[a-z]+)"))
                .andExpect(jsonPath("$[0].metadata[0].required").value(true));
    }

    @Test
    void getsOneAccount() throws Exception {
        when(manager.getAccount("svc-compta-batch")).thenReturn(account());

        mvc.perform(get("/accounts/svc-compta-batch").header("Authorization", bearer("reader")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.product").value("compta"));
    }

    @Test
    void publisherCreatesAnAccount() throws Exception {
        when(manager.createAccount(eq("svc-compta-batch"), any(), any(), any(), any(), any())).thenReturn(account());

        mvc.perform(post("/accounts").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("service-account"));
    }

    @Test
    void publisherUpdatesMetadataAndProductThenCorrelatesAllThenDeletes() throws Exception {
        when(manager.updateMetadata(eq("a"), any())).thenReturn(account());
        when(manager.correlate("a", "compta")).thenReturn(account());
        when(manager.correlateAll()).thenReturn(3);

        mvc.perform(put("/accounts/a/metadata").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"owner\":\"bob\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/accounts/a/product").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"compta\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/accounts/correlate").header("Authorization", bearer("publisher")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correlated").value(3));
        mvc.perform(delete("/accounts/a").header("Authorization", bearer("publisher")))
                .andExpect(status().isNoContent());
        verify(manager).deleteAccount("a");
    }

    @Test
    void mapsBusinessErrors() throws Exception {
        when(manager.getAccount("absent")).thenThrow(new arckit.productmanager.domain.exception.NotFoundException("nope"));
        when(manager.createAccount(any(), any(), any(), any(), any(), any()))
                .thenThrow(new arckit.productmanager.domain.exception.AccountConflictException("dup"));
        when(manager.correlate(eq("bad"), any()))
                .thenThrow(new arckit.productmanager.domain.exception.InvalidAccountException("invalid"));

        mvc.perform(get("/accounts/absent").header("Authorization", bearer("reader")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/accounts").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
        mvc.perform(put("/accounts/bad/product").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publisherChangesTheDatesAndCancelsWhatIsPending() throws Exception {
        when(manager.updateDates("a", java.time.LocalDate.of(2026, 7, 1), null)).thenReturn(account());

        mvc.perform(put("/accounts/a/dates").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":\"2026-07-01\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/accounts/a/cancel-pending").header("Authorization", bearer("publisher")))
                .andExpect(status().isNoContent());
        mvc.perform(post("/accounts/a/cancel-pending").header("Authorization", bearer("reader")))
                .andExpect(status().isForbidden());
        verify(manager).cancelPending("a");
    }

    @Test
    void createPassesTheDates() throws Exception {
        when(manager.createAccount(any(), any(), any(), any(), any(), any())).thenReturn(account());

        mvc.perform(post("/accounts").header("Authorization", bearer("publisher"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"svc-compta-batch\",\"startDate\":\"2026-07-01\",\"endDate\":\"2026-07-31\"}"))
                .andExpect(status().isCreated());

        verify(manager).createAccount("svc-compta-batch", null, null, null,
                java.time.LocalDate.of(2026, 7, 1), java.time.LocalDate.of(2026, 7, 31));
    }}
