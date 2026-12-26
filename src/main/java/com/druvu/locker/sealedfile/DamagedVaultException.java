package com.druvu.locker.sealedfile;

/**
 * The file is not a vault, or not as this app wrote it.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class DamagedVaultException extends VaultException {

    DamagedVaultException(String message) {
        super(message);
    }

    DamagedVaultException(String message, Throwable cause) {
        super(message, cause);
    }
}
