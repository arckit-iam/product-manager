// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import arckit.productmanager.domain.model.Criticality;

/** Criticité d'un profil ; {@code null} : retire le classement. */
public record CriticalityRequest(Criticality criticality) {
}
