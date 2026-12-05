// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2
package arckit.productmanager.adapters.expose;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import arckit.productmanager.domain.exception.NotFoundException;

/**
 * Périmètre de produits de l'appelant, déduit du jeton.
 *
 * <ul>
 *   <li>{@code ARC_ADMIN} et {@code ARC_PUBLISHER} lisent et écrivent sur tous les produits ;</li>
 *   <li>{@code ARC_READER} lit tous les produits ;</li>
 *   <li>{@code ARC_OWNER} lit et écrit uniquement les produits de la claim {@code products}
 *       (comparaison sans casse).</li>
 * </ul>
 *
 * <p>Un produit hors du périmètre de lecture est présenté comme inexistant (404) ; un produit visible mais
 * hors du périmètre d'écriture est refusé (403).</p>
 *
 * @param readAll  lit tous les produits
 * @param writeAll écrit sur tous les produits et peut créer ou supprimer un produit
 * @param products produits du périmètre propre, en minuscules
 */
record CallerPerimeter(boolean readAll, boolean writeAll, Set<String> products) {

    private static final String ADMIN = "ROLE_ARC_ADMIN";
    private static final String PUBLISHER = "ROLE_ARC_PUBLISHER";
    private static final String READER = "ROLE_ARC_READER";
    private static final String OWNER = "ROLE_ARC_OWNER";

    /** Périmètre de l'appelant courant ; vide si personne n'est authentifié. */
    static CallerPerimeter current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return new CallerPerimeter(false, false, Set.of());
        }
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        boolean writeAll = roles.contains(ADMIN) || roles.contains(PUBLISHER);
        boolean readAll = writeAll || roles.contains(READER);
        Set<String> owned = Set.of();
        if (roles.contains(OWNER) && authentication.getPrincipal() instanceof Jwt jwt) {
            owned = normalize(jwt.getClaimAsStringList("products"));
        }
        return new CallerPerimeter(readAll, writeAll, owned);
    }

    boolean canRead(String product) {
        return readAll || owns(product);
    }

    boolean canWrite(String product) {
        return writeAll || owns(product);
    }

    /** @throws NotFoundException si le produit est hors du périmètre de lecture */
    void requireRead(String product) {
        if (!canRead(product)) {
            throw new NotFoundException("The product does not exist: " + product);
        }
    }

    /**
     * @throws NotFoundException     si le produit est hors du périmètre de lecture
     * @throws AccessDeniedException si le produit est visible mais hors du périmètre d'écriture
     */
    void requireWrite(String product) {
        if (canWrite(product)) {
            return;
        }
        requireRead(product);
        throw new AccessDeniedException("Writing on the product is not allowed: " + product);
    }

    /** Création et suppression de produit, corrélation globale : réservées aux écritures sur tout le catalogue. */
    void requireWriteAll() {
        if (!writeAll) {
            throw new AccessDeniedException("This operation is reserved to catalog-wide writers");
        }
    }

    /** Fixer les quotas et décider des demandes d'augmentation : réservé à {@code ARC_ADMIN}. */
    static void requireAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> ADMIN.equals(a.getAuthority()));
        if (!admin) {
            throw new AccessDeniedException("This operation is reserved to administrators");
        }
    }

    /** Garde les éléments dont le produit est lisible. */
    <T> List<T> filterReadable(Collection<T> items, java.util.function.Function<T, String> productOf) {
        return items.stream().filter(item -> canRead(productOf.apply(item))).toList();
    }

    private boolean owns(String product) {
        return product != null && products.contains(product.toLowerCase(Locale.ROOT));
    }

    private static Set<String> normalize(List<String> products) {
        if (products == null) {
            return Set.of();
        }
        return products.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(p -> p.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
