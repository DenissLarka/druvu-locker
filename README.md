# Druvu Locker

[![CI](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-27%20(FX)-blue)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

**Keep your private files and folders in one encrypted file, opened with one password.**

Contracts, tax papers, a scan of your passport: put them into a vault. It is a single file, so you can copy it to a
stick or a cloud folder like any other. Without the password it shows nothing of what is in it, not even the names of
the files. The app works offline and uploads nothing.

![The open vault. On the left a search field and a tree of folders and files, on the right the selected file with its size, its dates and the buttons to export, rename and delete it.](docs/screenshot.png)

## How to use it

1. **Create a vault.** Choose where it goes and a password of at least 16 characters, or let the app suggest six random
   words. Write it down: a forgotten password cannot be recovered.
2. **Put files in.** Drop files and folders on the window, or press "Import". They are copied; the originals stay where
   they are.
3. **Keep order.** Search by name, drag files between folders, rename, delete.
4. **Take files out.** Select a file or a folder and press "Export...". Files are not opened inside the app: export one
   to work with it, and import it again when it has changed.
5. **Lock it.** Press "Lock", or walk away: after 10 minutes without use it locks itself.
6. **Change the password** in the "Vault" menu whenever you like. It takes a moment, even for a large vault.

If a name is taken, the app asks: replace the file, or keep both. All names in a vault are names that Windows, macOS and
Linux can write, so you can take your files out anywhere. A file called `what?.pdf` comes in as `what_.pdf`.

## How your files are protected

- **The key.** Every vault has its own random 256-bit key. It encrypts the files, their names and the folders with
  AES-256-GCM, a standard cipher that also notices any change to them.
- **The password.** It is stored nowhere. The app makes a second key from it, and that one only locks the key of the
  vault. It uses PBKDF2 (HMAC-SHA-256, 600,000 rounds, a random salt), a standard method that is slow on purpose: you
  do not notice it, but a program that tries out millions of passwords does.
- **The file.** New data goes to the end, and a change counts only when it is complete. A crash leaves the vault as it
  was before the change or after it, never in between. Deleted files stay in there, encrypted, until the vault is
  compacted, which writes it anew without them. The app does it when a lot has piled up, "Compact now" does it at once.

More about the file: [docs/format.md](docs/format.md).

## Good to know

- Nobody outside has checked the encryption yet. Keep a second copy of what you cannot afford to lose.
- A vault protects your files while it is locked. A malicious program can read what you have unlocked.
- An exported file is a normal file. Delete it when you are done.
- After a change of the password, delete the older copies of the vault, backups too. They still open with the old
  password, and whoever has both can also read the vault as it is now.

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
