// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import arckit.productmanager.adapters.expose.ProductDto;
import arckit.productmanager.adapters.expose.ProductDtoMapper;
import arckit.productmanager.adapters.expose.ProfileDtoMapper;
import arckit.productmanager.adapters.expose.ProfileDto;
import arckit.productmanager.adapters.expose.RestProductController;
import arckit.productmanager.adapters.expose.SecurityConfig;
import arckit.productmanager.domain.model.Product;
import arckit.productmanager.domain.model.Profile;
import arckit.productmanager.domain.service.ProfileApplicaManager;

import static org.mockito.Mockito.when;

/**
 * Vérifie, de la validation du jeton jusqu'au contrôleur, qui peut appeler quoi.
 * Le décodeur est remplacé par un décodeur de test : la signature n'est pas l'objet ici.
 */
@WebMvcTest(RestProductController.class)
@ContextConfiguration(classes = {RestProductController.class, SecurityConfig.class,
        arckit.productmanager.domain.exception.BusinessExceptionHandler.class,
        ProductSecurityTest.TestDecoderConfig.class})
class ProductSecurityTest {

    private static final String PRODUCT = "{\"name\":\"P\",\"description\":\"D\"}";

    @TestConfiguration
    static class TestDecoderConfig {

        @Bean
        JwtDecoder jwtDecoder() {
            return token -> switch (token) {
                case "admin" -> jwt(List.of("ARC_ADMIN"));
                case "publisher" -> jwt(List.of("ARC_PUBLISHER"));
                case "reader" -> jwt(List.of("ARC_READER"));
                case "owner" -> jwt(List.of("ARC_OWNER"), List.of("p", "Q"));
                case "norole" -> jwt(List.of());
                default -> throw new BadJwtException("jeton invalide");
            };
        }

        private static Jwt jwt(List<String> roles) {
            return jwt(roles, null);
        }

        private static Jwt jwt(List<String> roles, List<String> products) {
            Jwt.Builder builder = Jwt.withTokenValue("t")
                    .header("alg", "RS256")
                    .subject("alice")
                    .claim("roles", roles);
            if (products != null) {
                builder.claim("products", products);
            }
            return builder
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        }
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProfileApplicaManager service;

    @MockitoBean
    private ProductDtoMapper productDtoMapper;

    @MockitoBean
    private ProfileDtoMapper profileDtoMapper;

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private void stubProduct() {
        ProductDto dto = new ProductDto();
        dto.setName("P");
        when(productDtoMapper.toDomain(any(ProductDto.class))).thenReturn(new Product());
        when(service.createProduct(any(Product.class))).thenReturn(new Product());
        when(service.updateProduct(anyString(), any(Product.class))).thenReturn(new Product());
        when(productDtoMapper.toDto(any(Product.class))).thenReturn(dto);
    }

    @Test
    void rejectsRequestsWithoutToken() throws Exception {
        mvc.perform(get("/products")).andExpect(status().isUnauthorized());
        mvc.perform(get("/products/P")).andExpect(status().isUnauthorized());
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/products/P")).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidTokenAndBasicAuthentication() throws Exception {
        mvc.perform(get("/products").header("Authorization", bearer("forged")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/products").header("Authorization", "Basic YWxpY2U6cHc="))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readerCanReadButNotWrite() throws Exception {
        mvc.perform(get("/products").header("Authorization", bearer("reader"))).andExpect(status().isOk());
        mvc.perform(post("/products").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isForbidden());
        mvc.perform(put("/products/P").header("Authorization", bearer("reader"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/products/P").header("Authorization", bearer("reader")))
                .andExpect(status().isForbidden());
    }

    @Test
    void publisherAndAdminCanWrite() throws Exception {
        stubProduct();
        for (String role : List.of("publisher", "admin")) {
            mvc.perform(post("/products").header("Authorization", bearer(role))
                            .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                    .andExpect(status().isCreated());
            mvc.perform(put("/products/P").header("Authorization", bearer(role))
                            .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                    .andExpect(status().isOk());
            mvc.perform(delete("/products/P").header("Authorization", bearer(role)))
                    .andExpect(status().isOk());
            mvc.perform(get("/products").header("Authorization", bearer(role))).andExpect(status().isOk());
        }
    }

    @Test
    void ownerOnlySeesProductsOfItsPerimeter() throws Exception {
        Product p = product("P");
        Product other = product("Other");
        when(service.getAllProducts()).thenReturn(List.of(p, other, product("q")));
        when(service.getProduct("P")).thenReturn(p);
        when(productDtoMapper.toDtoList(any())).thenReturn(List.of());
        when(productDtoMapper.toDto(any(Product.class))).thenReturn(new ProductDto());

        mvc.perform(get("/products").header("Authorization", bearer("owner"))).andExpect(status().isOk());
        verify(productDtoMapper).toDtoList(List.of(p, product("q")));
        mvc.perform(get("/products/P").header("Authorization", bearer("owner"))).andExpect(status().isOk());
        mvc.perform(get("/products/Other").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        verify(service, never()).getProduct("Other");
    }

    @Test
    void ownerManagesProfilesAndProductInsideItsPerimeterOnly() throws Exception {
        stubProduct();
        when(profileDtoMapper.toDomain(any(ProfileDto.class))).thenReturn(new Profile());
        when(service.addProfileToProduct(anyString(), any(Profile.class))).thenReturn(new Product());
        String profile = "{\"name\":\"x\"}";

        mvc.perform(post("/products/P/profiles").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(profile))
                .andExpect(status().isOk());
        mvc.perform(put("/products/P").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isOk());
        mvc.perform(post("/products/Other/profiles").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(profile))
                .andExpect(status().isNotFound());
        mvc.perform(put("/products/Other").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/products/Other/profiles/x").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/products/Other/profiles/x/cancel-pending").header("Authorization", bearer("owner")))
                .andExpect(status().isNotFound());
        mvc.perform(put("/products/Other/profiles/x/dates").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        verify(service, never()).addProfileToProduct(eq("Other"), any());
        verify(service, never()).updateProduct(eq("Other"), any());
    }

    @Test
    void ownerCannotCreateNorDeleteProducts() throws Exception {
        mvc.perform(post("/products").header("Authorization", bearer("owner"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/products/P").header("Authorization", bearer("owner")))
                .andExpect(status().isForbidden());
        verify(service, never()).createProduct(any());
        verify(service, never()).deleteProduct(anyString());
    }

    private static Product product(String name) {
        Product product = new Product();
        product.setName(name);
        return product;
    }

    @Test
    void tokenWithoutArcRoleIsForbidden() throws Exception {
        mvc.perform(get("/products").header("Authorization", bearer("norole"))).andExpect(status().isForbidden());
    }

    @Test
    void otherPathsAreDeniedEvenForAdmin() throws Exception {
        mvc.perform(get("/productEntities").header("Authorization", bearer("admin")))
                .andExpect(status().isForbidden());
    }
}
