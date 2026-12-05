// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.time.OffsetDateTime;

import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaUsage;

/** Représentations JSON des quotas. */
public final class QuotaDtos {

    private QuotaDtos() {
    }

    /** Règle de quota en entrée ; {@code accountType} et {@code directory} absents élargissent le périmètre. */
    public record QuotaRuleRequest(QuotaKind kind, String accountType, String directory, Integer max) {
        QuotaRule toRule() {
            return new QuotaRule(kind, accountType, directory,
                    max == null ? -1 : max);
        }
    }

    public record QuotaRuleDto(QuotaKind kind, String accountType, String directory, int max) {
        static QuotaRuleDto of(QuotaRule rule) {
            return new QuotaRuleDto(rule.kind(), rule.accountType(), rule.directory(), rule.max());
        }
    }

    /** Règle et consommation courante ; {@code reached} indique qu'aucune création n'est plus possible. */
    public record QuotaUsageDto(QuotaKind kind, String accountType, String directory, int max, long used,
            boolean reached) {
        static QuotaUsageDto of(QuotaUsage usage) {
            QuotaRule rule = usage.rule();
            return new QuotaUsageDto(rule.kind(), rule.accountType(), rule.directory(), rule.max(), usage.used(),
                    usage.reached());
        }
    }

    public record QuotaIncreaseRequest(QuotaKind kind, String accountType, String directory, Integer requestedMax,
            String reason) {
    }

    public record QuotaDecisionRequest(Integer max, String comment) {
    }

    public record QuotaRequestDto(Long id, String product, QuotaKind kind, String accountType, String directory,
            Integer currentMax, int requestedMax, Integer approvedMax, String reason, String status,
            String requestedBy, String decidedBy, String decisionComment, OffsetDateTime createdAt,
            OffsetDateTime decidedAt) {
        static QuotaRequestDto of(QuotaRequest r) {
            return new QuotaRequestDto(r.getId(), r.getProduct(), r.getKind(), r.getAccountType(), r.getDirectory(),
                    r.getCurrentMax(), r.getRequestedMax(), r.getApprovedMax(), r.getReason(),
                    r.getStatus().name(), r.getRequestedBy(), r.getDecidedBy(), r.getDecisionComment(),
                    r.getCreatedAt(), r.getDecidedAt());
        }
    }

    public record QuotaNotificationDto(Long id, String product, String eventType, QuotaKind kind, String accountType,
            String directory, Integer max, OffsetDateTime createdAt, OffsetDateTime readAt) {
        static QuotaNotificationDto of(QuotaNotification n) {
            return new QuotaNotificationDto(n.getId(), n.getProduct(), n.getEventType(), n.getKind(),
                    n.getAccountType(), n.getDirectory(), n.getMax(), n.getCreatedAt(), n.getReadAt());
        }
    }
}
