// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import org.hibernate.annotations.TenantId;
import jakarta.persistence.Column;
import java.time.OffsetDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Data
@Table(name = "quota_request")
public class QuotaRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "company", nullable = false, updatable = false)
    private String company;

    private Long productId;
    private String kind;
    private String accountType;
    private String directory;
    private Integer currentMax;
    private int requestedMax;
    private Integer approvedMax;
    private String reason;
    private String status;
    private String requestedBy;
    private String decidedBy;
    private String decisionComment;
    private OffsetDateTime createdAt;
    private OffsetDateTime decidedAt;
}