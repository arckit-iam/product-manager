// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import java.time.LocalDate;
import java.util.UUID;

import lombok.Data;

@Data
public class Profile {
    String product;
    String name;
    String description;
    String scope;
    /** Annuaire cible du profil (id du catalogue) ; son entitlement y est cree. */
    String directory;
    /** Premier jour de validité ; {@code null} : le profil est créé tout de suite. */
    LocalDate startDate;
    /** Dernier jour de validité inclus ; {@code null} : sans fin. */
    LocalDate endDate;
    /** Ordre de création. */
    UUID orderId;
    /** Ordre de suppression planifiée à la fin de validité. */
    UUID endOrderId;
    /** {@code true} : groupe déjà présent dans l'annuaire, rattaché au produit sans ordre de création. */
    boolean adopted;
    /** Criticité au sein du produit (C0 = la plus élevée) ; {@code null} : non classé. */
    Criticality criticality;
}
