// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Profil du produit affecté à un compte applicatif, avec ses dates et les ordres (annulables) qui les portent. */
public record AccountRightDto(String account, String product, String profile, LocalDate startDate,
        LocalDate endDate, UUID orderId, UUID endOrderId, String assignedBy, OffsetDateTime createdAt) {
}
