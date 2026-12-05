// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import arckit.productmanager.adapters.config.ConfiguredDirectoryCatalog;
import arckit.productmanager.adapters.config.DirectoryProperties;
import arckit.productmanager.domain.exception.AccountConflictException;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.exception.QuotaExceededException;
import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountKind;
import arckit.productmanager.domain.model.AccountType;
import arckit.productmanager.domain.model.Profile;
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

class HexaQuotaServiceTest {

    private static final String DEFAULT_DIR = "ldap://LDAP01";
    private static final String AD = "ad://AD01";

    private final AccountType batch = new AccountType("batch", AccountKind.NON_USER, Pattern.compile("b-.*"), List.of());
    private final AccountType api = new AccountType("api", AccountKind.NON_USER, Pattern.compile("a-.*"), List.of(), AD);
    private final AccountType employee = new AccountType("employee", AccountKind.USER, Pattern.compile("[a-z]+"),
            List.of());

    private AccountProvider accounts;
    private ProfileProvider profiles;
    private ProductProvider products;
    private InMemoryQuotas store;
    private HexaQuotaService service;
    private final List<Account> accountList = new ArrayList<>();
    private final List<Profile> profileList = new ArrayList<>();

    @BeforeEach
    void setUp() {
        accounts = mock(AccountProvider.class);
        profiles = mock(ProfileProvider.class);
        products = mock(ProductProvider.class);
        store = new InMemoryQuotas();
        AccountTypeCatalog catalog = new AccountTypeCatalog() {
            @Override
            public List<AccountType> findAll() {
                return List.of(batch, api, employee);
            }

            @Override
            public Optional<AccountType> findByName(String name) {
                return findAll().stream().filter(t -> t.name().equals(name)).findFirst();
            }
        };
        DirectoryProperties properties = new DirectoryProperties();
        DirectoryProperties.Target ad = new DirectoryProperties.Target();
        ad.setId(AD);
        properties.getTargets().add(ad);
        DirectoryCatalog directories = new ConfiguredDirectoryCatalog(properties, DEFAULT_DIR);
        service = new HexaQuotaService(store, accounts, profiles, products, catalog, directories);
        when(products.existeByName("compta")).thenReturn(true);
        when(accounts.findAll("compta", null, false)).thenAnswer(i -> List.copyOf(accountList));
        when(profiles.getProfilesByProduct("compta")).thenAnswer(i -> List.copyOf(profileList));
    }

    private void addAccount(String type, String directory) {
        Account account = new Account();
        account.setIdentifier("id-" + accountList.size());
        account.setType(type);
        account.setDirectory(directory);
        account.setProduct("compta");
        accountList.add(account);
    }

    private void addProfile(String directory) {
        Profile profile = new Profile();
        profile.setName("g" + profileList.size());
        profile.setDirectory(directory);
        profileList.add(profile);
    }

    private void notifyOf(QuotaRule rule) {
        service.setRule("compta", rule);
    }

    @Test
    void withoutAnyRuleThereIsNoLimit() {
        for (int i = 0; i < 50; i++) {
            addAccount("batch", DEFAULT_DIR);
        }
        service.checkAccountQuota("compta", "batch", DEFAULT_DIR);
        service.checkGroupQuota("compta", DEFAULT_DIR);
    }

    @Test
    void refusesCreationOnceTheQuotaIsReached() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 2));
        addAccount("batch", DEFAULT_DIR);
        service.checkAccountQuota("compta", "batch", DEFAULT_DIR);
        addAccount("batch", DEFAULT_DIR);

        QuotaExceededException e = assertThrows(QuotaExceededException.class,
                () -> service.checkAccountQuota("compta", "batch", DEFAULT_DIR));
        assertTrue(e.getMessage().contains("2/2"));
    }

    @Test
    void theFinestRuleWinsEvenWhenItIsStricter() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, null, null, 100));
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", DEFAULT_DIR, 1));
        addAccount("batch", DEFAULT_DIR);

        assertThrows(QuotaExceededException.class,
                () -> service.checkAccountQuota("compta", "batch", DEFAULT_DIR));
        // un autre type retombe sur la règle générique
        service.checkAccountQuota("compta", "api", AD);
    }

    @Test
    void theFinestRuleWinsEvenWhenItIsLooser() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, null, null, 1));
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 5));
        addAccount("batch", DEFAULT_DIR);
        addAccount("batch", DEFAULT_DIR);

        service.checkAccountQuota("compta", "batch", DEFAULT_DIR);
    }

    @Test
    void theAccountTypeBeatsTheDirectoryWhenEachRuleNamesOnlyOne() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, null, DEFAULT_DIR, 10));
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 1));
        addAccount("batch", DEFAULT_DIR);

        assertThrows(QuotaExceededException.class,
                () -> service.checkAccountQuota("compta", "batch", DEFAULT_DIR));
    }

    @Test
    void anAccountWithoutDirectoryCountsInTheDefaultDirectory() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, null, DEFAULT_DIR, 1));
        addAccount("batch", null);

        assertThrows(QuotaExceededException.class, () -> service.checkAccountQuota("compta", "batch", null));
    }

    @Test
    void groupQuotasCountProfilesPerDirectory() {
        notifyOf(new QuotaRule(QuotaKind.GROUP, null, AD, 1));
        addProfile(AD);
        addProfile(DEFAULT_DIR);

        assertThrows(QuotaExceededException.class, () -> service.checkGroupQuota("compta", AD));
        service.checkGroupQuota("compta", DEFAULT_DIR);
    }

    @Test
    void ownerIsToldOnceWhenTheQuotaIsReachedAndWhenACreationIsRefused() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 1));
        addAccount("batch", DEFAULT_DIR);

        service.noteAccountCreated("compta", "batch", DEFAULT_DIR);
        service.noteAccountCreated("compta", "batch", DEFAULT_DIR);
        assertThrows(QuotaExceededException.class, () -> service.checkAccountQuota("compta", "batch", DEFAULT_DIR));
        assertThrows(QuotaExceededException.class, () -> service.checkAccountQuota("compta", "batch", DEFAULT_DIR));

        List<QuotaNotification> unread = service.getNotifications("compta", true);
        assertEquals(2, unread.size());
        assertTrue(unread.stream().anyMatch(n -> n.getEventType().equals("REACHED")));
        assertTrue(unread.stream().anyMatch(n -> n.getEventType().equals("REFUSED")));

        service.markRead("compta", unread.get(0).getId());
        assertEquals(1, service.getNotifications("compta", true).size());
    }

    @Test
    void noNotificationWhileTheQuotaIsNotReached() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 3));
        addAccount("batch", DEFAULT_DIR);

        service.noteAccountCreated("compta", "batch", DEFAULT_DIR);

        assertTrue(service.getNotifications("compta", false).isEmpty());
    }

    @Test
    void usageReportsConsumption() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 1));
        addAccount("batch", DEFAULT_DIR);

        List<QuotaUsage> usage = service.getUsage("compta");

        assertEquals(1, usage.size());
        assertEquals(1, usage.get(0).used());
        assertTrue(usage.get(0).reached());
    }

    @Test
    void ruleValidation() {
        assertThrows(NotFoundException.class, () -> service.setRule("ghost", new QuotaRule(QuotaKind.GROUP, null, null, 1)));
        assertThrows(InvalidAccountException.class,
                () -> service.setRule("compta", new QuotaRule(QuotaKind.ACCOUNT, "nope", null, 1)));
        assertThrows(InvalidAccountException.class,
                () -> service.setRule("compta", new QuotaRule(QuotaKind.ACCOUNT, "employee", null, 1)));
        assertThrows(InvalidAccountException.class,
                () -> service.setRule("compta", new QuotaRule(QuotaKind.GROUP, null, "ldap://unknown", 1)));
        assertThrows(InvalidAccountException.class, () -> new QuotaRule(QuotaKind.GROUP, "batch", null, 1));
        assertThrows(InvalidAccountException.class, () -> new QuotaRule(QuotaKind.GROUP, null, null, -1));
        assertThrows(NotFoundException.class,
                () -> service.deleteRule("compta", QuotaKind.GROUP, null, null));
    }

    @Test
    void settingARuleTwiceReplacesTheLimit() {
        notifyOf(new QuotaRule(QuotaKind.GROUP, null, null, 1));
        notifyOf(new QuotaRule(QuotaKind.GROUP, null, null, 4));

        assertEquals(1, store.rules.size());
        assertEquals(4, store.rules.get(0).max());
    }

    @Test
    void defaultsAreCopiedToNewProducts() {
        service.setDefault(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 5));
        service.setDefault(new QuotaRule(QuotaKind.GROUP, null, null, 3));

        service.applyDefaults("compta");

        assertEquals(2, service.getUsage("compta").size());
        service.deleteDefault(QuotaKind.GROUP, null, null);
        assertEquals(1, service.getDefaults().size());
        assertThrows(NotFoundException.class, () -> service.deleteDefault(QuotaKind.GROUP, null, null));
    }

    @Test
    void anIncreaseRequestIsApprovedByAnAdministrator() {
        notifyOf(new QuotaRule(QuotaKind.ACCOUNT, "batch", null, 2));

        QuotaRequest request = service.requestIncrease("compta", QuotaKind.ACCOUNT, "batch", null, 10, "nouveau lot", "bob");
        assertEquals(QuotaStatus.PENDING, request.getStatus());
        assertEquals(2, request.getCurrentMax());
        assertThrows(AccountConflictException.class,
                () -> service.requestIncrease("compta", QuotaKind.ACCOUNT, "batch", null, 12, null, "bob"));

        QuotaRequest approved = service.approve(request.getId(), 8, "ok pour 8", "alice");

        assertEquals(QuotaStatus.APPROVED, approved.getStatus());
        assertEquals(8, approved.getApprovedMax());
        assertEquals("alice", approved.getDecidedBy());
        assertNotNull(approved.getDecidedAt());
        assertEquals(8, service.getUsage("compta").get(0).rule().max());
        assertTrue(service.getNotifications("compta", true).stream().anyMatch(n -> n.getEventType().equals("INCREASED")));
        assertThrows(AccountConflictException.class, () -> service.approve(request.getId(), null, null, "alice"));
    }

    @Test
    void anIncreaseRequestCanBeRejected() {
        notifyOf(new QuotaRule(QuotaKind.GROUP, null, null, 2));
        QuotaRequest request = service.requestIncrease("compta", QuotaKind.GROUP, null, null, 3, null, "bob");

        QuotaRequest rejected = service.reject(request.getId(), "trop", "alice");

        assertEquals(QuotaStatus.REJECTED, rejected.getStatus());
        assertEquals(2, service.getUsage("compta").get(0).rule().max());
        assertTrue(service.getRequests("compta", QuotaStatus.PENDING).isEmpty());
        assertEquals(1, service.getRequests(null, QuotaStatus.REJECTED).size());
        assertTrue(service.getNotifications("compta", true).stream().anyMatch(n -> n.getEventType().equals("REJECTED")));
    }

    @Test
    void anIncreaseRequestNeedsAnExistingQuotaAndAHigherLimit() {
        notifyOf(new QuotaRule(QuotaKind.GROUP, null, null, 2));

        assertThrows(InvalidAccountException.class,
                () -> service.requestIncrease("compta", QuotaKind.ACCOUNT, null, null, 5, null, "bob"));
        assertThrows(InvalidAccountException.class,
                () -> service.requestIncrease("compta", QuotaKind.GROUP, null, null, 2, null, "bob"));
        assertThrows(NotFoundException.class, () -> service.getRequest(99L));
        assertFalse(store.requests.iterator().hasNext());
    }

    /** Persistance en mémoire du port, pour tester le service sans base. */
    private static final class InMemoryQuotas implements QuotaProvider {
        final List<QuotaRule> rules = new ArrayList<>();
        final List<QuotaRule> defaults = new ArrayList<>();
        final List<QuotaRequest> requests = new ArrayList<>();
        final List<QuotaNotification> notifications = new ArrayList<>();
        private final AtomicLong ids = new AtomicLong(1);

        @Override
        public List<QuotaRule> findRules(String product) {
            return "compta".equals(product) ? List.copyOf(rules) : List.of();
        }

        @Override
        public void saveRule(String product, QuotaRule rule) {
            put(rules, rule);
        }

        @Override
        public boolean deleteRule(String product, QuotaKind kind, String accountType, String directory) {
            return rules.removeIf(r -> r.sameScope(kind, accountType, directory));
        }

        @Override
        public List<QuotaRule> findDefaults() {
            return List.copyOf(defaults);
        }

        @Override
        public void saveDefault(QuotaRule rule) {
            put(defaults, rule);
        }

        @Override
        public boolean deleteDefault(QuotaKind kind, String accountType, String directory) {
            return defaults.removeIf(r -> r.sameScope(kind, accountType, directory));
        }

        private static void put(List<QuotaRule> list, QuotaRule rule) {
            list.removeIf(r -> r.sameScope(rule.kind(), rule.accountType(), rule.directory()));
            list.add(rule);
        }

        @Override
        public QuotaRequest saveRequest(QuotaRequest request) {
            if (request.getId() == null) {
                request.setId(ids.getAndIncrement());
                requests.add(request);
            }
            return request;
        }

        @Override
        public Optional<QuotaRequest> findRequest(Long id) {
            return requests.stream().filter(r -> r.getId().equals(id)).findFirst();
        }

        @Override
        public List<QuotaRequest> findRequests(String product, QuotaStatus status) {
            return requests.stream()
                    .filter(r -> product == null || product.equals(r.getProduct()))
                    .filter(r -> status == null || status == r.getStatus())
                    .toList();
        }

        @Override
        public QuotaNotification saveNotification(QuotaNotification notification) {
            if (notification.getId() == null) {
                notification.setId(ids.getAndIncrement());
                notifications.add(notification);
            }
            return notification;
        }

        @Override
        public Optional<QuotaNotification> findNotification(Long id) {
            return notifications.stream().filter(n -> n.getId().equals(id)).findFirst();
        }

        @Override
        public List<QuotaNotification> findNotifications(String product, boolean unreadOnly) {
            return notifications.stream()
                    .filter(n -> product == null || product.equals(n.getProduct()))
                    .filter(n -> !unreadOnly || n.getReadAt() == null)
                    .toList();
        }
    }
}
