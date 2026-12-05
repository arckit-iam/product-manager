// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.service;

import java.util.List;

import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;
import arckit.productmanager.domain.model.QuotaUsage;

/**
 * Quotas des produits. Pour une création, la règle la plus fine parmi celles qui s'appliquent décide ; sans règle, il
 * n'y a pas de limite. Quand le quota est atteint, la création est refusée à tous (y compris aux administrateurs) :
 * seul un administrateur peut relever le quota, directement ou en validant une demande du responsable du produit.
 */
public interface QuotaManager {

    /** Règles d'un produit avec leur consommation. */
    List<QuotaUsage> getUsage(String product);

    QuotaUsage setRule(String product, QuotaRule rule);

    void deleteRule(String product, QuotaKind kind, String accountType, String directory);

    List<QuotaRule> getDefaults();

    QuotaRule setDefault(QuotaRule rule);

    void deleteDefault(QuotaKind kind, String accountType, String directory);

    /** Copie les valeurs par défaut dans les quotas d'un produit tout juste créé. */
    void applyDefaults(String product);

    /** Lève {@code QuotaExceededException} si la création d'un compte dépasse le quota qui s'y applique. */
    void checkAccountQuota(String product, String accountType, String directory);

    /** Lève {@code QuotaExceededException} si la création d'un groupe dépasse le quota qui s'y applique. */
    void checkGroupQuota(String product, String directory);

    /** À appeler après une création : informe le responsable si le quota vient d'être atteint. */
    void noteAccountCreated(String product, String accountType, String directory);

    void noteGroupCreated(String product, String directory);

    QuotaRequest requestIncrease(String product, QuotaKind kind, String accountType, String directory,
            int requestedMax, String reason, String requestedBy);

    QuotaRequest approve(Long requestId, Integer approvedMax, String comment, String decidedBy);

    QuotaRequest reject(Long requestId, String comment, String decidedBy);

    QuotaRequest getRequest(Long requestId);

    List<QuotaRequest> getRequests(String product, QuotaStatus status);

    List<QuotaNotification> getNotifications(String product, boolean unreadOnly);

    QuotaNotification markRead(String product, Long notificationId);
}
