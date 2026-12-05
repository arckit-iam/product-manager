// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import lombok.Data;

@Data
public class Permission {

    TypePermission type;
    Profile profile;

}
