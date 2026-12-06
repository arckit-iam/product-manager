// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.publish;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;

import arckit.productmanager.adapters.tenancy.CompanyContext;
import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.ProvisioningOrder;

class OrderRequestDtoRoutingTest {

    private static final OffsetDateTime AT = OffsetDateTime.parse("2026-07-01T00:00:00Z");

    private static Account account() {
        Account account = new Account();
        account.setIdentifier("svc-compta-batch");
        account.setType("service-account");
        account.setProduct("compta");
        return account;
    }

    @Test
    void aCreationCarriesTheTenantAndTheProductForTheVault() {
        ProvisioningOrder order = ProvisioningOrder.forAccount(ProvisioningOrder.Action.CREATE, account(), AT, "c");

        OrderRequestDto dto = CompanyContext.callAs("acme", () -> OrderRequestDto.from(order, "ad://DC01", "pm"));

        assertEquals("acme", dto.getAttributes().get("arc.tenant"));
        assertEquals("compta", dto.getAttributes().get("arc.product"));
    }

    @Test
    void aDeletionCarriesNoRouting() {
        ProvisioningOrder order = ProvisioningOrder.forAccount(ProvisioningOrder.Action.DELETE, account(), AT, "c");

        OrderRequestDto dto = OrderRequestDto.from(order, "ad://DC01", "pm");

        assertFalse(dto.getAttributes().containsKey("arc.tenant"));
        assertFalse(dto.getAttributes().containsKey("arc.product"));
    }
}
