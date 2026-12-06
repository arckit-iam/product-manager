// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import arckit.productmanager.domain.exception.AccountConflictException;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountProfile;
import arckit.productmanager.domain.model.Profile;
import arckit.productmanager.domain.model.ProvisioningOrder;
import arckit.productmanager.domain.port.AccountProfileProvider;
import arckit.productmanager.domain.port.AccountProvider;
import arckit.productmanager.domain.port.OrderPublisher;
import arckit.productmanager.domain.port.ProfileProvider;
import arckit.productmanager.domain.service.OrderSchedule;

class HexaAccountRightServiceTest {

    private AccountProvider accounts;
    private ProfileProvider profiles;
    private AccountProfileProvider assignments;
    private OrderPublisher publisher;
    private HexaAccountRightService service;
    private Account account;

    private final OrderSchedule schedule = new OrderSchedule(
            Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        accounts = mock(AccountProvider.class);
        profiles = mock(ProfileProvider.class);
        assignments = mock(AccountProfileProvider.class);
        publisher = mock(OrderPublisher.class);
        service = new HexaAccountRightService(accounts, profiles, assignments, publisher, schedule);

        account = new Account();
        account.setIdentifier("svc-compta-batch");
        account.setType("service-account");
        account.setProduct("compta");
        when(accounts.findByIdentifier("svc-compta-batch")).thenReturn(Optional.of(account));
        Profile reader = new Profile();
        reader.setName("compta-lecture");
        when(profiles.getProfilesByProduct("compta")).thenReturn(List.of(reader));
        when(assignments.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void assignsAProfileOfTheProductWithAnAddOrder() {
        AccountProfile assignment = service.assign("svc-compta-batch", "compta-lecture", null, null, "carol");

        ArgumentCaptor<ProvisioningOrder> order = ArgumentCaptor.forClass(ProvisioningOrder.class);
        verify(publisher).submit(order.capture());
        assertEquals(ProvisioningOrder.Target.ASSIGNMENT, order.getValue().target());
        assertEquals(ProvisioningOrder.Action.CREATE, order.getValue().action());
        assertEquals("compta-lecture", order.getValue().profile().getName());
        assertEquals(order.getValue().id(), assignment.getOrderId());
        assertEquals("carol", assignment.getAssignedBy());
    }

    @Test
    void anEndDateSchedulesACancellableRemovalOrder() {
        AccountProfile assignment = service.assign("svc-compta-batch", "compta-lecture", null,
                LocalDate.of(2026, 12, 31), "carol");

        verify(publisher, org.mockito.Mockito.times(2)).submit(any(ProvisioningOrder.class));
        assertNotNull(assignment.getEndOrderId());
    }

    @Test
    void refusesAProfileOfAnotherProductAnAlreadyAssignedOneAndBadDates() {
        assertThrows(NotFoundException.class, () -> service.assign("svc-compta-batch", "paie-ecriture", null, null, "c"));
        assertThrows(InvalidAccountException.class,
                () -> service.assign("svc-compta-batch", "compta-lecture", LocalDate.of(2026, 7, 1),
                        LocalDate.of(2026, 6, 20), "c"));
        assertThrows(InvalidAccountException.class,
                () -> service.assign("svc-compta-batch", "compta-lecture", null, LocalDate.of(2026, 1, 1), "c"));
        when(assignments.find("svc-compta-batch", "compta-lecture")).thenReturn(Optional.of(new AccountProfile()));
        assertThrows(AccountConflictException.class,
                () -> service.assign("svc-compta-batch", "compta-lecture", null, null, "c"));
        verify(publisher, never()).submit(any(ProvisioningOrder.class));
    }

    @Test
    void anAccountWithoutProductCannotReceiveRights() {
        account.setProduct(null);

        assertThrows(InvalidAccountException.class,
                () -> service.assign("svc-compta-batch", "compta-lecture", null, null, "c"));
    }

    @Test
    void revokingAStartedAssignmentOrdersTheRemovalAndAPendingOneCancelsItsOrder() {
        AccountProfile started = new AccountProfile();
        started.setProduct("compta");
        started.setProfile("compta-lecture");
        started.setOrderId(java.util.UUID.randomUUID());
        started.setEndOrderId(java.util.UUID.randomUUID());
        when(assignments.find("svc-compta-batch", "compta-lecture")).thenReturn(Optional.of(started));

        service.revoke("svc-compta-batch", "compta-lecture");

        verify(publisher).cancel(started.getEndOrderId());
        ArgumentCaptor<ProvisioningOrder> order = ArgumentCaptor.forClass(ProvisioningOrder.class);
        verify(publisher).submit(order.capture());
        assertEquals(ProvisioningOrder.Action.DELETE, order.getValue().action());
        verify(assignments).delete("svc-compta-batch", "compta-lecture");

        AccountProfile pending = new AccountProfile();
        pending.setProduct("compta");
        pending.setProfile("compta-lecture");
        pending.setStartDate(LocalDate.of(2026, 9, 1));
        pending.setOrderId(java.util.UUID.randomUUID());
        when(assignments.find("svc-compta-batch", "compta-lecture")).thenReturn(Optional.of(pending));

        service.revoke("svc-compta-batch", "compta-lecture");

        verify(publisher).cancel(pending.getOrderId());
    }

    @Test
    void revokingAnUnknownAssignmentIsRefused() {
        when(assignments.find("svc-compta-batch", "compta-lecture")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.revoke("svc-compta-batch", "compta-lecture"));
    }
}
