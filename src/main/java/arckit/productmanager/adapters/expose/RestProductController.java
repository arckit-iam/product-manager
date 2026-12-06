// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;



import arckit.productmanager.adapters.tenancy.RequiresFeature;
import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import arckit.productmanager.domain.model.Product;
import arckit.productmanager.domain.service.ProfileApplicaManager;

@RequiresFeature("products")
@RestController
@RequestMapping("/products")
public class RestProductController {


    private final ProfileApplicaManager productService;
    private final ProductDtoMapper productDtoMapper;
    private final ProfileDtoMapper profileDtoMapper;
    @Autowired
    RestProductController(ProfileApplicaManager productService,ProductDtoMapper productDtoMapper,ProfileDtoMapper profileDtoMapper){

        this.productService = productService;
        this.productDtoMapper = productDtoMapper;
        this.profileDtoMapper = profileDtoMapper;
    }

    @GetMapping
    public ResponseEntity<List<ProductDto>> getAllProducts() {
        return ResponseEntity.ok(productDtoMapper.toDtoList(
                CallerPerimeter.current().filterReadable(productService.getAllProducts(), Product::getName)));
    }

    @GetMapping("/{productName}")
    public ResponseEntity<ProductDto> getProductById(@PathVariable String productName) {
            CallerPerimeter.current().requireRead(productName);
            return ResponseEntity.ok(productDtoMapper.toDto(productService.getProduct(productName)));
          
       
    }
// Does not respect Rest principles. To refactor
    @PostMapping
    public ResponseEntity<ProductDto> createProduct(@RequestBody ProductDto product) {
            CallerPerimeter.current().requireWriteAll();
    
            ProductDto createdProduct =  productDtoMapper.toDto(productService.createProduct(productDtoMapper.toDomain(product)));
            URI location = ServletUriComponentsBuilder
            .fromCurrentRequest()
            .path("/{productName}")
            .buildAndExpand(createdProduct.getName())
            .toUri();
            return ResponseEntity.created(location).body(createdProduct);

    
    }

    // A reprendre



    //  @PostMapping("/{productId}/resources")
    // public ProductDto addResourceToProduct(@PathVariable Long productId, @RequestBody RessourceDto resource) {
    //     return productService.addResourceToProduct(productId, resource);
    // }

    @PostMapping("/{productName}/profiles")
    public ProductDto addProfileToProduct(@PathVariable String productName, @RequestBody ProfileDto profile) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(productService.addProfileToProduct(productName, profileDtoMapper.toDomain(profile)));
    }


    /**
     * Rattache au produit un groupe déjà présent dans l'annuaire (nom, annuaire, périmètre) : aucun ordre n'est émis.
     * Réservé aux rôles qui gèrent tout le catalogue : un responsable de produit ne peut pas s'approprier un groupe.
     */
    @PostMapping("/{productName}/profiles/adopt")
    public ProductDto adoptProfile(@PathVariable String productName, @RequestBody ProfileDto profile) {
        CallerPerimeter.current().requireWriteAll();
        return productDtoMapper.toDto(productService.adoptProfile(productName, profileDtoMapper.toDomain(profile)));
    }

    @PutMapping("/{productName}/profiles/{profileName}/dates")
    public ProductDto updateProfileDates(@PathVariable String productName, @PathVariable String profileName,
            @RequestBody DatesRequest dates) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(
                productService.updateProfileDates(productName, profileName, dates.startDate(), dates.endDate()));
    }

    /** Classe le profil par criticité dans son produit (C0 = la plus critique) ; une criticité absente retire le classement. */
    @PutMapping("/{productName}/profiles/{profileName}/criticality")
    public ProductDto updateProfileCriticality(@PathVariable String productName, @PathVariable String profileName,
            @RequestBody CriticalityRequest request) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(
                productService.updateProfileCriticality(productName, profileName, request.criticality()));
    }

    /** Annule ce qui est encore à venir pour le profil : sa création différée ou sa suppression planifiée. */
    @PostMapping("/{productName}/profiles/{profileName}/cancel-pending")
    public ProductDto cancelProfilePending(@PathVariable String productName, @PathVariable String profileName) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(productService.cancelProfilePending(productName, profileName));
    }

    @DeleteMapping("/{productName}/profiles/{profileName}")
    public ProductDto deleteProfile(@PathVariable String productName, @PathVariable String profileName) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(productService.deleteProfileToProduct(productName, profileName));
    }

    @PutMapping("/{productName}")
    public ProductDto updateProduct(@PathVariable String productName, @RequestBody ProductDto product) {
        CallerPerimeter.current().requireWrite(productName);
        return productDtoMapper.toDto(productService.updateProduct(productName,productDtoMapper.toDomain(product)));
    }

    @DeleteMapping("/{productName}")
    public void deleteProduct(@PathVariable String productName) {
        CallerPerimeter.current().requireWriteAll();
        productService.deleteProduct(productName);
    }
}
