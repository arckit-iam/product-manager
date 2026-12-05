// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import java.time.OffsetDateTime;

import lombok.Data;

/**
 * Information destinée au responsable du produit. {@code eventType} : {@code REACHED} (le quota vient d'être atteint),
 * {@code REFUSED} (une création a été refusée), {@code INCREASED} ou {@code REJECTED} (décision sur une demande).
 */
@Data
public class QuotaNotification {
    Long id;
    String product;
    String eventType;
    QuotaKind kind;
    String accountType;
    String directory;
    Integer max;
    OffsetDateTime createdAt;
    OffsetDateTime readAt;
}
