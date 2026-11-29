package com.quorix.passwordmanager.security;

/**
 * Unchecked exception thrown when cryptographic operations or authentication fail.
 */
public class CryptoException extends RuntimeException {

    public CryptoException(String message) {
        super(message);
    }

    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
