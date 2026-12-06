// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import arckit.productmanager.adapters.tenancy.RequiresFeature;
import arckit.productmanager.domain.exception.NotFoundException;
import arckit.productmanager.domain.model.Account;
import arckit.productmanager.domain.model.AccountProfile;
import arckit.productmanager.domain.service.AccountManager;
import arckit.productmanager.domain.service.AccountRightManager;

/**
 * Droits des comptes applicatifs : le responsable du produit (ou un gestionnaire) affecte à un compte de son produit
 * les profils de ce produit. Le périmètre du responsable est celui de son jeton.
 */
@RequiresFeature("accounts.service")
@RestController
public class RestAccountRightController {

    private final AccountRightManager rights;
    private final AccountManager accounts;

    @Autowired
    public RestAccountRightController(AccountRightManager rights, AccountManager accounts) {
        this.rights = rights;
        this.accounts = accounts;
    }

    @GetMapping("/accounts/{identifier}/profiles")
    public List<AccountRightDto> getRights(@PathVariable String identifier) {
        readable(identifier);
        return rights.getRights(identifier).stream().map(RestAccountRightController::toDto).toList();
    }

    @PostMapping("/accounts/{identifier}/profiles")
    public ResponseEntity<AccountRightDto> assign(@PathVariable String identifier,
            @RequestBody AssignRightRequest request, Authentication authentication) {
        writable(identifier);
        AccountProfile created = rights.assign(identifier, request.profile(), request.startDate(),
                request.endDate(), authentication == null ? null : authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(created));
    }

    @DeleteMapping("/accounts/{identifier}/profiles/{profile}")
    public ResponseEntity<Void> revoke(@PathVariable String identifier, @PathVariable String profile) {
        writable(identifier);
        rights.revoke(identifier, profile);
        return ResponseEntity.noContent().build();
    }

    private Account readable(String identifier) {
        Account account = accounts.getAccount(identifier);
        if (!CallerPerimeter.current().canRead(account.getProduct())) {
            throw new NotFoundException("The account does not exist: " + identifier);
        }
        return account;
    }

    private void writable(String identifier) {
        Account account = readable(identifier);
        if (!CallerPerimeter.current().canWrite(account.getProduct())) {
            throw new AccessDeniedException("Writing on the account is not allowed: " + identifier);
        }
    }

    private static AccountRightDto toDto(AccountProfile a) {
        return new AccountRightDto(a.getAccount(), a.getProduct(), a.getProfile(), a.getStartDate(), a.getEndDate(),
                a.getOrderId(), a.getEndOrderId(), a.getAssignedBy(), a.getCreatedAt());
    }
}
