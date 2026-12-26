package com.druvu.locker.sealedfile;

/**
 * The password does not open the vault.
 *
 * @author Deniss Larka <br>
 *     on 26 Dec 2026
 */
public final class WrongPasswordException extends VaultException {

    WrongPasswordException(Throwable cause) {
        super("Wrong password", cause);
    }
}
