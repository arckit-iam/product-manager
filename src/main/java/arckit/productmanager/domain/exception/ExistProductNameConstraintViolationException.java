// SPDX-FileCopyrightText: 2026 Dédale Solutions
// SPDX-License-Identifier: EUPL-1.2

package arckit.productmanager.domain.exception;

public class ExistProductNameConstraintViolationException extends RuntimeException{
    public ExistProductNameConstraintViolationException(String message){
        super(message);
    }
}
