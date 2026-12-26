package com.druvu.locker.sealedfile;

import java.io.IOException;

/**
 * Why a vault does not open. The message is written for the user.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public abstract sealed class VaultException extends IOException
        permits WrongPasswordException, DamagedVaultException, UnsupportedVaultException {

    VaultException(String message) {
        super(message);
    }

    VaultException(String message, Throwable cause) {
        super(message, cause);
    }
}
