// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaQuotaRepository extends JpaRepository<QuotaEntity, Long> {
    List<QuotaEntity> findAllByProductId(Long productId);
}