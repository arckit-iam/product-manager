// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;
import arckit.productmanager.domain.port.QuotaProvider;

@Repository
public class JpaQuotaProvider implements QuotaProvider {

    private final JpaQuotaRepository quotaRepository;
    private final JpaQuotaDefaultRepository defaultRepository;
    private final JpaQuotaRequestRepository requestRepository;
    private final JpaQuotaNotificationRepository notificationRepository;
    private final JpaProductRepository productRepository;

    @Autowired
    public JpaQuotaProvider(JpaQuotaRepository quotaRepository, JpaQuotaDefaultRepository defaultRepository,
            JpaQuotaRequestRepository requestRepository, JpaQuotaNotificationRepository notificationRepository,
            JpaProductRepository productRepository) {
        this.quotaRepository = quotaRepository;
        this.defaultRepository = defaultRepository;
        this.requestRepository = requestRepository;
        this.notificationRepository = notificationRepository;
        this.productRepository = productRepository;
    }

    // ---- Règles d'un produit -----------------------------------------------------------------

    @Override
    public List<QuotaRule> findRules(String product) {
        Long productId = productId(product);
        if (productId == null) {
            return List.of();
        }
        return quotaRepository.findAllByProductId(productId).stream()
                .map(e -> new QuotaRule(QuotaKind.valueOf(e.getKind()), e.getAccountType(), e.getDirectory(),
                        e.getMaxCount()))
                .toList();
    }

    @Override
    @Transactional
    public void saveRule(String product, QuotaRule rule) {
        Long productId = productId(product);
        QuotaEntity entity = quotaRepository.findAllByProductId(productId).stream()
                .filter(e -> sameScope(rule, e.getKind(), e.getAccountType(), e.getDirectory()))
                .findFirst()
                .orElseGet(QuotaEntity::new);
        entity.setProductId(productId);
        entity.setKind(rule.kind().name());
        entity.setAccountType(rule.accountType());
        entity.setDirectory(rule.directory());
        entity.setMaxCount(rule.max());
        quotaRepository.saveAndFlush(entity);
    }

    @Override
    @Transactional
    public boolean deleteRule(String product, QuotaKind kind, String accountType, String directory) {
        Long productId = productId(product);
        if (productId == null) {
            return false;
        }
        Optional<QuotaEntity> entity = quotaRepository.findAllByProductId(productId).stream()
                .filter(e -> sameScope(kind, accountType, directory, e.getKind(), e.getAccountType(), e.getDirectory()))
                .findFirst();
        entity.ifPresent(quotaRepository::delete);
        return entity.isPresent();
    }

    // ---- Valeurs par défaut ------------------------------------------------------------------

    @Override
    public List<QuotaRule> findDefaults() {
        return defaultRepository.findAll().stream()
                .map(e -> new QuotaRule(QuotaKind.valueOf(e.getKind()), e.getAccountType(), e.getDirectory(),
                        e.getMaxCount()))
                .sorted(Comparator.comparing(QuotaRule::kind)
                        .thenComparing(r -> r.accountType() == null ? "" : r.accountType())
                        .thenComparing(r -> r.directory() == null ? "" : r.directory()))
                .toList();
    }

    @Override
    @Transactional
    public void saveDefault(QuotaRule rule) {
        QuotaDefaultEntity entity = defaultRepository.findAll().stream()
                .filter(e -> sameScope(rule, e.getKind(), e.getAccountType(), e.getDirectory()))
                .findFirst()
                .orElseGet(QuotaDefaultEntity::new);
        entity.setKind(rule.kind().name());
        entity.setAccountType(rule.accountType());
        entity.setDirectory(rule.directory());
        entity.setMaxCount(rule.max());
        defaultRepository.saveAndFlush(entity);
    }

    @Override
    @Transactional
    public boolean deleteDefault(QuotaKind kind, String accountType, String directory) {
        Optional<QuotaDefaultEntity> entity = defaultRepository.findAll().stream()
                .filter(e -> sameScope(kind, accountType, directory, e.getKind(), e.getAccountType(), e.getDirectory()))
                .findFirst();
        entity.ifPresent(defaultRepository::delete);
        return entity.isPresent();
    }

    // ---- Demandes ----------------------------------------------------------------------------

    @Override
    public QuotaRequest saveRequest(QuotaRequest request) {
        QuotaRequestEntity entity = request.getId() == null ? new QuotaRequestEntity()
                : requestRepository.findById(request.getId()).orElseGet(QuotaRequestEntity::new);
        entity.setProductId(productId(request.getProduct()));
        entity.setKind(request.getKind().name());
        entity.setAccountType(request.getAccountType());
        entity.setDirectory(request.getDirectory());
        entity.setCurrentMax(request.getCurrentMax());
        entity.setRequestedMax(request.getRequestedMax());
        entity.setApprovedMax(request.getApprovedMax());
        entity.setReason(request.getReason());
        entity.setStatus(request.getStatus().name());
        entity.setRequestedBy(request.getRequestedBy());
        entity.setDecidedBy(request.getDecidedBy());
        entity.setDecisionComment(request.getDecisionComment());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setDecidedAt(request.getDecidedAt());
        return toDomain(requestRepository.saveAndFlush(entity));
    }

    @Override
    public Optional<QuotaRequest> findRequest(Long id) {
        return requestRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<QuotaRequest> findRequests(String product, QuotaStatus status) {
        Long productId = product == null ? null : productId(product);
        if (product != null && productId == null) {
            return List.of();
        }
        return requestRepository.findAll().stream()
                .filter(e -> productId == null || productId.equals(e.getProductId()))
                .filter(e -> status == null || status.name().equals(e.getStatus()))
                .sorted(Comparator.comparing(QuotaRequestEntity::getCreatedAt).reversed()
                        .thenComparing(QuotaRequestEntity::getId, Comparator.reverseOrder()))
                .map(this::toDomain)
                .toList();
    }

    // ---- Notifications -----------------------------------------------------------------------

    @Override
    public QuotaNotification saveNotification(QuotaNotification notification) {
        QuotaNotificationEntity entity = notification.getId() == null ? new QuotaNotificationEntity()
                : notificationRepository.findById(notification.getId()).orElseGet(QuotaNotificationEntity::new);
        entity.setProductId(productId(notification.getProduct()));
        entity.setEventType(notification.getEventType());
        entity.setKind(notification.getKind().name());
        entity.setAccountType(notification.getAccountType());
        entity.setDirectory(notification.getDirectory());
        entity.setMaxCount(notification.getMax());
        entity.setCreatedAt(notification.getCreatedAt());
        entity.setReadAt(notification.getReadAt());
        return toDomain(notificationRepository.saveAndFlush(entity));
    }

    @Override
    public Optional<QuotaNotification> findNotification(Long id) {
        return notificationRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<QuotaNotification> findNotifications(String product, boolean unreadOnly) {
        Long productId = product == null ? null : productId(product);
        if (product != null && productId == null) {
            return List.of();
        }
        return notificationRepository.findAll().stream()
                .filter(e -> productId == null || productId.equals(e.getProductId()))
                .filter(e -> !unreadOnly || e.getReadAt() == null)
                .sorted(Comparator.comparing(QuotaNotificationEntity::getCreatedAt).reversed()
                        .thenComparing(QuotaNotificationEntity::getId, Comparator.reverseOrder()))
                .map(this::toDomain)
                .toList();
    }

    // ---- Conversions -------------------------------------------------------------------------

    private Long productId(String product) {
        if (product == null) {
            return null;
        }
        ProductEntity entity = productRepository.findByName(product);
        return entity == null ? null : entity.getId();
    }

    private String productName(Long productId) {
        return productId == null ? null
                : productRepository.findById(productId).map(ProductEntity::getName).orElse(null);
    }

    private static boolean sameScope(QuotaRule rule, String kind, String accountType, String directory) {
        return rule.sameScope(QuotaKind.valueOf(kind), accountType, directory);
    }

    private static boolean sameScope(QuotaKind kind, String accountType, String directory, String entityKind,
            String entityType, String entityDirectory) {
        return kind.name().equals(entityKind)
                && (accountType == null || accountType.isBlank() ? entityType == null
                        : accountType.equalsIgnoreCase(entityType))
                && Objects.equals(directory == null || directory.isBlank() ? null : directory, entityDirectory);
    }

    private QuotaRequest toDomain(QuotaRequestEntity entity) {
        QuotaRequest request = new QuotaRequest();
        request.setId(entity.getId());
        request.setProduct(productName(entity.getProductId()));
        request.setKind(QuotaKind.valueOf(entity.getKind()));
        request.setAccountType(entity.getAccountType());
        request.setDirectory(entity.getDirectory());
        request.setCurrentMax(entity.getCurrentMax());
        request.setRequestedMax(entity.getRequestedMax());
        request.setApprovedMax(entity.getApprovedMax());
        request.setReason(entity.getReason());
        request.setStatus(QuotaStatus.valueOf(entity.getStatus()));
        request.setRequestedBy(entity.getRequestedBy());
        request.setDecidedBy(entity.getDecidedBy());
        request.setDecisionComment(entity.getDecisionComment());
        request.setCreatedAt(entity.getCreatedAt());
        request.setDecidedAt(entity.getDecidedAt());
        return request;
    }

    private QuotaNotification toDomain(QuotaNotificationEntity entity) {
        QuotaNotification notification = new QuotaNotification();
        notification.setId(entity.getId());
        notification.setProduct(productName(entity.getProductId()));
        notification.setEventType(entity.getEventType());
        notification.setKind(QuotaKind.valueOf(entity.getKind()));
        notification.setAccountType(entity.getAccountType());
        notification.setDirectory(entity.getDirectory());
        notification.setMax(entity.getMaxCount());
        notification.setCreatedAt(entity.getCreatedAt());
        notification.setReadAt(entity.getReadAt());
        return notification;
    }
}
