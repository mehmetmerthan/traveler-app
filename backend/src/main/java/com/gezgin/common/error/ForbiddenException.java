package com.gezgin.common.error;

/** The viewer is authenticated but not allowed to perform the operation. */
public class ForbiddenException extends GezginException {

    public ForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }
}
