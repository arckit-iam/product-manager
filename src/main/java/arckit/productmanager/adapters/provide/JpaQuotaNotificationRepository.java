// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaQuotaNotificationRepository extends JpaRepository<QuotaNotificationEntity, Long> {
}