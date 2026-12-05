// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.port;

import java.util.List;

import arckit.productmanager.domain.model.Profile;

public interface ProfileProvider {
    Profile save(Profile profile,Long productId);
    Profile save(Profile profile,String productName);
    Profile getProfileByNameAndProduct(String profileName, String productName);
    List<Profile> getProfilesByProduct(String productName);
    void deleteProfile(String productName, String profileName);
}
