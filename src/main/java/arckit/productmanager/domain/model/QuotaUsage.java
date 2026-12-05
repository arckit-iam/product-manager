// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.model;

/** Une règle de quota et sa consommation actuelle. */
public record QuotaUsage(QuotaRule rule, long used) {

    public boolean reached() {
        return used >= rule.max();
    }
}
