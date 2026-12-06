// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

import arckit.productmanager.adapters.expose.ProductDto;
import arckit.productmanager.adapters.expose.ProductDtoMapper;
import arckit.productmanager.adapters.expose.ProfileDto;
import arckit.productmanager.adapters.expose.ProfileDtoMapper;
import arckit.productmanager.adapters.expose.RestProductController;
import arckit.productmanager.adapters.expose.SecurityConfig;
import arckit.productmanager.domain.model.Product;
import arckit.productmanager.domain.model.Profile;
import arckit.productmanager.domain.service.ProfileApplicaManager;
import arckit.productmanager.ProfileApplication;

@WebMvcTest(value = RestProductController.class, 
            properties = {
                "spring.main.allow-bean-definition-overriding=true",
                "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://arc-auth.test",
                "logging.level.org.springframework.security=INFO",
                "logging.level.org.hibernate.SQL=INFO"
            })
@ContextConfiguration(classes = {RestProductController.class, SecurityConfig.class})
@WithMockUser(roles = "ARC_ADMIN")
public class RestProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ProfileApplicaManager productService;

    @MockitoBean
    private ProductDtoMapper productDtoMapper;

    @MockitoBean
    private ProfileDtoMapper profileDtoMapper;

    @Autowired
    private ObjectMapper objectMapper;

    private Product testProduct;
    private ProductDto testProductDto;
    private Profile testProfile;
    private ProfileDto testProfileDto;

    @BeforeEach
    void setUp() {
        // Setup test data
        testProduct = new Product();
        testProduct.setName("Test Product");
        testProduct.setDescription("Test Description");
        
        testProductDto = new ProductDto();
        testProductDto.setName("Test Product");
        testProductDto.setDescription("Test Description");

        testProfile = new Profile();
        testProfile.setName("Test Profile");
        testProfile.setDescription("Test Profile Description");
        
        testProfileDto = new ProfileDto();
        testProfileDto.setName("Test Profile");
        testProfileDto.setDescription("Test Profile Description");
    }

    @Test
    void testGetAllProducts() throws Exception {
        // Given
        List<Product> products = Arrays.asList(testProduct);
        List<ProductDto> productDtos = Arrays.asList(testProductDto);

        when(productService.getAllProducts()).thenReturn(products);
        when(productDtoMapper.toDtoList(products)).thenReturn(productDtos);

        // When & Then
        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[0].name").value("Test Product"))
                .andExpect(jsonPath("$[0].description").value("Test Description"));

        verify(productService).getAllProducts();
        verify(productDtoMapper).toDtoList(products);
    }

    @Test
    void testGetProductById() throws Exception {
        // Given
        String productName = "Test Product";
        when(productService.getProduct(productName)).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(get("/products/{productName}", productName))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("Test Product"))
                .andExpect(jsonPath("$.description").value("Test Description"));

        verify(productService).getProduct(productName);
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testCreateProduct() throws Exception {
        // Given
        when(productDtoMapper.toDomain(any(ProductDto.class))).thenReturn(testProduct);
        when(productService.createProduct(any(Product.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(post("/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testProductDto)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(header().string("Location", "http://localhost/products/Test%20Product"))
                .andExpect(jsonPath("$.name").value("Test Product"))
                .andExpect(jsonPath("$.description").value("Test Description"));

        verify(productDtoMapper).toDomain(any(ProductDto.class));
        verify(productService).createProduct(any(Product.class));
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testAddProfileToProduct() throws Exception {
        // Given
        String productName = "Test Product";
        when(profileDtoMapper.toDomain(any(ProfileDto.class))).thenReturn(testProfile);
        when(productService.addProfileToProduct(anyString(), any(Profile.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(post("/products/{productName}/profiles", productName)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testProfileDto)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("Test Product"));

        verify(profileDtoMapper).toDomain(any(ProfileDto.class));
        verify(productService).addProfileToProduct(productName, testProfile);
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testAdoptProfile() throws Exception {
        when(profileDtoMapper.toDomain(any(ProfileDto.class))).thenReturn(testProfile);
        when(productService.adoptProfile(anyString(), any(Profile.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(post("/products/{productName}/profiles/adopt", "Test Product")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testProfileDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Product"));

        verify(productService).adoptProfile("Test Product", testProfile);
    }

    @Test
    @WithMockUser(roles = "ARC_OWNER")
    void testAnOwnerCannotAdoptAProfile() throws Exception {
        mockMvc.perform(post("/products/{productName}/profiles/adopt", "Test Product")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testProfileDto)))
                .andExpect(status().isForbidden());
    }

    @Test
    void testUpdateProduct() throws Exception {
        // Given
        String productName = "Test Product";
        when(productDtoMapper.toDomain(any(ProductDto.class))).thenReturn(testProduct);
        when(productService.updateProduct(anyString(), any(Product.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(put("/products/{productName}", productName)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testProductDto)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("Test Product"))
                .andExpect(jsonPath("$.description").value("Test Description"));

        verify(productDtoMapper).toDomain(any(ProductDto.class));
        verify(productService).updateProduct(productName, testProduct);
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testDeleteProduct() throws Exception {
        // Given
        String productName = "Test Product";
        doNothing().when(productService).deleteProduct(productName);

        // When & Then
        mockMvc.perform(delete("/products/{productName}", productName))
                .andExpect(status().isOk());

        verify(productService, times(1)).deleteProduct(productName);
    }

    @Test
    void testGetAllProducts_EmptyList() throws Exception {
        // Given
        List<Product> products = Arrays.asList();
        List<ProductDto> productDtos = Arrays.asList();

        when(productService.getAllProducts()).thenReturn(products);
        when(productDtoMapper.toDtoList(products)).thenReturn(productDtos);

        // When & Then
        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$").isEmpty());

        verify(productService).getAllProducts();
        verify(productDtoMapper).toDtoList(products);
    }

    @Test
    void testCreateProduct_WithNullValues() throws Exception {
        // Given
        ProductDto productWithNulls = new ProductDto();
        productWithNulls.setName(null);
        productWithNulls.setDescription(null);

        Product productDomain = new Product();
        Product createdProduct = new Product();
        createdProduct.setName("Generated");
        createdProduct.setDescription("Generated Description");
        ProductDto createdProductDto = new ProductDto();
        createdProductDto.setName("Generated");
        createdProductDto.setDescription("Generated Description");

        when(productDtoMapper.toDomain(any(ProductDto.class))).thenReturn(productDomain);
        when(productService.createProduct(any(Product.class))).thenReturn(createdProduct);
        when(productDtoMapper.toDto(createdProduct)).thenReturn(createdProductDto);

        // When & Then
        mockMvc.perform(post("/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(productWithNulls)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"));

        verify(productDtoMapper).toDomain(any(ProductDto.class));
        verify(productService).createProduct(any(Product.class));
        verify(productDtoMapper).toDto(createdProduct);
    }

    @Test
    void testAddProfileToProduct_WithNullProfile() throws Exception {
        // Given
        String productName = "Test Product";
        ProfileDto nullProfileDto = new ProfileDto();
        nullProfileDto.setName(null);
        nullProfileDto.setDescription(null);

        Profile nullProfile = new Profile();
        when(profileDtoMapper.toDomain(any(ProfileDto.class))).thenReturn(nullProfile);
        when(productService.addProfileToProduct(anyString(), any(Profile.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(post("/products/{productName}/profiles", productName)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(nullProfileDto)))
                .andExpect(status().isOk());

        verify(profileDtoMapper).toDomain(any(ProfileDto.class));
        verify(productService).addProfileToProduct(productName, nullProfile);
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testUpdateProduct_WithNullValues() throws Exception {
        // Given
        String productName = "Test Product";
        ProductDto productWithNulls = new ProductDto();
        productWithNulls.setName(null);
        productWithNulls.setDescription(null);

        Product productDomain = new Product();

        when(productDtoMapper.toDomain(any(ProductDto.class))).thenReturn(productDomain);
        when(productService.updateProduct(anyString(), any(Product.class))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        // When & Then
        mockMvc.perform(put("/products/{productName}", productName)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(productWithNulls)))
                .andExpect(status().isOk());

        verify(productDtoMapper).toDomain(any(ProductDto.class));
        verify(productService).updateProduct(productName, productDomain);
        verify(productDtoMapper).toDto(testProduct);
    }

    @Test
    void testUpdateProfileDates() throws Exception {
        when(productService.updateProfileDates("Test Product", "Test Profile",
                java.time.LocalDate.of(2026, 7, 1), java.time.LocalDate.of(2026, 7, 31))).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(put("/products/{p}/profiles/{n}/dates", "Test Product", "Test Profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"startDate\":\"2026-07-01\",\"endDate\":\"2026-07-31\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Product"));
    }

    @Test
    void testUpdateProfileCriticality() throws Exception {
        when(productService.updateProfileCriticality("Test Product", "Test Profile",
                arckit.productmanager.domain.model.Criticality.C1)).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(put("/products/{p}/profiles/{n}/criticality", "Test Product", "Test Profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"criticality\":\"C1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Product"));
    }

    @Test
    void testRemoveProfileCriticality() throws Exception {
        when(productService.updateProfileCriticality("Test Product", "Test Profile", null)).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(put("/products/{p}/profiles/{n}/criticality", "Test Product", "Test Profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"criticality\":null}"))
                .andExpect(status().isOk());
    }

    @Test
    void testAnUnknownCriticalityIsRefused() throws Exception {
        mockMvc.perform(put("/products/{p}/profiles/{n}/criticality", "Test Product", "Test Profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"criticality\":\"C9\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ARC_READER")
    void testAReaderCannotClassifyAProfile() throws Exception {
        mockMvc.perform(put("/products/{p}/profiles/{n}/criticality", "Test Product", "Test Profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"criticality\":\"C1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testCancelProfilePending() throws Exception {
        when(productService.cancelProfilePending("Test Product", "Test Profile")).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(post("/products/{p}/profiles/{n}/cancel-pending", "Test Product", "Test Profile"))
                .andExpect(status().isOk());

        verify(productService).cancelProfilePending("Test Product", "Test Profile");
    }

    @Test
    void testDeleteProfile() throws Exception {
        when(productService.deleteProfileToProduct("Test Product", "Test Profile")).thenReturn(testProduct);
        when(productDtoMapper.toDto(testProduct)).thenReturn(testProductDto);

        mockMvc.perform(delete("/products/{p}/profiles/{n}", "Test Product", "Test Profile"))
                .andExpect(status().isOk());

        verify(productService).deleteProfileToProduct("Test Product", "Test Profile");
    }}
