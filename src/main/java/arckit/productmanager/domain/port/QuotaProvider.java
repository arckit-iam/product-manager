// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.port;

import java.util.List;
import java.util.Optional;

import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaRule;
import arckit.productmanager.domain.model.QuotaStatus;

/** Persistance des quotas, de leurs valeurs par défaut, des demandes d'augmentation et des notifications. */
public interface QuotaProvider {

    /** Règles d'un produit ; vide si le produit n'existe pas. */
    List<QuotaRule> findRules(String product);

    /** Crée la règle ou en remplace la limite si ce périmètre existe déjà. */
    void saveRule(String product, QuotaRule rule);

    boolean deleteRule(String product, QuotaKind kind, String accountType, String directory);

    List<QuotaRule> findDefaults();

    void saveDefault(QuotaRule rule);

    boolean deleteDefault(QuotaKind kind, String accountType, String directory);

    QuotaRequest saveRequest(QuotaRequest request);

    Optional<QuotaRequest> findRequest(Long id);

    /** Demandes, de la plus récente à la plus ancienne ; filtres facultatifs. */
    List<QuotaRequest> findRequests(String product, QuotaStatus status);

    QuotaNotification saveNotification(QuotaNotification notification);

    Optional<QuotaNotification> findNotification(Long id);

    /** Notifications, de la plus récente à la plus ancienne ; filtre produit facultatif. */
    List<QuotaNotification> findNotifications(String product, boolean unreadOnly);
}
