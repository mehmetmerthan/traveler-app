package com.gezgin.common.error;

/** The operation needs a valid access token and the request has none. */
public class UnauthenticatedException extends GezginException {

    public UnauthenticatedException() {
        super(ErrorCode.UNAUTHENTICATED, "Authentication required");
    }
}
