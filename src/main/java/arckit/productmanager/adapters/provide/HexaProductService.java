// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import arckit.productmanager.domain.exception.AccountConflictException;
import arckit.productmanager.domain.exception.ExistProductNameConstraintViolationException;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.exception.UnidentifiedException;
import arckit.productmanager.domain.exception.UniqueProductNameConstraintViolationException;
import arckit.productmanager.domain.model.Criticality;
import arckit.productmanager.domain.model.Product;
import arckit.productmanager.domain.model.Profile;
import arckit.productmanager.domain.model.Ressource;
import arckit.productmanager.domain.model.ProvisioningOrder;
import arckit.productmanager.domain.port.DirectoryCatalog;
import arckit.productmanager.domain.port.OrderPublisher;
import arckit.productmanager.domain.port.ProductProvider;
import arckit.productmanager.domain.port.ProfileProvider;
import arckit.productmanager.domain.service.AccountManager;
import arckit.productmanager.domain.service.OrderSchedule;
import arckit.productmanager.domain.service.ProfileApplicaManager;
import arckit.productmanager.domain.service.QuotaManager;

@Service
public class HexaProductService implements ProfileApplicaManager {

    private final ProductProvider productProvider;
    private final ProfileProvider profileProvider;
    private final OrderPublisher orderPublisher;
    private final OrderSchedule schedule;
    private final DirectoryCatalog directories;
    private final AccountManager accountManager;
    private final QuotaManager quotas;

    @Autowired
    public HexaProductService(ProductProvider productProvider, ProfileProvider profileProvider,
            OrderPublisher orderPublisher, OrderSchedule schedule, DirectoryCatalog directories,
            AccountManager accountManager, QuotaManager quotas) {
        this.productProvider = productProvider;
        this.profileProvider = profileProvider;
        this.orderPublisher = orderPublisher;
        this.schedule = schedule;
        this.directories = directories;
        this.accountManager = accountManager;
        this.quotas = quotas;
    }

    @Override
    public List<Product> getAllProducts() {
        return productProvider.findAll();
    }

    @Override
    public Product getProduct(Long id){
        return productProvider.findById(id);
    }

    @Override
    public Product createProduct(Product product) throws UniqueProductNameConstraintViolationException{
        if(productProvider.existeByName(product.getName())){
            throw new UniqueProductNameConstraintViolationException("The product's name already exists");
        }
        Product saved = productProvider.save(product);
        quotas.applyDefaults(product.getName());
        return saved;
    }

    @Override
    public void deleteProduct(Long id) {
        Product product = productProvider.findById(id);
        if (product != null) {
            releaseProduct(product.getName());
        }
        productProvider.deleteById(id);
    }

    /** Les groupes et les comptes suivent le cycle de vie du produit : ils sont déprovisionnés avec lui. */
    private void releaseProduct(String productName) {
        for (Profile profile : profileProvider.getProfilesByProduct(productName)) {
            deleteProfileToProduct(productName, profile.getName());
        }
        accountManager.releaseProduct(productName);
    }

    @Override
    public Product updateProduct(Long id, Product domain) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'updateProduct'");
    }

    @Override
    public Product addResourceToProduct(String productName, Ressource resource) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'addResourceToProduct'");
    }

    @Override
    public Product addProfileToProduct(String productName, Profile profile) {
        validateDates(profile.getStartDate(), profile.getEndDate());
        profile.setDirectory(resolveDirectory(profile.getDirectory()));
        boolean isNew = !profileExists(productName, profile.getName());
        if (isNew) {
            quotas.checkGroupQuota(productName, profile.getDirectory());
        }
        profile.setOrderId(null);
        profile.setEndOrderId(null);
        scheduleCreation(productName, profile);
        if (profile.getEndDate() != null) {
            try {
                scheduleEnd(productName, profile);
            } catch (RuntimeException e) {
                orderPublisher.cancel(profile.getOrderId());
                throw e;
            }
        }
        profileProvider.save(profile, productName);
        if (isNew) {
            quotas.noteGroupCreated(productName, profile.getDirectory());
        }
        return productWithProfiles(productName);
    }

    private boolean profileExists(String productName, String profileName) {
        return productProvider.existeByName(productName)
                && profileProvider.getProfileByNameAndProduct(profileName, productName) != null;
    }

    @Override
    public Product adoptProfile(String productName, Profile profile) {
        if (!productProvider.existeByName(productName)) {
            throw new NotFoundException("The product does not exist: " + productName);
        }
        if (profile.getName() == null || profile.getName().isBlank()) {
            throw new InvalidAccountException("The profile name is required");
        }
        Profile existing = profileProvider.getProfileByNameAndProduct(profile.getName(), productName);
        if (existing != null) {
            if (existing.isAdopted()) {
                return productWithProfiles(productName);
            }
            throw new AccountConflictException("The profile already exists: " + profile.getName());
        }
        profile.setDirectory(resolveDirectory(profile.getDirectory()));
        quotas.checkGroupQuota(productName, profile.getDirectory());
        profile.setAdopted(true);
        profile.setStartDate(null);
        profile.setEndDate(null);
        profile.setOrderId(null);
        profile.setEndOrderId(null);
        profileProvider.save(profile, productName);
        quotas.noteGroupCreated(productName, profile.getDirectory());
        return productWithProfiles(productName);
    }

    @Override
    public Product deleteProfileToProduct(String productName, String profileName) {
        Profile profile = loadProfile(productName, profileName);
        if (profile.isAdopted()) {
            // Le groupe n'a pas été créé par ARC : on le détache du produit sans le supprimer de l'annuaire.
            profileProvider.deleteProfile(productName, profileName);
            return productWithProfiles(productName);
        }
        cancel(profile.getEndOrderId());
        if (!schedule.hasStarted(profile.getStartDate())) {
            // Création encore à venir : rien n'existe dans l'annuaire, il suffit de l'annuler.
            cancel(profile.getOrderId());
        } else if (!schedule.hasEnded(profile.getEndDate())) {
            orderPublisher.submit(ProvisioningOrder.forProfile(ProvisioningOrder.Action.DELETE, productName, profile,
                    schedule.now(), profileCorrelation(productName, profile) + ":delete"));
        }
        profileProvider.deleteProfile(productName, profileName);
        return productWithProfiles(productName);
    }

    @Override
    public Product updateProfileDates(String productName, String profileName, LocalDate startDate,
            LocalDate endDate) {
        Profile profile = loadProfile(productName, profileName);
        if (profile.isAdopted()) {
            throw new InvalidAccountException("An adopted profile has no validity period: " + profileName);
        }
        if (schedule.hasEnded(profile.getEndDate())) {
            throw new AccountConflictException("The profile has already expired: " + profileName);
        }
        boolean started = schedule.hasStarted(profile.getStartDate());
        if (started && !Objects.equals(startDate, profile.getStartDate())) {
            throw new InvalidAccountException("The start date cannot change once the profile is created");
        }
        validateDates(startDate, endDate);

        if (!started) {
            cancel(profile.getOrderId());
            profile.setStartDate(startDate);
            scheduleCreation(productName, profile);
        }
        if (!Objects.equals(endDate, profile.getEndDate())) {
            cancel(profile.getEndOrderId());
            profile.setEndOrderId(null);
            profile.setEndDate(endDate);
            if (endDate != null) {
                scheduleEnd(productName, profile);
            }
        }
        profileProvider.save(profile, productName);
        return productWithProfiles(productName);
    }

    @Override
    public Product updateProfileCriticality(String productName, String profileName, Criticality criticality) {
        Profile profile = loadProfile(productName, profileName);
        profile.setCriticality(criticality);
        profileProvider.save(profile, productName);
        return productWithProfiles(productName);
    }

    @Override
    public Product cancelProfilePending(String productName, String profileName) {
        Profile profile = loadProfile(productName, profileName);
        if (!schedule.hasStarted(profile.getStartDate())) {
            cancel(profile.getOrderId());
            cancel(profile.getEndOrderId());
            profileProvider.deleteProfile(productName, profileName);
        } else if (profile.getEndDate() != null && !schedule.hasEnded(profile.getEndDate())) {
            cancel(profile.getEndOrderId());
            profile.setEndOrderId(null);
            profile.setEndDate(null);
            profileProvider.save(profile, productName);
        } else {
            throw new AccountConflictException("No pending order for the profile: " + profileName);
        }
        return productWithProfiles(productName);
    }

    /** Annuaire du profil : celui demande s'il existe au catalogue, a defaut l'annuaire par defaut. */
    private String resolveDirectory(String requested) {
        if (requested == null || requested.isBlank()) {
            return directories.defaultDirectory().id();
        }
        return directories.findById(requested.trim()).orElseThrow(
                () -> new InvalidAccountException("Unknown directory: " + requested)).id();
    }

    private Profile loadProfile(String productName, String profileName) {
        if (!productProvider.existeByName(productName)) {
            throw new NotFoundException("The product does not exist: " + productName);
        }
        Profile profile = profileProvider.getProfileByNameAndProduct(profileName, productName);
        if (profile == null) {
            throw new NotFoundException("The profile does not exist: " + profileName);
        }
        return profile;
    }

    private Product productWithProfiles(String productName) {
        Product result = productProvider.findByProductName(productName);
        result.setProfiles(profileProvider.getProfilesByProduct(productName));
        return result;
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new InvalidAccountException("The end date cannot be before the start date");
        }
        if (endDate != null && endDate.isBefore(schedule.today())) {
            throw new InvalidAccountException("The end date cannot be in the past");
        }
    }

    private String profileCorrelation(String productName, Profile profile) {
        return "profile:" + productName + ":" + profile.getName();
    }

    private void scheduleCreation(String productName, Profile profile) {
        ProvisioningOrder order = ProvisioningOrder.forProfile(ProvisioningOrder.Action.CREATE, productName, profile,
                schedule.startAt(profile.getStartDate()), profileCorrelation(productName, profile));
        orderPublisher.submit(order);
        profile.setOrderId(order.id());
    }

    private void scheduleEnd(String productName, Profile profile) {
        ProvisioningOrder order = ProvisioningOrder.forProfile(ProvisioningOrder.Action.DELETE, productName, profile,
                schedule.endAt(profile.getEndDate()), profileCorrelation(productName, profile) + ":end");
        orderPublisher.submit(order);
        profile.setEndOrderId(order.id());
    }

    private void cancel(UUID orderId) {
        if (orderId != null) {
            orderPublisher.cancel(orderId);
        }
    }

    @Override
    public Product getProduct(String productName) {
       return productProvider.findByProductName(productName);
    }

    @Override
    public void deleteProduct(String productName) {
        if(!productProvider.existeByName(productName)){
            throw new NotFoundException("The product's name does not exist");
        }
        releaseProduct(productName);
       try {
        productProvider.deleteByName(productName);
       } catch (Exception e) {
           throw new UnidentifiedException("An unexpected error occurred");
       }
    }
 
    @Override
    public Product updateProduct(String productName, Product domain) {

        if(!productProvider.existeByName(productName)){
            throw new NotFoundException("The product does not exist");
        }
        if(!productProvider.existeByName(domain.getName())){
            throw new ExistProductNameConstraintViolationException("Unhautorized request");
        }
        if(!productName.equals(domain.getName())){
            throw new UniqueProductNameConstraintViolationException("Update failed, the product name can not be changed");
        }
        

        try {
            return productProvider.save(domain);
        } catch (Exception e) {
            throw new UnidentifiedException("An unexpected error occurred");
        }
    }
    
}
