// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.tenancy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.hibernate.cfg.AvailableSettings;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import arckit.productmanager.adapters.provide.AccountEntity;
import arckit.productmanager.adapters.provide.PermissionEntity;
import arckit.productmanager.adapters.provide.PermissionTypeEntity;
import arckit.productmanager.adapters.provide.ProductEntity;
import arckit.productmanager.adapters.provide.ProfileEntity;
import arckit.productmanager.adapters.provide.QuotaDefaultEntity;
import arckit.productmanager.adapters.provide.QuotaEntity;
import arckit.productmanager.adapters.provide.QuotaNotificationEntity;
import arckit.productmanager.adapters.provide.QuotaRequestEntity;
import arckit.productmanager.adapters.provide.RessourceEntity;
import arckit.productmanager.adapters.provide.RessourceTypeEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/**
 * Isolation réelle avec Hibernate : le discriminant {@code @TenantId} et la résolution de l'entreprise courante
 * empêchent de lire, de retrouver par identifiant ou de modifier les données d'une autre entreprise.
 */
class TenantIsolationTest {

    private static LocalContainerEntityManagerFactoryBean factoryBean;
    private static EntityManagerFactory emf;

    @BeforeAll
    static void startHibernate() {
        factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(new DriverManagerDataSource("jdbc:h2:mem:tenant-isolation;DB_CLOSE_DELAY=-1", "sa", ""));
        factoryBean.setManagedTypes(PersistenceManagedTypes.of(AccountEntity.class.getName(),
                PermissionEntity.class.getName(), PermissionTypeEntity.class.getName(), ProductEntity.class.getName(),
                ProfileEntity.class.getName(), QuotaDefaultEntity.class.getName(), QuotaEntity.class.getName(),
                QuotaNotificationEntity.class.getName(), QuotaRequestEntity.class.getName(),
                RessourceEntity.class.getName(), RessourceTypeEntity.class.getName()));
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factoryBean.getJpaPropertyMap().put(AvailableSettings.HBM2DDL_AUTO, "create-drop");
        factoryBean.getJpaPropertyMap().put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER,
                new CompanyIdentifierResolver());
        factoryBean.afterPropertiesSet();
        emf = factoryBean.getObject();
    }

    @AfterAll
    static void stopHibernate() {
        factoryBean.destroy();
    }

    private static Long createProductAs(String company, String name) {
        return CompanyContext.callAs(company, () -> {
            EntityManager em = emf.createEntityManager();
            try {
                em.getTransaction().begin();
                ProductEntity entity = new ProductEntity();
                entity.setName(name);
                entity.setDescription("Produit " + company);
                em.persist(entity);
                em.getTransaction().commit();
                return entity.getId();
            } finally {
                em.close();
            }
        });
    }

    private static ProductEntity findAs(String company, Long id) {
        return CompanyContext.callAs(company, () -> {
            EntityManager em = emf.createEntityManager();
            try {
                return em.find(ProductEntity.class, id);
            } finally {
                em.close();
            }
        });
    }

    private static List<ProductEntity> listAs(String company) {
        return CompanyContext.callAs(company, () -> {
            EntityManager em = emf.createEntityManager();
            try {
                return em.createQuery("select p from ProductEntity p order by p.name", ProductEntity.class)
                        .getResultList();
            } finally {
                em.close();
            }
        });
    }

    @Test
    void rowsAreStampedWithTheCompanyOfTheSession() {
        Long id = createProductAs("acme", "crm");

        ProductEntity found = findAs("acme", id);

        assertNotNull(found);
        assertEquals("acme", found.getCompany());
    }

    @Test
    void anotherCompanyCannotFindByIdentifierNorList() {
        Long id = createProductAs("acme", "erp");
        createProductAs("globex", "erp");

        assertNull(findAs("globex", id));
        assertNull(findAs("default", id));
        assertEquals(List.of("acme"), listAs("acme").stream().filter(p -> "erp".equals(p.getName()))
                .map(ProductEntity::getCompany).toList());
        assertEquals(List.of("globex"), listAs("globex").stream().filter(p -> "erp".equals(p.getName()))
                .map(ProductEntity::getCompany).toList());
    }

    @Test
    void anotherCompanyCannotUpdateNorDelete() {
        Long id = createProductAs("acme", "wiki");

        int updated = CompanyContext.callAs("globex", () -> {
            EntityManager em = emf.createEntityManager();
            try {
                em.getTransaction().begin();
                int n = em.createQuery("update ProductEntity p set p.description = 'pirate' where p.name = 'wiki'")
                        .executeUpdate();
                int d = em.createQuery("delete from ProductEntity p where p.name = 'wiki'").executeUpdate();
                em.getTransaction().commit();
                return n + d;
            } finally {
                em.close();
            }
        });

        assertEquals(0, updated);
        assertEquals("Produit acme", findAs("acme", id).getDescription());
    }

    @Test
    void withoutContextTheDeploymentCompanyIsDefault() {
        Long id = CompanyContext.callAs(null, () -> createProductAs(null, "intranet"));

        assertEquals("default", findAs("default", id).getCompany());
        assertNull(findAs("acme", id));
    }
}
