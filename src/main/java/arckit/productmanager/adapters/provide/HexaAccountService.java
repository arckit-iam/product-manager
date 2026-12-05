// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import arckit.productmanager.domain.exception.AccountConflictException;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountKind;
import arckit.productmanager.domain.model.AccountMatch;
import arckit.productmanager.domain.model.AccountSource;
import arckit.productmanager.domain.model.AccountType;
import arckit.productmanager.domain.model.ProvisioningOrder;
import arckit.productmanager.domain.port.AccountProvider;
import arckit.productmanager.domain.port.AccountTypeCatalog;
import arckit.productmanager.domain.port.DirectoryCatalog;
import arckit.productmanager.domain.port.OrderPublisher;
import arckit.productmanager.domain.port.ProductProvider;
import arckit.productmanager.domain.service.AccountManager;
import arckit.productmanager.domain.service.OrderSchedule;
import arckit.productmanager.domain.service.QuotaManager;

@Service
public class HexaAccountService implements AccountManager {

    private static final String DELETED = "DELETED";

    private final AccountProvider accountProvider;
    private final ProductProvider productProvider;
    private final AccountTypeCatalog catalog;
    private final DirectoryCatalog directories;
    private final OrderPublisher orderPublisher;
    private final OrderSchedule schedule;
    private final QuotaManager quotas;

    @Autowired
    HexaAccountService(AccountProvider accountProvider, ProductProvider productProvider,
            AccountTypeCatalog catalog, DirectoryCatalog directories, OrderPublisher orderPublisher,
            OrderSchedule schedule, QuotaManager quotas) {
        this.accountProvider = accountProvider;
        this.productProvider = productProvider;
        this.catalog = catalog;
        this.directories = directories;
        this.orderPublisher = orderPublisher;
        this.schedule = schedule;
        this.quotas = quotas;
    }

    @Override
    public List<AccountType> getAccountTypes() {
        return catalog.findAll().stream().filter(t -> t.kind() == AccountKind.NON_USER).toList();
    }

    @Override
    public List<Account> getAccounts(String productName, String typeName, boolean uncorrelatedOnly) {
        return accountProvider.findAll(productName, typeName, uncorrelatedOnly);
    }

    @Override
    public Account getAccount(String identifier) {
        return accountProvider.findByIdentifier(identifier)
                .orElseThrow(() -> new NotFoundException("The account does not exist: " + identifier));
    }

    @Override
    public Account createAccount(String identifier, String typeName, String productName,
            Map<String, Object> metadata, LocalDate startDate, LocalDate endDate) {
        if (identifier == null || identifier.isBlank()) {
            throw new InvalidAccountException("The account identifier is required");
        }
        if (accountProvider.existsByIdentifier(identifier)) {
            throw new AccountConflictException("The account already exists: " + identifier);
        }
        AccountMatch match = resolveType(identifier, typeName);
        String product = productName != null ? productName : match.product().orElse(null);
        if (product == null) {
            throw new InvalidAccountException("A product is required: none given and none captured by the type pattern");
        }
        if (!productProvider.existeByName(product)) {
            throw new NotFoundException("The product does not exist: " + product);
        }
        match.type().validateMetadata(metadata);
        validateDates(startDate, endDate);
        String directory = match.type().directory() != null ? match.type().directory()
                : directories.defaultDirectory().id();
        quotas.checkAccountQuota(product, match.type().name(), directory);

        Account account = new Account();
        account.setIdentifier(identifier);
        account.setType(match.type().name());
        account.setDirectory(directory);
        account.setProduct(product);
        account.setSource(AccountSource.API);
        account.setMetadata(metadata == null ? new HashMap<>() : new HashMap<>(metadata));
        account.setStartDate(startDate);
        account.setEndDate(endDate);
        scheduleCreation(account);
        if (endDate != null) {
            try {
                scheduleEnd(account);
            } catch (RuntimeException e) {
                orderPublisher.cancel(account.getOrderId());
                throw e;
            }
        }
        account.setCreatedAt(OffsetDateTime.now());
        Account saved = accountProvider.save(account);
        quotas.noteAccountCreated(product, saved.getType(), saved.getDirectory());
        return saved;
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new InvalidAccountException("The end date cannot be before the start date");
        }
        if (endDate != null && endDate.isBefore(schedule.today())) {
            throw new InvalidAccountException("The end date cannot be in the past");
        }
    }

    private void scheduleCreation(Account account) {
        ProvisioningOrder order = ProvisioningOrder.forAccount(ProvisioningOrder.Action.CREATE, account,
                schedule.startAt(account.getStartDate()), "account:" + account.getIdentifier());
        orderPublisher.submit(order);
        account.setOrderId(order.id());
    }

    private void scheduleEnd(Account account) {
        ProvisioningOrder order = ProvisioningOrder.forAccount(ProvisioningOrder.Action.DELETE, account,
                schedule.endAt(account.getEndDate()), "account:" + account.getIdentifier() + ":end");
        orderPublisher.submit(order);
        account.setEndOrderId(order.id());
    }

    private void cancel(UUID orderId) {
        if (orderId != null) {
            orderPublisher.cancel(orderId);
        }
    }

    private AccountMatch resolveType(String identifier, String typeName) {
        if (typeName == null) {
            return catalog.classify(identifier, AccountKind.NON_USER).orElseThrow(
                    () -> new InvalidAccountException("No account type recognizes the identifier " + identifier));
        }
        AccountType type = catalog.findByName(typeName)
                .orElseThrow(() -> new InvalidAccountException("Unknown account type: " + typeName));
        if (type.kind() != AccountKind.NON_USER) {
            throw new InvalidAccountException("Type " + typeName + " is not a non-user account type");
        }
        return type.match(identifier).orElseThrow(
                () -> new InvalidAccountException("The identifier does not match the pattern of type " + typeName));
    }

    @Override
    public Account updateMetadata(String identifier, Map<String, Object> metadata) {
        Account account = getAccount(identifier);
        AccountType type = catalog.findByName(account.getType())
                .orElseThrow(() -> new InvalidAccountException("Unknown account type: " + account.getType()));
        type.validateMetadata(metadata);
        account.setMetadata(metadata == null ? new HashMap<>() : new HashMap<>(metadata));
        return accountProvider.save(account);
    }

    @Override
    public Account correlate(String identifier, String productName) {
        Account account = getAccount(identifier);
        if (productName == null || !productProvider.existeByName(productName)) {
            throw new NotFoundException("The product does not exist: " + productName);
        }
        account.setProduct(productName);
        return accountProvider.save(account);
    }

    @Override
    public int correlateAll() {
        int correlated = 0;
        for (Account account : accountProvider.findAll(null, null, true)) {
            Optional<String> product = catalog.findByName(account.getType())
                    .flatMap(type -> type.match(account.getIdentifier()))
                    .flatMap(AccountMatch::product)
                    .filter(productProvider::existeByName);
            if (product.isPresent()) {
                account.setProduct(product.get());
                accountProvider.save(account);
                correlated++;
            }
        }
        return correlated;
    }

    @Override
    public Account updateDates(String identifier, LocalDate startDate, LocalDate endDate) {
        Account account = getAccount(identifier);
        if (schedule.hasEnded(account.getEndDate())) {
            throw new AccountConflictException("The account has already expired: " + identifier);
        }
        boolean started = schedule.hasStarted(account.getStartDate());
        if (started && !Objects.equals(startDate, account.getStartDate())) {
            throw new InvalidAccountException("The start date cannot change once the account is created");
        }
        validateDates(startDate, endDate);

        if (!started) {
            cancel(account.getOrderId());
            account.setStartDate(startDate);
            scheduleCreation(account);
        }
        if (!Objects.equals(endDate, account.getEndDate())) {
            cancel(account.getEndOrderId());
            account.setEndOrderId(null);
            account.setEndDate(endDate);
            if (endDate != null) {
                scheduleEnd(account);
            }
        }
        return accountProvider.save(account);
    }

    @Override
    public void cancelPending(String identifier) {
        Account account = getAccount(identifier);
        if (!schedule.hasStarted(account.getStartDate())) {
            cancel(account.getOrderId());
            cancel(account.getEndOrderId());
            accountProvider.deleteByIdentifier(identifier);
        } else if (account.getEndDate() != null && !schedule.hasEnded(account.getEndDate())) {
            cancel(account.getEndOrderId());
            account.setEndOrderId(null);
            account.setEndDate(null);
            accountProvider.save(account);
        } else {
            throw new AccountConflictException("No pending order for the account: " + identifier);
        }
    }

    @Override
    public void deleteAccount(String identifier) {
        Account account = getAccount(identifier);
        cancel(account.getEndOrderId());
        if (!schedule.hasStarted(account.getStartDate())) {
            // Création encore à venir : rien n'existe dans l'annuaire, il suffit de l'annuler.
            cancel(account.getOrderId());
        } else if (!schedule.hasEnded(account.getEndDate())) {
            orderPublisher.submit(ProvisioningOrder.forAccount(ProvisioningOrder.Action.DELETE, account,
                    schedule.now(), "account:" + identifier + ":delete"));
        }
        accountProvider.deleteByIdentifier(identifier);
    }

    @Override
    public void releaseProduct(String productName) {
        for (Account account : accountProvider.findAll(productName, null, false)) {
            if (account.getSource() == AccountSource.API) {
                deleteAccount(account.getIdentifier());
            } else {
                // Compte découvert dans l'annuaire : il existe indépendamment du produit, on le détache seulement.
                account.setProduct(null);
                accountProvider.save(account);
            }
        }
    }

    @Override
    public void discover(String identifier, String eventType) {
        if (identifier == null || identifier.isBlank()) {
            return;
        }
        if (DELETED.equalsIgnoreCase(eventType)) {
            accountProvider.deleteByIdentifier(identifier);
            return;
        }
        if (accountProvider.existsByIdentifier(identifier)) {
            return;
        }
        catalog.classify(identifier, AccountKind.NON_USER).ifPresent(match -> {
            Account account = new Account();
            account.setIdentifier(identifier);
            account.setType(match.type().name());
            account.setProduct(match.product().filter(productProvider::existeByName).orElse(null));
            account.setSource(AccountSource.DISCOVERED);
            account.setCreatedAt(OffsetDateTime.now());
            accountProvider.save(account);
        });
    }
}
