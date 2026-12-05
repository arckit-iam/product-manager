// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import arckit.productmanager.domain.exception.AccountConflictException;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.exception.QuotaExceededException;
import arckit.productmanager.domain.model.AccountKind;
import arckit.productmanager.domain.model.AccountType;
import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;
import arckit.productmanager.domain.model.QuotaUsage;
import arckit.productmanager.domain.port.AccountProvider;
import arckit.productmanager.domain.port.AccountTypeCatalog;
import arckit.productmanager.domain.port.DirectoryCatalog;
import arckit.productmanager.domain.port.ProductProvider;
import arckit.productmanager.domain.port.ProfileProvider;
import arckit.productmanager.domain.port.QuotaProvider;
import arckit.productmanager.domain.service.QuotaManager;

@Service
public class HexaQuotaService implements QuotaManager {

    static final String REACHED = "REACHED";
    static final String REFUSED = "REFUSED";
    static final String INCREASED = "INCREASED";
    static final String REJECTED = "REJECTED";

    private final QuotaProvider quotas;
    private final AccountProvider accounts;
    private final ProfileProvider profiles;
    private final ProductProvider products;
    private final AccountTypeCatalog catalog;
    private final DirectoryCatalog directories;

    @Autowired
    HexaQuotaService(QuotaProvider quotas, AccountProvider accounts, ProfileProvider profiles,
            ProductProvider products, AccountTypeCatalog catalog, DirectoryCatalog directories) {
        this.quotas = quotas;
        this.accounts = accounts;
        this.profiles = profiles;
        this.products = products;
        this.catalog = catalog;
        this.directories = directories;
    }

    // ---- Règles ------------------------------------------------------------------------------

    @Override
    public List<QuotaUsage> getUsage(String product) {
        requireProduct(product);
        return quotas.findRules(product).stream()
                .sorted(Comparator.comparing(QuotaRule::kind)
                        .thenComparing(r -> r.accountType() == null ? "" : r.accountType())
                        .thenComparing(r -> r.directory() == null ? "" : r.directory()))
                .map(rule -> new QuotaUsage(rule, used(product, rule)))
                .toList();
    }

    @Override
    public QuotaUsage setRule(String product, QuotaRule rule) {
        requireProduct(product);
        validateScope(rule);
        quotas.saveRule(product, rule);
        return new QuotaUsage(rule, used(product, rule));
    }

    @Override
    public void deleteRule(String product, QuotaKind kind, String accountType, String directory) {
        requireProduct(product);
        if (!quotas.deleteRule(product, kind, accountType, directory)) {
            throw new NotFoundException("No such quota for the product: " + product);
        }
    }

    @Override
    public List<QuotaRule> getDefaults() {
        return quotas.findDefaults();
    }

    @Override
    public QuotaRule setDefault(QuotaRule rule) {
        validateScope(rule);
        quotas.saveDefault(rule);
        return rule;
    }

    @Override
    public void deleteDefault(QuotaKind kind, String accountType, String directory) {
        if (!quotas.deleteDefault(kind, accountType, directory)) {
            throw new NotFoundException("No such default quota");
        }
    }

    @Override
    public void applyDefaults(String product) {
        quotas.findDefaults().forEach(rule -> quotas.saveRule(product, rule));
    }

    private void validateScope(QuotaRule rule) {
        if (rule.accountType() != null) {
            AccountType type = catalog.findByName(rule.accountType()).orElseThrow(
                    () -> new InvalidAccountException("Unknown account type: " + rule.accountType()));
            if (type.kind() != AccountKind.NON_USER) {
                throw new InvalidAccountException("Type " + rule.accountType() + " is not a non-user account type");
            }
        }
        if (rule.directory() != null && directories.findById(rule.directory()).isEmpty()) {
            throw new InvalidAccountException("Unknown directory: " + rule.directory());
        }
    }

    // ---- Contrôle à la création --------------------------------------------------------------

    @Override
    public void checkAccountQuota(String product, String accountType, String directory) {
        check(product, QuotaKind.ACCOUNT, accountType, directory);
    }

    @Override
    public void checkGroupQuota(String product, String directory) {
        check(product, QuotaKind.GROUP, null, directory);
    }

    @Override
    public void noteAccountCreated(String product, String accountType, String directory) {
        noteCreated(product, QuotaKind.ACCOUNT, accountType, directory);
    }

    @Override
    public void noteGroupCreated(String product, String directory) {
        noteCreated(product, QuotaKind.GROUP, null, directory);
    }

    private void check(String product, QuotaKind kind, String accountType, String directory) {
        Optional<QuotaRule> rule = effectiveRule(product, kind, accountType, effectiveDirectory(directory));
        if (rule.isEmpty()) {
            return;
        }
        long used = used(product, rule.get());
        if (used >= rule.get().max()) {
            notifyOnce(product, REFUSED, rule.get());
            throw new QuotaExceededException("Quota reached for product '" + product + "' (" + describe(rule.get())
                    + ": " + used + "/" + rule.get().max() + "). An administrator can raise it; "
                    + "the product owner can request an increase.");
        }
    }

    private void noteCreated(String product, QuotaKind kind, String accountType, String directory) {
        effectiveRule(product, kind, accountType, effectiveDirectory(directory))
                .filter(rule -> used(product, rule) >= rule.max())
                .ifPresent(rule -> notifyOnce(product, REACHED, rule));
    }

    /** La règle la plus fine parmi celles qui s'appliquent ; vide s'il n'y en a aucune (pas de limite). */
    Optional<QuotaRule> effectiveRule(String product, QuotaKind kind, String accountType, String directory) {
        return quotas.findRules(product).stream()
                .filter(rule -> rule.matches(kind, accountType, directory))
                .max(Comparator.comparingInt(QuotaRule::specificity));
    }

    private long used(String product, QuotaRule rule) {
        if (rule.kind() == QuotaKind.ACCOUNT) {
            return accounts.findAll(product, null, false).stream()
                    .filter(a -> rule.accountType() == null || rule.accountType().equalsIgnoreCase(a.getType()))
                    .filter(a -> rule.directory() == null || rule.directory().equals(effectiveDirectory(a.getDirectory())))
                    .count();
        }
        return profiles.getProfilesByProduct(product).stream()
                .filter(p -> rule.directory() == null || rule.directory().equals(effectiveDirectory(p.getDirectory())))
                .count();
    }

    /** Un compte ou un groupe sans annuaire est dans l'annuaire par défaut. */
    private String effectiveDirectory(String directory) {
        return directory == null || directory.isBlank() ? directories.defaultDirectory().id() : directory;
    }

    private static String describe(QuotaRule rule) {
        StringBuilder text = new StringBuilder(rule.kind() == QuotaKind.ACCOUNT ? "accounts" : "security groups");
        if (rule.accountType() != null) {
            text.append(", type ").append(rule.accountType());
        }
        if (rule.directory() != null) {
            text.append(", directory ").append(rule.directory());
        }
        return text.toString();
    }

    // ---- Notifications -----------------------------------------------------------------------

    private void notifyOnce(String product, String eventType, QuotaRule rule) {
        boolean alreadyPending = quotas.findNotifications(product, true).stream()
                .anyMatch(n -> n.getEventType().equals(eventType)
                        && rule.sameScope(n.getKind(), n.getAccountType(), n.getDirectory()));
        if (!alreadyPending) {
            notify(product, eventType, rule.kind(), rule.accountType(), rule.directory(), rule.max());
        }
    }

    private void notify(String product, String eventType, QuotaKind kind, String accountType, String directory,
            Integer max) {
        QuotaNotification notification = new QuotaNotification();
        notification.setProduct(product);
        notification.setEventType(eventType);
        notification.setKind(kind);
        notification.setAccountType(accountType);
        notification.setDirectory(directory);
        notification.setMax(max);
        notification.setCreatedAt(OffsetDateTime.now());
        quotas.saveNotification(notification);
    }

    @Override
    public List<QuotaNotification> getNotifications(String product, boolean unreadOnly) {
        if (product != null) {
            requireProduct(product);
        }
        return quotas.findNotifications(product, unreadOnly);
    }

    @Override
    public QuotaNotification markRead(String product, Long notificationId) {
        requireProduct(product);
        QuotaNotification notification = quotas.findNotification(notificationId)
                .filter(n -> product.equals(n.getProduct()))
                .orElseThrow(() -> new NotFoundException("The notification does not exist: " + notificationId));
        if (notification.getReadAt() == null) {
            notification.setReadAt(OffsetDateTime.now());
            notification = quotas.saveNotification(notification);
        }
        return notification;
    }

    // ---- Demandes d'augmentation -------------------------------------------------------------

    @Override
    public QuotaRequest requestIncrease(String product, QuotaKind kind, String accountType, String directory,
            int requestedMax, String reason, String requestedBy) {
        requireProduct(product);
        QuotaRule rule = quotas.findRules(product).stream()
                .filter(r -> r.sameScope(kind, accountType, directory))
                .findFirst()
                .orElseThrow(() -> new InvalidAccountException("There is no such quota to increase"));
        if (requestedMax <= rule.max()) {
            throw new InvalidAccountException("The requested quota (" + requestedMax
                    + ") must exceed the current one (" + rule.max() + ")");
        }
        if (quotas.findRequests(product, QuotaStatus.PENDING).stream()
                .anyMatch(r -> rule.sameScope(r.getKind(), r.getAccountType(), r.getDirectory()))) {
            throw new AccountConflictException("A request is already pending for this quota");
        }
        QuotaRequest request = new QuotaRequest();
        request.setProduct(product);
        request.setKind(rule.kind());
        request.setAccountType(rule.accountType());
        request.setDirectory(rule.directory());
        request.setCurrentMax(rule.max());
        request.setRequestedMax(requestedMax);
        request.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        request.setRequestedBy(requestedBy);
        request.setCreatedAt(OffsetDateTime.now());
        return quotas.saveRequest(request);
    }

    @Override
    public QuotaRequest approve(Long requestId, Integer approvedMax, String comment, String decidedBy) {
        QuotaRequest request = pending(requestId);
        int max = approvedMax != null ? approvedMax : request.getRequestedMax();
        QuotaRule rule = new QuotaRule(request.getKind(), request.getAccountType(), request.getDirectory(), max);
        quotas.saveRule(request.getProduct(), rule);
        request.setApprovedMax(max);
        decide(request, QuotaStatus.APPROVED, comment, decidedBy);
        notify(request.getProduct(), INCREASED, rule.kind(), rule.accountType(), rule.directory(), max);
        return request;
    }

    @Override
    public QuotaRequest reject(Long requestId, String comment, String decidedBy) {
        QuotaRequest request = pending(requestId);
        decide(request, QuotaStatus.REJECTED, comment, decidedBy);
        notify(request.getProduct(), REJECTED, request.getKind(), request.getAccountType(), request.getDirectory(),
                request.getCurrentMax());
        return request;
    }

    private QuotaRequest pending(Long requestId) {
        QuotaRequest request = getRequest(requestId);
        if (request.getStatus() != QuotaStatus.PENDING) {
            throw new AccountConflictException("The request has already been decided: " + requestId);
        }
        return request;
    }

    private void decide(QuotaRequest request, QuotaStatus status, String comment, String decidedBy) {
        request.setStatus(status);
        request.setDecidedBy(decidedBy);
        request.setDecisionComment(comment == null || comment.isBlank() ? null : comment.trim());
        request.setDecidedAt(OffsetDateTime.now());
        quotas.saveRequest(request);
    }

    @Override
    public QuotaRequest getRequest(Long requestId) {
        return quotas.findRequest(requestId)
                .orElseThrow(() -> new NotFoundException("The request does not exist: " + requestId));
    }

    @Override
    public List<QuotaRequest> getRequests(String product, QuotaStatus status) {
        if (product != null) {
            requireProduct(product);
        }
        return quotas.findRequests(product, status);
    }

    private void requireProduct(String product) {
        if (product == null || !products.existeByName(product)) {
            throw new NotFoundException("The product does not exist: " + product);
        }
    }
}
