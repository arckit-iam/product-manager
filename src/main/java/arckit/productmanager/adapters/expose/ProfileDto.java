// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.time.LocalDate;
import java.util.UUID;

import arckit.productmanager.domain.model.Criticality;
import lombok.Data;

@Data
public class ProfileDto {
    String name;
    String description;
    String scope;
    String directory;
    /** Lecture seule : groupe existant rattaché au produit (non créé par ARC). */
    boolean adopted;
    /** Criticité au sein du produit : C0 (la plus critique) à C3 ; absente : non classé. */
    Criticality criticality;
    LocalDate startDate;
    LocalDate endDate;
    UUID orderId;
    UUID endOrderId;
}
