// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;

class JpaQuotaProviderTest {

    private JpaQuotaRepository quotas;
    private JpaQuotaDefaultRepository defaults;
    private JpaQuotaRequestRepository requests;
    private JpaQuotaNotificationRepository notifications;
    private JpaProductRepository products;
    private JpaQuotaProvider provider;

    @BeforeEach
    void setUp() {
        quotas = mock(JpaQuotaRepository.class);
        defaults = mock(JpaQuotaDefaultRepository.class);
        requests = mock(JpaQuotaRequestRepository.class);
        notifications = mock(JpaQuotaNotificationRepository.class);
        products = mock(JpaProductRepository.class);
        provider = new JpaQuotaProvider(quotas, defaults, requests, notifications, products);
        when(quotas.saveAndFlush(any(QuotaEntity.class))).thenAnswer(i -> i.getArgument(0));
        when(defaults.saveAndFlush(any(QuotaDefaultEntity.class))).thenAnswer(i -> i.getArgument(0));
        when(requests.saveAndFlush(any(QuotaRequestEntity.class))).thenAnswer(i -> i.getArgument(0));
        when(notifications.saveAndFlush(any(QuotaNotificationEntity.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void product(Long id, String name) {
        ProductEntity product = new ProductEntity();
        product.setId(id);
        product.setName(name);
        when(products.findByName(name)).thenReturn(product);
        when(products.findById(id)).thenReturn(Optional.of(product));
    }

    private static QuotaEntity quota(String kind, String type, String directory, int max) {
        QuotaEntity entity = new QuotaEntity();
        entity.setProductId(1L);
        entity.setKind(kind);
        entity.setAccountType(type);
        entity.setDirectory(directory);
        entity.setMaxCount(max);
        return entity;
    }

    @Test
    void rulesOfAnUnknownProductAreEmpty() {
        assertEquals(List.of(), provider.findRules("ghost"));
        assertFalse(provider.deleteRule("ghost", QuotaKind.ACCOUNT, null, null));
    }

    @Test
    void readsTheRulesOfAProduct() {
        product(1L, "crm");
        when(quotas.findAllByProductId(1L)).thenReturn(List.of(quota("ACCOUNT", "svc", "ad://DC01", 5)));

        List<QuotaRule> rules = provider.findRules("crm");

        assertEquals(List.of(new QuotaRule(QuotaKind.ACCOUNT, "svc", "ad://DC01", 5)), rules);
    }

    @Test
    void saveRuleCreatesThenUpdatesTheSameScope() {
        product(1L, "crm");
        when(quotas.findAllByProductId(1L)).thenReturn(List.of());

        provider.saveRule("crm", new QuotaRule(QuotaKind.ACCOUNT, "svc", null, 5));

        ArgumentCaptor<QuotaEntity> created = ArgumentCaptor.forClass(QuotaEntity.class);
        verify(quotas).saveAndFlush(created.capture());
        assertEquals(1L, created.getValue().getProductId());
        assertEquals(5, created.getValue().getMaxCount());

        QuotaEntity existing = quota("ACCOUNT", "SVC", null, 5);
        when(quotas.findAllByProductId(1L)).thenReturn(List.of(existing));

        provider.saveRule("crm", new QuotaRule(QuotaKind.ACCOUNT, "svc", null, 9));

        assertEquals(9, existing.getMaxCount());
    }

    @Test
    void deleteRuleRemovesOnlyTheMatchingScope() {
        product(1L, "crm");
        QuotaEntity entity = quota("ACCOUNT", "svc", null, 5);
        when(quotas.findAllByProductId(1L)).thenReturn(List.of(entity));

        assertFalse(provider.deleteRule("crm", QuotaKind.GROUP, null, null));
        verify(quotas, never()).delete(any());
        assertFalse(provider.deleteRule("crm", QuotaKind.ACCOUNT, "other", null));
        assertTrue(provider.deleteRule("crm", QuotaKind.ACCOUNT, "SVC", " "));
        verify(quotas).delete(entity);
    }

    @Test
    void defaultsAreSortedAndMaintained() {
        QuotaDefaultEntity b = new QuotaDefaultEntity();
        b.setKind("GROUP");
        b.setMaxCount(3);
        QuotaDefaultEntity a = new QuotaDefaultEntity();
        a.setKind("ACCOUNT");
        a.setAccountType("svc");
        a.setDirectory("ad://DC01");
        a.setMaxCount(2);
        QuotaDefaultEntity c = new QuotaDefaultEntity();
        c.setKind("ACCOUNT");
        c.setMaxCount(1);
        when(defaults.findAll()).thenReturn(List.of(b, a, c));

        List<QuotaRule> found = provider.findDefaults();

        assertEquals(List.of(1, 2, 3), found.stream().map(QuotaRule::max).toList());

        provider.saveDefault(new QuotaRule(QuotaKind.GROUP, null, null, 8));
        assertEquals(8, b.getMaxCount());
        provider.saveDefault(new QuotaRule(QuotaKind.GROUP, null, "ldap://L1", 4));
        verify(defaults).saveAndFlush(b);

        assertTrue(provider.deleteDefault(QuotaKind.GROUP, null, null));
        verify(defaults).delete(b);
        assertFalse(provider.deleteDefault(QuotaKind.ACCOUNT, "nope", null));
    }

    @Test
    void savesAndReadsRequests() {
        product(1L, "crm");
        QuotaRequest request = new QuotaRequest();
        request.setProduct("crm");
        request.setKind(QuotaKind.ACCOUNT);
        request.setAccountType("svc");
        request.setDirectory("ad://DC01");
        request.setCurrentMax(5);
        request.setRequestedMax(10);
        request.setReason("croissance");
        request.setStatus(QuotaStatus.PENDING);
        request.setRequestedBy("alice");
        request.setCreatedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"));

        QuotaRequest saved = provider.saveRequest(request);

        assertEquals("crm", saved.getProduct());
        assertEquals(QuotaStatus.PENDING, saved.getStatus());
        assertEquals(10, (int) saved.getRequestedMax());
        assertEquals("alice", saved.getRequestedBy());
    }

    @Test
    void updatesAnExistingRequestAndFindsItById() {
        product(1L, "crm");
        QuotaRequestEntity existing = new QuotaRequestEntity();
        existing.setId(7L);
        existing.setProductId(1L);
        existing.setKind("ACCOUNT");
        existing.setStatus("PENDING");
        existing.setRequestedMax(10);
        when(requests.findById(7L)).thenReturn(Optional.of(existing));

        QuotaRequest request = provider.findRequest(7L).orElseThrow();
        request.setStatus(QuotaStatus.APPROVED);
        request.setApprovedMax(10);
        request.setDecidedBy("bob");
        provider.saveRequest(request);

        assertEquals("APPROVED", existing.getStatus());
        assertEquals("bob", existing.getDecidedBy());
        assertTrue(provider.findRequest(8L).isEmpty());
    }

    @Test
    void filtersAndSortsRequests() {
        product(1L, "crm");
        product(2L, "erp");
        QuotaRequestEntity old = request(1L, 1L, "PENDING", "2026-01-01T10:00:00Z");
        QuotaRequestEntity recent = request(2L, 1L, "APPROVED", "2026-02-01T10:00:00Z");
        QuotaRequestEntity other = request(3L, 2L, "PENDING", "2026-03-01T10:00:00Z");
        when(requests.findAll()).thenReturn(List.of(old, recent, other));

        assertEquals(List.of(3L, 2L, 1L), provider.findRequests(null, null).stream().map(QuotaRequest::getId).toList());
        assertEquals(List.of(2L, 1L), provider.findRequests("crm", null).stream().map(QuotaRequest::getId).toList());
        assertEquals(List.of(1L), provider.findRequests("crm", QuotaStatus.PENDING).stream()
                .map(QuotaRequest::getId).toList());
        assertEquals(List.of(), provider.findRequests("ghost", null));
    }

    @Test
    void savesAndReadsNotifications() {
        product(1L, "crm");
        QuotaNotification notification = new QuotaNotification();
        notification.setProduct("crm");
        notification.setEventType("REACHED");
        notification.setKind(QuotaKind.GROUP);
        notification.setMax(4);
        notification.setCreatedAt(OffsetDateTime.parse("2026-01-01T10:00:00Z"));

        QuotaNotification saved = provider.saveNotification(notification);

        assertEquals("crm", saved.getProduct());
        assertEquals("REACHED", saved.getEventType());
        assertNull(saved.getReadAt());
    }

    @Test
    void marksAnExistingNotificationAndFindsItById() {
        product(1L, "crm");
        QuotaNotificationEntity existing = notification(5L, 1L, "2026-01-01T10:00:00Z", null);
        when(notifications.findById(5L)).thenReturn(Optional.of(existing));

        QuotaNotification found = provider.findNotification(5L).orElseThrow();
        found.setReadAt(OffsetDateTime.parse("2026-01-02T10:00:00Z"));
        provider.saveNotification(found);

        assertEquals(OffsetDateTime.parse("2026-01-02T10:00:00Z"), existing.getReadAt());
        assertTrue(provider.findNotification(6L).isEmpty());
    }

    @Test
    void filtersAndSortsNotifications() {
        product(1L, "crm");
        product(2L, "erp");
        QuotaNotificationEntity read = notification(1L, 1L, "2026-01-01T10:00:00Z", OffsetDateTime.now());
        QuotaNotificationEntity unread = notification(2L, 1L, "2026-02-01T10:00:00Z", null);
        QuotaNotificationEntity other = notification(3L, 2L, "2026-03-01T10:00:00Z", null);
        when(notifications.findAll()).thenReturn(List.of(read, unread, other));

        assertEquals(List.of(3L, 2L, 1L), provider.findNotifications(null, false).stream()
                .map(QuotaNotification::getId).toList());
        assertEquals(List.of(2L), provider.findNotifications("crm", true).stream()
                .map(QuotaNotification::getId).toList());
        assertEquals(List.of(), provider.findNotifications("ghost", false));
    }

    private static QuotaRequestEntity request(Long id, Long productId, String status, String createdAt) {
        QuotaRequestEntity entity = new QuotaRequestEntity();
        entity.setId(id);
        entity.setProductId(productId);
        entity.setKind("ACCOUNT");
        entity.setStatus(status);
        entity.setRequestedMax(10);
        entity.setCreatedAt(OffsetDateTime.parse(createdAt));
        return entity;
    }

    private static QuotaNotificationEntity notification(Long id, Long productId, String createdAt,
            OffsetDateTime readAt) {
        QuotaNotificationEntity entity = new QuotaNotificationEntity();
        entity.setId(id);
        entity.setProductId(productId);
        entity.setEventType("REACHED");
        entity.setKind("ACCOUNT");
        entity.setCreatedAt(OffsetDateTime.parse(createdAt));
        entity.setReadAt(readAt);
        return entity;
    }
}
