// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.adapters.provide;

import org.hibernate.annotations.TenantId;
import jakarta.persistence.Column;
import arckit.productmanager.domain.model.Criticality;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Data
@Table(name = "profile")
public class ProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "company", nullable = false, updatable = false)
    private String company;


    private Long productId;
  
    private String name;
    private String description;
    private String scope;
    private String directory;
    private boolean adopted;

    @Enumerated(EnumType.STRING)
    private Criticality criticality;

    private java.time.LocalDate startDate;
    private java.time.LocalDate endDate;
    private java.util.UUID orderId;
    private java.util.UUID endOrderId;

    public ProfileEntity addProductId(Long id){
        setProductId(id);
        return this;
    }

}
