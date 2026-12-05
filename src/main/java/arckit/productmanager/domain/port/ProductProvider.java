// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.port;

import java.util.List;

import arckit.productmanager.domain.model.Product;

public interface ProductProvider {
    List<Product> findAll();
    Product findById(Long id);
    Product findByProductName(String name);
    Product save(Product product);
    void deleteById(Long id);
    void deleteByName(String name);
    boolean existeByName(String name);
}
