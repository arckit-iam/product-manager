// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.service;

import java.time.LocalDate;
import java.util.List;

import arckit.productmanager.domain.model.AccountProfile;

/**
 * Droits des comptes applicatifs : le responsable d'un produit affecte à ses comptes les profils de son produit,
 * sans rôle ni activité. L'affectation est datée et ses ordres sont annulables.
 */
public interface AccountRightManager {

    List<AccountProfile> getRights(String accountIdentifier);

    /**
     * Affecte un profil du produit du compte.
     *
     * @param startDate début (absent : tout de suite) ; jamais avant le début du compte
     * @param endDate fin (absente : sans limite)
     */
    AccountProfile assign(String accountIdentifier, String profileName, LocalDate startDate, LocalDate endDate,
            String assignedBy);

    /** Retire le profil : annule l'ordre d'ajout s'il n'est pas parti, sinon ordonne le retrait du groupe. */
    void revoke(String accountIdentifier, String profileName);
}
