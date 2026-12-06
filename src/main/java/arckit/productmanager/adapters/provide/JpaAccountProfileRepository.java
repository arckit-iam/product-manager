// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaAccountProfileRepository extends JpaRepository<AccountProfileEntity, Long> {

    List<AccountProfileEntity> findAllByAccountId(Long accountId);

    Optional<AccountProfileEntity> findByAccountIdAndProfileId(Long accountId, Long profileId);
}
