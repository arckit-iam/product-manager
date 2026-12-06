// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.service;

import java.time.LocalDate;
import java.util.List;

import arckit.productmanager.domain.exception.UniqueProductNameConstraintViolationException;
import arckit.productmanager.domain.model.Criticality;
import arckit.productmanager.domain.model.Product;
import arckit.productmanager.domain.model.Profile;
import arckit.productmanager.domain.model.Ressource;

public interface ProfileApplicaManager {
    List<Product> getAllProducts();
    Product getProduct(Long id);
    Product getProduct(String productName);
    Product createProduct(Product product) throws UniqueProductNameConstraintViolationException;
    void deleteProduct(Long id);
    void deleteProduct(String productName);
    Product updateProduct(Long id, Product domain);
    Product updateProduct(String productName, Product domain);
    Product addResourceToProduct(String productName, Ressource resource);
    Product addProfileToProduct(String productName, Profile profile);

    /**
     * Rattache à un produit un groupe qui existe déjà dans l'annuaire : le profil est enregistré sans ordre de création.
     * Idempotent si le groupe est déjà adopté par ce produit ; refusé si un profil de même nom existe déjà. Le quota de
     * groupes du produit s'applique.
     */
    Product adoptProfile(String productName, Profile profile);

    /** Supprime un profil : annule ses ordres en attente et, s'il existe déjà, ordonne sa suppression. */
    Product deleteProfileToProduct(String productName, String profileName);

    /** Change les dates de début et de fin d'un profil, en remplaçant ses ordres en attente. */
    Product updateProfileDates(String productName, String profileName, LocalDate startDate, LocalDate endDate);

    /**
     * Classe un profil par criticité au sein de son produit ({@code null} retire le classement). N'émet aucun ordre :
     * c'est une information de gouvernance, valable aussi pour un profil adopté.
     */
    Product updateProfileCriticality(String productName, String profileName, Criticality criticality);

    /**
     * Annule ce qui est encore à venir pour un profil : sa création (le profil est alors supprimé) ou,
     * s'il existe déjà, sa suppression planifiée.
     */
    Product cancelProfilePending(String productName, String profileName);
}