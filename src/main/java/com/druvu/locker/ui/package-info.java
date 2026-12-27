/**
 * The window and its screens. {@link com.druvu.locker.ui.MainView} is the way in. It shows one
 * {@link com.druvu.locker.ui.Screen} at a time: {@link com.druvu.locker.ui.CreateScreen} or
 * {@link com.druvu.locker.ui.UnlockScreen}, and then {@link com.druvu.locker.ui.VaultScreen}, which is made of parts
 * and says which one does what.
 *
 * <p>The user is asked in two ways. A {@link com.druvu.locker.ui.Form} has fields, and does its work in the background.
 * A {@link com.druvu.locker.ui.Question} has buttons, each of them an answer.
 *
 * <p>Nothing in here knows how a vault is stored or encrypted.
 */
package com.druvu.locker.ui;
