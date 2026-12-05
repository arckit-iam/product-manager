// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.exception;

public class UniqueProductNameConstraintViolationException extends RuntimeException{
    public UniqueProductNameConstraintViolationException(String message){
        super(message);
    }
}
