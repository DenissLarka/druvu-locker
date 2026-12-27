# The vault file

A vault is one file. Without the password it shows only that it is a vault, how large it is and how often it was saved.

```
header A    4 KB
header B    4 KB
content     a file, encrypted
content     another file
index       the list of all folders and files, encrypted
content     ...
index       the current one: the newer header points to it
```

## Encryption

Everything is encrypted with **AES-256-GCM**: every content, every index and the vault key. Each piece has a new random nonce
of 12 bytes in front and a tag of 16 bytes behind it. The tag shows any change. It also covers what the piece is, so a
piece cannot be swapped with another one.

There are two keys:

| Key | Where it comes from | What it encrypts |
|---|---|---|
| vault key | 256 random bits, made once | all contents and indexes |
| password key | your password, through PBKDF2 with HMAC-SHA-256, 600,000 rounds and a random salt | only the vault key |

The vault key is in the header, encrypted with the password key. A new password encrypts just that one key again.

## The parts

- **Header.** The mark `LOCKER`, the version of the format, the salt and the rounds, the encrypted vault key, the number of
  the save, the encrypted place of the index, and a checksum (CRC-32C) to recognise a half-written header.
- **Content.** The bytes of one file, cut into chunks of 1 MB that are encrypted one by one. So a large file never has to
  fit into memory, and damage is found before anything is given out.
- **Index.** The tree of folders and files. For each file: its name, its size, two dates, and where its content is.

## Saving

New data always goes to the end of the file:

1. write the new contents
2. write a new index, and wait until all of it is on the disk
3. write the *older* of the two headers, so that it points to the new index

Until step 3 is complete, the other header still points to the index before. So a crash at any moment leaves the vault as
it was before the change or after it.

Deleted and replaced files stay in the file as encrypted bytes that nothing points to. Compacting the vault writes a new
file without them and puts it in the place of the old one.

## Names

Folders and files have names that Windows, macOS and Linux can all write: at most 255 bytes, none of `/ \ : * ? " < > |`, no
space or dot at the end, and no name that Windows keeps for itself, such as `NUL`.
