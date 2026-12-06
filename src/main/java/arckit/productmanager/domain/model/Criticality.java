// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

/**
 * Criticité d'un profil au sein de son produit : plus le numéro est petit, plus le droit est sensible
 * ({@code C0} = le plus critique, comme TIER0 pour le périmètre d'administration).
 *
 * <p>Deux profils de même criticité sont équivalents ; un profil sans criticité n'est pas classé.</p>
 */
public enum Criticality {
    C0, C1, C2, C3;

    /** @return {@code true} si ce niveau est strictement plus critique que {@code other}. */
    public boolean isMoreCriticalThan(Criticality other) {
        return other != null && ordinal() < other.ordinal();
    }
}
