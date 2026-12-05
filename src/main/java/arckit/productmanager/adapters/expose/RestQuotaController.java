// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.expose;

import arckit.productmanager.adapters.tenancy.RequiresFeature;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import arckit.productmanager.adapters.expose.QuotaDtos.QuotaDecisionRequest;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaIncreaseRequest;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaNotificationDto;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaRequestDto;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaRuleDto;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaRuleRequest;
import arckit.productmanager.adapters.expose.QuotaDtos.QuotaUsageDto;
import arckit.productmanager.domain.exception.InvalidAccountException;
import arckit.productmanager.domain.model.QuotaKind;
import arckit.productmanager.domain.model.QuotaNotification;
import arckit.productmanager.domain.model.QuotaRequest;
import arckit.productmanager.domain.model.QuotaStatus;
import arckit.productmanager.domain.service.QuotaManager;

/**
 * API des quotas par produit. La lecture et les demandes d'augmentation suivent le périmètre de l'appelant ;
 * fixer, supprimer un quota ou une valeur par défaut, et décider d'une demande sont réservés aux administrateurs.
 */
@RequiresFeature("products")
@RestController
public class RestQuotaController {

    private final QuotaManager quotaManager;

    @Autowired
    public RestQuotaController(QuotaManager quotaManager) {
        this.quotaManager = quotaManager;
    }

    // ---- Quotas d'un produit -----------------------------------------------------------------

    @GetMapping("/products/{productName}/quotas")
    public List<QuotaUsageDto> getQuotas(@PathVariable String productName) {
        CallerPerimeter.current().requireRead(productName);
        return quotaManager.getUsage(productName).stream().map(QuotaUsageDto::of).toList();
    }

    @PutMapping("/products/{productName}/quotas")
    public QuotaUsageDto setQuota(@PathVariable String productName, @RequestBody QuotaRuleRequest request) {
        CallerPerimeter.requireAdmin();
        return QuotaUsageDto.of(quotaManager.setRule(productName, request.toRule()));
    }

    @DeleteMapping("/products/{productName}/quotas")
    public ResponseEntity<Void> deleteQuota(@PathVariable String productName, @RequestParam QuotaKind kind,
            @RequestParam(required = false) String accountType, @RequestParam(required = false) String directory) {
        CallerPerimeter.requireAdmin();
        quotaManager.deleteRule(productName, kind, accountType, directory);
        return ResponseEntity.noContent().build();
    }

    // ---- Valeurs par défaut des nouveaux produits --------------------------------------------

    @GetMapping("/quota-defaults")
    public List<QuotaRuleDto> getDefaults() {
        return quotaManager.getDefaults().stream().map(QuotaRuleDto::of).toList();
    }

    @PutMapping("/quota-defaults")
    public QuotaRuleDto setDefault(@RequestBody QuotaRuleRequest request) {
        CallerPerimeter.requireAdmin();
        return QuotaRuleDto.of(quotaManager.setDefault(request.toRule()));
    }

    @DeleteMapping("/quota-defaults")
    public ResponseEntity<Void> deleteDefault(@RequestParam QuotaKind kind,
            @RequestParam(required = false) String accountType, @RequestParam(required = false) String directory) {
        CallerPerimeter.requireAdmin();
        quotaManager.deleteDefault(kind, accountType, directory);
        return ResponseEntity.noContent().build();
    }

    // ---- Demandes d'augmentation -------------------------------------------------------------

    @PostMapping("/products/{productName}/quota-requests")
    public ResponseEntity<QuotaRequestDto> requestIncrease(@PathVariable String productName,
            @RequestBody QuotaIncreaseRequest request) {
        CallerPerimeter.current().requireWrite(productName);
        if (request.kind() == null || request.requestedMax() == null) {
            throw new InvalidAccountException("A quota request needs a kind and a requested maximum");
        }
        QuotaRequest created = quotaManager.requestIncrease(productName, request.kind(), request.accountType(),
                request.directory(), request.requestedMax(), request.reason(), caller());
        return ResponseEntity.status(HttpStatus.CREATED).body(QuotaRequestDto.of(created));
    }

    @GetMapping("/products/{productName}/quota-requests")
    public List<QuotaRequestDto> getProductRequests(@PathVariable String productName,
            @RequestParam(required = false) QuotaStatus status) {
        CallerPerimeter.current().requireRead(productName);
        return quotaManager.getRequests(productName, status).stream().map(QuotaRequestDto::of).toList();
    }

    @GetMapping("/quota-requests")
    public List<QuotaRequestDto> getRequests(@RequestParam(required = false) QuotaStatus status) {
        return CallerPerimeter.current().filterReadable(quotaManager.getRequests(null, status), QuotaRequest::getProduct)
                .stream().map(QuotaRequestDto::of).toList();
    }

    @PostMapping("/quota-requests/{id}/approve")
    public QuotaRequestDto approve(@PathVariable Long id, @RequestBody(required = false) QuotaDecisionRequest decision) {
        CallerPerimeter.requireAdmin();
        QuotaDecisionRequest d = decision == null ? new QuotaDecisionRequest(null, null) : decision;
        return QuotaRequestDto.of(quotaManager.approve(id, d.max(), d.comment(), caller()));
    }

    @PostMapping("/quota-requests/{id}/reject")
    public QuotaRequestDto reject(@PathVariable Long id, @RequestBody(required = false) QuotaDecisionRequest decision) {
        CallerPerimeter.requireAdmin();
        String comment = decision == null ? null : decision.comment();
        return QuotaRequestDto.of(quotaManager.reject(id, comment, caller()));
    }

    // ---- Notifications du responsable --------------------------------------------------------

    @GetMapping("/products/{productName}/quota-notifications")
    public List<QuotaNotificationDto> getProductNotifications(@PathVariable String productName,
            @RequestParam(defaultValue = "false") boolean unread) {
        CallerPerimeter.current().requireRead(productName);
        return quotaManager.getNotifications(productName, unread).stream().map(QuotaNotificationDto::of).toList();
    }

    @GetMapping("/quota-notifications")
    public List<QuotaNotificationDto> getNotifications(@RequestParam(defaultValue = "false") boolean unread) {
        return CallerPerimeter.current()
                .filterReadable(quotaManager.getNotifications(null, unread), QuotaNotification::getProduct)
                .stream().map(QuotaNotificationDto::of).toList();
    }

    @PostMapping("/products/{productName}/quota-notifications/{id}/read")
    public QuotaNotificationDto markRead(@PathVariable String productName, @PathVariable Long id) {
        CallerPerimeter.current().requireWrite(productName);
        return QuotaNotificationDto.of(quotaManager.markRead(productName, id));
    }

    private static String caller() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
