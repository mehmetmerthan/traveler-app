package com.gezgin.common.error;

/**
 * The contract defines an operation whose implementation is still pending. Used by stub resolvers
 * during development only (API_CONTRACT section 9).
 */
public class NotImplementedException extends GezginException {

    public NotImplementedException(String operation) {
        super(ErrorCode.NOT_IMPLEMENTED, "Operation not implemented yet: " + operation);
    }
}
