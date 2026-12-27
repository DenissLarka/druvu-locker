# Druvu Locker

[![CI](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-27%20(FX)-blue)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

A desktop app that keeps files and folders in one encrypted file, the vault, opened with one password.

> **This is a demo, not for real secrets.** It shows how a complete desktop app is built on
> [druvu-lib-fx](https://github.com/DenissLarka/druvu-lib-fx). Nobody has audited the encryption.

It is for a Java developer who wants to see a whole JavaFX app and not only snippets: the window, the forms, a tree with
drag and drop, long work in the background with progress and cancel, and a file format that survives a crash. The code
is small enough to read from start to end.

![The open vault. On the left a search field and a tree of folders and files, on the right the selected file with its size, its dates and the buttons to export, rename and delete it.](docs/screenshot.png)

## What it does

- Creates a vault, by default `vault.locker` in your home folder. The password has at least 16 characters. The app can
  suggest one of six random words.
- Shows the folders and files as a tree, and finds them by name.
- Imports files and folders with a button, or when you drop them on the window. Exports them to a folder of your
  choice. If the name of a file is taken, it asks: replace, or keep both. A folder is never replaced.
- Moves by dragging, renames, deletes, makes new folders.
- Locks with a button, and by itself after 10 minutes without use.
- Changes the password.
- Compacts the vault. A deleted file leaves its bytes in the vault file. When more than half of the file is such dead
  space, and more than 100 MB, the next unlock removes it. "Compact now" in the menu does it at once.

An import, like every other change, happens whole or not at all, even if the machine stops in the middle. The app does
not open or edit files itself: export a file to read it, and import it again when you have changed it.

## Run it from the sources

You need Maven and a JDK 27 with JavaFX inside, such as [Azul Zulu FX](https://www.azul.com/downloads/?package=jdk-fx).
druvu-lib-fx comes from GitHub Packages, which asks for a login even for public packages: a server with the id
`github` in your Maven `settings.xml`, with your GitHub name and a personal access token (classic) that has
the scope `read:packages`.

```bash
git clone https://github.com/DenissLarka/druvu-locker.git
cd druvu-locker
mvn compile exec:exec   # run the app
mvn verify              # tests and code checks
```

The app keeps its settings and its log in `~/.druvu.com/druvu-locker`. A line `lock.after.minutes=30` in the file
`preferences.properties` there changes the 10 minutes until the lock; 0 is never.

## How the code is laid out

One Maven module, three packages under `com.druvu.locker`. Each one builds on the one below it.

| Package | What it does | What it knows nothing of |
|---|---|---|
| `ui` | the screens and dialogs, on druvu-lib-fx | how a vault is stored or encrypted |
| `vault` | folders, files, names, import and export | JavaFX, and the encryption |
| `sealedfile` | one encrypted file that survives a crash | folders, files and screens |

Where to start reading:

- **The app:** `LockerApp`, then `MainView`, then `CreateScreen`, a whole screen in one short class. `VaultScreen` puts
  the open vault together and says which class does what.
- **The vault:** `Vault`. Its public methods are all that the screens can do with a vault.
- **The file:** `SealedFile`, together with [the description of the file format](docs/format.md). That page is exact
  enough to write your own reader in another language.
- **The tests:** `CrashTest` stops the writing at every step and opens what is left on the disk.

## What it does not protect against

- **A program on your machine.** While the vault is unlocked, a program that runs there can read the memory of the app,
  with the key in it. Java cannot wipe a key for sure, so it may stay in the memory for a while after a lock too.
- **Exported files.** They are normal files, readable for anyone who gets at your disk. The app never deletes them.
- **An older copy of the vault.** Someone who can write to the file can put an older copy in its place. The app does not
  notice.
- **Comparing two copies.** They show how much the vault grew in between.
- **Deleted files.** Their encrypted bytes stay in the vault file until it is compacted.
- **A forgotten password.** Nobody can recover it, and there is no other way in.
- **An old password.** Older copies of the vault, such as a backup, still open with the password they had then. The key
  inside stays the same, so someone who has such a copy and its password can also read the vault as it is now.

## License

[Apache License 2.0](LICENSE). The word list for the suggested passwords is from BIP-39 (MIT), see
[NOTICE.md](NOTICE.md).
