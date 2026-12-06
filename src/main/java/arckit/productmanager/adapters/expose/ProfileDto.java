// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.time.LocalDate;
import java.util.UUID;

import lombok.Data;

@Data
public class ProfileDto {
    String name;
    String description;
    String scope;
    String directory;
    /** Lecture seule : groupe existant rattaché au produit (non créé par ARC). */
    boolean adopted;
    LocalDate startDate;
    LocalDate endDate;
    UUID orderId;
    UUID endOrderId;
}
