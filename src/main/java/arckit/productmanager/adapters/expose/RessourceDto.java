// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import arckit.productmanager.adapters.provide.ProductEntity;
import arckit.productmanager.adapters.provide.RessourceTypeEntity;

public class RessourceDto {
    String name;
    RessourceTypeEntity typeRessource;
    ProductEntity product;

    public enum Criticite {
        LOW,
        MEDIUM,
        HIGH
    }
}
