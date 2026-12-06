// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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
import arckit.productmanager.domain.service.AccountRightManager;
import arckit.productmanager.domain.service.OrderSchedule;

@Service
public class HexaAccountRightService implements AccountRightManager {

    private final AccountProvider accounts;
    private final ProfileProvider profiles;
    private final AccountProfileProvider assignments;
    private final OrderPublisher orderPublisher;
    private final OrderSchedule schedule;

    @Autowired
    HexaAccountRightService(AccountProvider accounts, ProfileProvider profiles, AccountProfileProvider assignments,
            OrderPublisher orderPublisher, OrderSchedule schedule) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.assignments = assignments;
        this.orderPublisher = orderPublisher;
        this.schedule = schedule;
    }

    @Override
    public List<AccountProfile> getRights(String accountIdentifier) {
        account(accountIdentifier);
        return assignments.findByAccount(accountIdentifier);
    }

    @Override
    public AccountProfile assign(String accountIdentifier, String profileName, LocalDate startDate, LocalDate endDate,
            String assignedBy) {
        Account account = account(accountIdentifier);
        if (account.getProduct() == null) {
            throw new InvalidAccountException("The account belongs to no product: " + accountIdentifier);
        }
        if (profileName == null || profileName.isBlank()) {
            throw new InvalidAccountException("A profile is required");
        }
        Profile profile = profiles.getProfilesByProduct(account.getProduct()).stream()
                .filter(p -> p.getName().equals(profileName.trim())).findFirst()
                .orElseThrow(() -> new NotFoundException(
                        "The profile does not belong to the product " + account.getProduct() + ": " + profileName));
        if (assignments.find(accountIdentifier, profile.getName()).isPresent()) {
            throw new AccountConflictException("The profile is already assigned: " + profile.getName());
        }
        if (endDate != null && startDate != null && endDate.isBefore(startDate)) {
            throw new InvalidAccountException("The end date cannot be before the start date");
        }
        if (endDate != null && endDate.isBefore(schedule.today())) {
            throw new InvalidAccountException("The end date cannot be in the past");
        }
        LocalDate effectiveStart = later(startDate, account.getStartDate());
        if (endDate != null && effectiveStart != null && endDate.isBefore(effectiveStart)) {
            throw new InvalidAccountException("The end date is before the start of the account");
        }

        AccountProfile assignment = new AccountProfile();
        assignment.setAccount(accountIdentifier);
        assignment.setProduct(account.getProduct());
        assignment.setProfile(profile.getName());
        assignment.setStartDate(startDate);
        assignment.setEndDate(endDate);
        assignment.setAssignedBy(assignedBy);
        assignment.setCreatedAt(OffsetDateTime.now());

        ProvisioningOrder add = ProvisioningOrder.forAssignment(ProvisioningOrder.Action.CREATE, account,
                account.getProduct(), profile, schedule.startAt(effectiveStart),
                "right:" + accountIdentifier + ":" + profile.getName());
        orderPublisher.submit(add);
        assignment.setOrderId(add.id());
        if (endDate != null) {
            ProvisioningOrder end = ProvisioningOrder.forAssignment(ProvisioningOrder.Action.DELETE, account,
                    account.getProduct(), profile, schedule.endAt(endDate),
                    "right:" + accountIdentifier + ":" + profile.getName() + ":end");
            try {
                orderPublisher.submit(end);
            } catch (RuntimeException e) {
                orderPublisher.cancel(add.id());
                throw e;
            }
            assignment.setEndOrderId(end.id());
        }
        return assignments.save(assignment);
    }

    @Override
    public void revoke(String accountIdentifier, String profileName) {
        Account account = account(accountIdentifier);
        AccountProfile assignment = assignments.find(accountIdentifier, profileName).orElseThrow(
                () -> new NotFoundException("The profile is not assigned to the account: " + profileName));
        cancel(assignment.getEndOrderId());
        LocalDate effectiveStart = later(assignment.getStartDate(), account.getStartDate());
        if (!schedule.hasStarted(effectiveStart)) {
            cancel(assignment.getOrderId());
        } else if (!schedule.hasEnded(assignment.getEndDate())) {
            Profile profile = profiles.getProfilesByProduct(assignment.getProduct()).stream()
                    .filter(p -> p.getName().equals(assignment.getProfile())).findFirst().orElse(null);
            if (profile != null) {
                orderPublisher.submit(ProvisioningOrder.forAssignment(ProvisioningOrder.Action.DELETE, account,
                        assignment.getProduct(), profile, schedule.now(),
                        "right:" + accountIdentifier + ":" + profileName + ":revoke"));
            }
        }
        assignments.delete(accountIdentifier, profileName);
    }

    private Account account(String identifier) {
        return accounts.findByIdentifier(identifier)
                .orElseThrow(() -> new NotFoundException("The account does not exist: " + identifier));
    }

    private void cancel(UUID orderId) {
        if (orderId != null) {
            orderPublisher.cancel(orderId);
        }
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }
}
