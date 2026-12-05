// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

import arckit.productmanager.domain.exception.InvalidAccountException;

/**
 * Règle de quota d'un produit : au plus {@code max} comptes (ou groupes) dans son périmètre. Un critère absent
 * ({@code null}) élargit le périmètre : sans type de compte la règle vaut pour tous les types, sans annuaire pour tous
 * les annuaires. Un quota de groupes ne porte pas de type de compte.
 */
public record QuotaRule(QuotaKind kind, String accountType, String directory, int max) {

    public QuotaRule {
        if (kind == null) {
            throw new InvalidAccountException("A quota needs a kind (ACCOUNT or GROUP)");
        }
        accountType = blankToNull(accountType);
        directory = blankToNull(directory);
        if (kind == QuotaKind.GROUP && accountType != null) {
            throw new InvalidAccountException("A group quota cannot target an account type");
        }
        if (max < 0) {
            throw new InvalidAccountException("A quota cannot be negative");
        }
    }

    /** La règle s'applique-t-elle à cette création ? */
    public boolean matches(QuotaKind kind, String accountType, String directory) {
        return this.kind == kind
                && (this.accountType == null || this.accountType.equalsIgnoreCase(accountType))
                && (this.directory == null || this.directory.equals(directory));
    }

    /** Même périmètre (mêmes critères), quelle que soit la limite. */
    public boolean sameScope(QuotaKind kind, String accountType, String directory) {
        return this.kind == kind
                && equalsIgnoreCase(this.accountType, blankToNull(accountType))
                && java.util.Objects.equals(this.directory, blankToNull(directory));
    }

    /**
     * Finesse du périmètre : plus elle est élevée, plus la règle est précise. Le type de compte pèse plus que
     * l'annuaire, ce qui départage deux règles qui ne précisent chacune qu'un critère.
     */
    public int specificity() {
        return (accountType != null ? 2 : 0) + (directory != null ? 1 : 0);
    }

    public QuotaRule withMax(int newMax) {
        return new QuotaRule(kind, accountType, directory, newMax);
    }

    private static boolean equalsIgnoreCase(String a, String b) {
        return a == null ? b == null : a.equalsIgnoreCase(b);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
