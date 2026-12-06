// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.model.AccountProfile;
import arckit.productmanager.domain.port.AccountProfileProvider;

@Repository
public class JpaAccountProfileProvider implements AccountProfileProvider {

    private final JpaAccountProfileRepository repository;
    private final JpaAccountRepository accountRepository;
    private final JpaProfileRepository profileRepository;
    private final JpaProductRepository productRepository;

    @Autowired
    public JpaAccountProfileProvider(JpaAccountProfileRepository repository, JpaAccountRepository accountRepository,
            JpaProfileRepository profileRepository, JpaProductRepository productRepository) {
        this.repository = repository;
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.productRepository = productRepository;
    }

    @Override
    public AccountProfile save(AccountProfile assignment) {
        AccountEntity account = accountEntity(assignment.getAccount());
        ProfileEntity profile = profileEntity(account, assignment.getProfile());
        AccountProfileEntity entity = repository.findByAccountIdAndProfileId(account.getId(), profile.getId())
                .orElseGet(AccountProfileEntity::new);
        entity.setAccountId(account.getId());
        entity.setProfileId(profile.getId());
        entity.setStartDate(assignment.getStartDate());
        entity.setEndDate(assignment.getEndDate());
        entity.setOrderId(assignment.getOrderId());
        entity.setEndOrderId(assignment.getEndOrderId());
        entity.setAssignedBy(assignment.getAssignedBy());
        entity.setCreatedAt(
                assignment.getCreatedAt() != null ? assignment.getCreatedAt() : OffsetDateTime.now());
        return toDomain(repository.saveAndFlush(entity), account, profile);
    }

    @Override
    public List<AccountProfile> findByAccount(String accountIdentifier) {
        AccountEntity account = accountEntity(accountIdentifier);
        return repository.findAllByAccountId(account.getId()).stream()
                .map(entity -> toDomain(entity, account,
                        profileRepository.findById(entity.getProfileId()).orElse(null)))
                .filter(a -> a.getProfile() != null)
                .toList();
    }

    @Override
    public Optional<AccountProfile> find(String accountIdentifier, String profileName) {
        AccountEntity account = accountEntity(accountIdentifier);
        if (account.getProductId() == null) {
            return Optional.empty();
        }
        ProfileEntity profile = profileRepository.findOneByNameAndProductId(profileName, account.getProductId());
        if (profile == null) {
            return Optional.empty();
        }
        return repository.findByAccountIdAndProfileId(account.getId(), profile.getId())
                .map(entity -> toDomain(entity, account, profile));
    }

    @Override
    @Transactional
    public void delete(String accountIdentifier, String profileName) {
        AccountEntity account = accountEntity(accountIdentifier);
        if (account.getProductId() == null) {
            return;
        }
        ProfileEntity profile = profileRepository.findOneByNameAndProductId(profileName, account.getProductId());
        if (profile != null) {
            repository.findByAccountIdAndProfileId(account.getId(), profile.getId()).ifPresent(repository::delete);
        }
    }

    private AccountEntity accountEntity(String identifier) {
        return accountRepository.findByIdentifier(identifier)
                .orElseThrow(() -> new NotFoundException("The account does not exist: " + identifier));
    }

    private ProfileEntity profileEntity(AccountEntity account, String profileName) {
        ProfileEntity profile = account.getProductId() == null ? null
                : profileRepository.findOneByNameAndProductId(profileName, account.getProductId());
        if (profile == null) {
            throw new NotFoundException("The profile does not exist: " + profileName);
        }
        return profile;
    }

    private AccountProfile toDomain(AccountProfileEntity entity, AccountEntity account, ProfileEntity profile) {
        AccountProfile assignment = new AccountProfile();
        assignment.setAccount(account.getIdentifier());
        assignment.setProduct(account.getProductId() == null ? null
                : productRepository.findById(account.getProductId()).map(ProductEntity::getName).orElse(null));
        assignment.setProfile(profile == null ? null : profile.getName());
        assignment.setStartDate(entity.getStartDate());
        assignment.setEndDate(entity.getEndDate());
        assignment.setOrderId(entity.getOrderId());
        assignment.setEndOrderId(entity.getEndOrderId());
        assignment.setAssignedBy(entity.getAssignedBy());
        assignment.setCreatedAt(entity.getCreatedAt());
        return assignment;
    }
}
