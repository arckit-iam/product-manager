// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.time.LocalDate;

public record AssignRightRequest(String profile, LocalDate startDate, LocalDate endDate) {
}
