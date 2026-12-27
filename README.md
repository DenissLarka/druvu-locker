# Druvu Locker

[![CI](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-27%20(FX)-blue)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

**Keep private files and folders in one encrypted file, opened with one password.**

It is a single file, so you can copy it to a stick or a cloud folder like any other. Without the password it shows
nothing of what is in it, not even the names of the files. The app works offline and does not upload anything.

![The open vault. On the left a search field and a tree of folders and files, on the right the selected file with its size, its dates and the buttons to export, rename and delete it.](docs/screenshot.png)

## How to use it

1. **Create a vault.** Choose where it goes and a password of at least 16 characters, or let the app suggest six random
   words. Write it down: **a forgotten password cannot be recovered**.
2. **Put files in.** Drop files and folders on the window, or press "Import". They are copied; the originals stay where
   they are.
3. **Keep order.** Search by name, drag files between folders, rename, delete.
4. **Take files out.** Select a file or a folder and press "Export...". Files are not opened inside the app: export one
   to work with it, and import it again when it has changed.
5. **Lock it.** Press "Lock", or walk away: after 10 minutes without use it locks itself.
6. **Change the password** in the "Vault" menu whenever you like.

File names must work on every operating system, so `what?.pdf` is changed to `what_.pdf`.

## How your files are protected

1. **Your password becomes a key.** A key is a number of 256 bits (32 bytes). To make it, the app mixes your password
   with a "salt", 32 random bytes, and repeats that 600,000 times. The method is called PBKDF2, and it mixes with
   HMAC-SHA-256. The repeated mixing makes guessing very expensive. And because the salt is different in every vault,
   it is impossible to prepare the keys of common passwords in advance.
2. **That key locks another key.** The password key does not encrypt vault content. It encrypts the vault key: 256 random
   bits, which the app makes when you create the vault. The encryption is AES-256-GCM.
3. **The vault key encrypts your files,** with their names and folders, also with AES-256-GCM. The vault key is a part of
   the vault file too: it is written in the header, encrypted. When you change the password, only the vault key is
   encrypted again. The vault key itself does not change, so the files stay unchanged.

AES-256-GCM also notices when something in the vault was damaged or changed, so the app never exports such a file as a
good one. If the computer crashes, the vault is as it was before your last change or after it, never in between.

Deleted files stay in the vault, encrypted, until it is compacted. The app does that by itself when a lot has piled up,
and "Compact now" does it at once.

More about the vault file: [docs/format.md](docs/format.md).

## Good to know

- Nobody outside has checked the encryption yet. Keep a second copy of what you cannot afford to lose.
- A vault protects your files while it is locked. A malicious program can read what you have unlocked.
- An exported file is a normal file. Delete it when you are done.
- After a change of the password, delete the older copies of the vault, backups too. They still open with the old
  password, and whoever has both can also read the vault as it is now.
- If you think malware was on your computer while the vault was open, a new password is not enough: it may have copied
  the vault key. Make a new vault on a clean computer and move your files there.

## Run it

There is no installer yet. You need Maven and a JDK 27 with JavaFX inside, such as
[Azul Zulu FX](https://www.azul.com/downloads/?package=jdk-fx). One library comes from GitHub Packages, so your Maven
`settings.xml` needs a server `github` with your GitHub name and a token with the scope `read:packages`.

```bash
git clone https://github.com/DenissLarka/druvu-locker.git
cd druvu-locker
mvn compile exec:exec
```

The settings are in `~/.druvu.com/druvu-locker/preferences.properties`. A line `lock.after.minutes=30` there changes when
the vault locks itself.

## License

[Apache License 2.0](LICENSE). The words of the suggested passwords are from BIP-39 (MIT), the icons are Phosphor Icons
(MIT), see [NOTICE.md](NOTICE.md).

---

Druvu Locker is a [druvu](https://druvu.com) product.
