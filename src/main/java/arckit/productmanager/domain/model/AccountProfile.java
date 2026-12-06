// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import lombok.Data;

/**
 * Profil d'un produit affecté à l'un de ses comptes applicatifs. {@code orderId} est l'ordre d'ajout au groupe,
 * {@code endOrderId} l'ordre de retrait planifié à la date de fin ; l'un et l'autre restent annulables.
 */
@Data
public class AccountProfile {
    String account;
    String product;
    String profile;
    LocalDate startDate;
    LocalDate endDate;
    UUID orderId;
    UUID endOrderId;
    String assignedBy;
    OffsetDateTime createdAt;
}
