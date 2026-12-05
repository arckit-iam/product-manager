// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import java.time.OffsetDateTime;

import lombok.Data;

/** Demande, par le responsable d'un produit, d'augmenter un quota ; l'administrateur la valide ou la rejette. */
@Data
public class QuotaRequest {
    Long id;
    String product;
    QuotaKind kind;
    String accountType;
    String directory;
    Integer currentMax;
    int requestedMax;
    Integer approvedMax;
    String reason;
    QuotaStatus status = QuotaStatus.PENDING;
    String requestedBy;
    String decidedBy;
    String decisionComment;
    OffsetDateTime createdAt;
    OffsetDateTime decidedAt;
}
