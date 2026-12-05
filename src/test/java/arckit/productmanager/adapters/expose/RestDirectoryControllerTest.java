// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import arckit.productmanager.domain.model.Directory;
import arckit.productmanager.domain.model.DirectoryType;
import arckit.productmanager.domain.port.DirectoryCatalog;

class RestDirectoryControllerTest {

    @Test
    void listsTheDirectoriesAndFlagsThePrimaryOne() {
        Directory ad = new Directory("ad://DC01", "Active Directory", DirectoryType.AD);
        Directory ldap = new Directory("ldap://L1", null, null);
        DirectoryCatalog catalog = new DirectoryCatalog() {
            @Override
            public List<Directory> findAll() {
                return List.of(ad, ldap);
            }

            @Override
            public Directory defaultDirectory() {
                return ad;
            }
        };

        List<DirectoryDto> directories = new RestDirectoryController(catalog).getDirectories();

        assertEquals(2, directories.size());
        assertEquals("ad://DC01", directories.get(0).id());
        assertEquals("Active Directory", directories.get(0).label());
        assertEquals("AD", directories.get(0).type());
        assertTrue(directories.get(0).primary());
        assertEquals("ldap://L1", directories.get(1).label());
        assertEquals("LDAP", directories.get(1).type());
        assertFalse(directories.get(1).primary());
    }
}
