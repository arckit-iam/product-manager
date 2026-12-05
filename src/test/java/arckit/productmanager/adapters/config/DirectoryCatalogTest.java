// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import arckit.productmanager.domain.model.AccountKind;
import arckit.productmanager.domain.model.AccountType;
import arckit.productmanager.domain.model.DirectoryType;

class DirectoryCatalogTest {

    private static DirectoryProperties.Target target(String id, String label, DirectoryType type) {
        DirectoryProperties.Target t = new DirectoryProperties.Target();
        t.setId(id);
        t.setLabel(label);
        t.setType(type);
        return t;
    }

    @Test
    void defaultsToPublisherTargetWhenNothingConfigured() {
        ConfiguredDirectoryCatalog catalog = new ConfiguredDirectoryCatalog(new DirectoryProperties(), "ldap://LDAP01");

        assertEquals(1, catalog.findAll().size());
        assertEquals("ldap://LDAP01", catalog.defaultDirectory().id());
        assertEquals(DirectoryType.LDAP, catalog.defaultDirectory().type());
    }

    @Test
    void publisherTargetStaysDefaultAndTypeIsInferred() {
        DirectoryProperties props = new DirectoryProperties();
        props.setTargets(List.of(target("ad://AD01", "Active Directory", null), target("scim://HR", null, null)));
        ConfiguredDirectoryCatalog catalog = new ConfiguredDirectoryCatalog(props, "ldap://LDAP01");

        assertEquals("ldap://LDAP01", catalog.defaultDirectory().id());assertEquals(3, catalog.findAll().size());
        assertEquals(DirectoryType.AD, catalog.findById("ad://AD01").orElseThrow().type());
        assertEquals(DirectoryType.SCIM, catalog.findById("scim://HR").orElseThrow().type());
        assertTrue(catalog.findById("ldap://X").isEmpty());
    }

    @Test
    void rejectsDuplicates() {
        DirectoryProperties props = new DirectoryProperties();
        props.setTargets(List.of(target("ad://AD01", null, null), target("ad://AD01", null, null)));

        assertThrows(IllegalArgumentException.class, () -> new ConfiguredDirectoryCatalog(props, "ldap://LDAP01"));
    }

    @Test
    void accountTypeMustReferenceKnownDirectory() {
        ConfiguredDirectoryCatalog directories = new ConfiguredDirectoryCatalog(new DirectoryProperties(), "ldap://LDAP01");
        AccountTypeProperties props = new AccountTypeProperties();
        AccountTypeProperties.Type type = new AccountTypeProperties.Type();
        type.setName("svc");
        type.setKind(AccountKind.NON_USER);
        type.setPattern("svc-.*");
        type.setDirectory("ad://NOPE");
        props.setTypes(List.of(type));

        assertThrows(IllegalArgumentException.class, () -> new ConfiguredAccountTypeCatalog(props, directories));
    }

    @Test
    void accountTypeCarriesDirectory() {
        AccountType t = new AccountType("svc", AccountKind.NON_USER, Pattern.compile("svc-.*"), List.of(), "ad://AD01");

        assertEquals("ad://AD01", t.directory());
    }
}
