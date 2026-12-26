package com.druvu.locker.vault;

/**
 * The vault asks for something this version of the app cannot do, such as a newer format.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class UnsupportedVaultException extends VaultException {

    UnsupportedVaultException(String message) {
        super(message);
    }
}
