// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.port;

import java.util.List;
import java.util.Optional;

import arckit.productmanager.domain.model.AccountProfile;

public interface AccountProfileProvider {

    AccountProfile save(AccountProfile assignment);

    List<AccountProfile> findByAccount(String accountIdentifier);

    Optional<AccountProfile> find(String accountIdentifier, String profileName);

    void delete(String accountIdentifier, String profileName);
}
