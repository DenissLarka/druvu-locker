# The vault file, format 1

A vault is one file that holds folders and files, encrypted, and is opened with one password. Druvu Locker writes it
("the app" below). This page describes every byte of it, so that you can write your own reader in any language. You need
AES-256-GCM, PBKDF2 with HMAC-SHA-256, CRC-32C and Unicode NFC, nothing else.

- [Words and conventions](#words-and-conventions)
- [The layout](#the-layout)
- [The header](#the-header)
- [Sealed pieces](#sealed-pieces)
- [From the password to the vault key](#from-the-password-to-the-vault-key)
- [The index](#the-index)
- [Contents and chunks](#contents-and-chunks)
- [How to open a vault](#how-to-open-a-vault)
- [What a reader must check](#what-a-reader-must-check)
- [How to write one](#how-to-write-one)
- [What the format does not protect against](#what-the-format-does-not-protect-against)
- [Values to test with](#values-to-test-with)

## Words and conventions

| Word | Meaning |
|---|---|
| content | the bytes of one version of one file |
| chunk | a part of a content, at most 1 MiB, encrypted on its own |
| index | the list of all folders and files, with their names and where their contents are |
| save | writing a new index and making it the current one; saves are numbered 1, 2, 3 and so on |
| header | a block of 4,096 bytes that says how to open the vault and where the index of one save is |
| sealed | encrypted, with a check value that shows any change |
| vault key | 32 random bytes that seal everything in the vault; it is made once and never changes |
| password key | 32 bytes made from the password; it seals only the vault key |
| password lock | the part of a header that turns the password into the vault key |

- Every number is big-endian: the highest byte comes first.
- The dates are signed 64-bit numbers in two's complement. All other numbers are never negative, and none is so large
  that it makes a difference whether you read it as signed or unsigned.
- Positions are counted in bytes from the start of the file, which is position 0. Offsets are counted from the start of
  the structure they belong to.
- Text is UTF-8, without a byte order mark and without a zero at its end.

## The layout

```
0       header A       4,096 bytes
4096    header B       4,096 bytes
8192    chunks and indexes, one directly after the other, in the order they were written
        ...
```

There are two headers, because the saves write them in turn: a save with an even number writes header A, a save with an
odd number writes header B. If a crash stops one halfway, the other is still good.

After the headers the file only grows, save by save. Nothing between the pieces says where one ends or what it is. The header knows
where the index is, and the index knows where the contents are. Bytes that neither of them names are dead space: old
indexes, deleted or replaced files, and what a crash left behind. The current index is often the last piece in the file,
but not always, so never look for it from the end.

## The header

Both headers have the same format.

| Offset | Size | Field | Value |
|---:|---:|---|---|
| 0 | 6 | mark | `LOCKER` in ASCII: `4c 4f 43 4b 45 52` |
| 6 | 2 | format version | 1 |
| 8 | 4 | password method | 1 = PBKDF2 with HMAC-SHA-256 |
| 12 | 4 | rounds | how many iterations PBKDF2 makes: 600,000 to 10,000,000 |
| 16 | 32 | salt | random bytes for PBKDF2 |
| 48 | 1 | key file needed | 0 = no. A place kept for later: a key file would be a second secret beside the password |
| 49 | 60 | sealed vault key | 32 bytes, sealed with the password key |
| 109 | 8 | save number | the number of the save that wrote this header |
| 117 | 44 | sealed place of the index | 16 bytes, sealed with the vault key |
| 161 | 3,931 | unused | zeros |
| 4092 | 4 | checksum | CRC-32C of the 4,092 bytes before it |

The place of the index, once opened:

| Offset | Size | Field | Value |
|---:|---:|---|---|
| 0 | 8 | position | where the sealed index starts |
| 8 | 8 | size | how long it is, sealed: the index itself and 28 bytes |

**CRC-32C** is the Castagnoli CRC, not the CRC-32 of zip files: the reflected polynomial `82f63b78`, starting at
`ffffffff`, and all bits of the result inverted. The checksum of the nine ASCII bytes `123456789` is `e3069283`.

The checksum finds damage before a password is asked, such as a header that was only half written. It is no protection
against someone who changes the header on purpose: they can compute a new one. The sealed parts find that.

Byte 8 up to and with byte 108, from the method to the sealed vault key, are the **password lock**. Only a change of the
password makes a new one; every other save copies it.

The unused bytes count for the checksum only. A reader need not look at them.

A header that is all zeros is normal: a vault that was just cleaned up has only one header until its next save.

## Sealed pieces

There is one way to encrypt, used for the vault key, the place of the index, every index and every chunk:
**AES-256-GCM**. A sealed piece is 28 bytes longer than the piece itself:

| Offset | Size | Field |
|---:|---:|---|
| 0 | 12 | nonce: random bytes, new for every piece; the "IV" in many libraries |
| 12 | n | the encrypted bytes, as many as the piece has |
| 12 + n | 16 | tag: the check value of GCM |

GCM can also check bytes that are not stored in the piece, the *additional authenticated data* (AAD). Here they say what
the piece is, so that no piece can stand in for another. A reader builds them from what it expects at that place. If the
piece is another one, the tag does not match.

| Piece | Key | Additional authenticated data | Bytes |
|---|---|---|---:|
| vault key | password key | byte 8 up to and with byte 48 of the same header: method, rounds, salt, key file needed | 41 |
| place of the index | vault key | byte 0 up to and with byte 116 of the same header: everything before the sealed place | 117 |
| index | vault key | `index` in ASCII (`69 6e 64 65 78`), then the save number (8 bytes) | 13 |
| chunk | vault key | `chunk` in ASCII (`63 68 75 6e 6b`), then the content id (16 bytes), then the number of the chunk in its content, from 0 (8 bytes) | 29 |

The save number in the AAD of an index is the one in the header that points to it.

Never use bytes from a piece whose tag did not match.

## From the password to the vault key

1. Take the password as it was typed. Do not trim it: spaces count.
2. Normalise it to Unicode **NFC**. The same accented letter can be typed as one character or as two, depending on the
   system; NFC makes them one.
3. Encode it as UTF-8.
4. The password key is PBKDF2 with HMAC-SHA-256 of those bytes, with the salt and the rounds from the header, 32 bytes
   long.
5. Open the sealed vault key with it.

If the tag does not match, the password is wrong, or someone changed this part of the header. There is no way to tell
which. The password and its hash are stored nowhere.

## The index

The index is a tree. It starts with what is in the top folder, which has no name and no entry of its own.

**What is in a folder**

| Size | Field |
|---:|---|
| 4 | how many entries are directly in the folder |
| | the entries, one after the other |

**An entry**

| Offset | Size | Field | Value |
|---:|---:|---|---|
| 0 | 1 | kind | 1 = folder, 2 = file |
| 1 | 16 | entry id | random; an entry keeps it when it is renamed, moved or gets a new content |
| 17 | 2 | length of the name | in bytes |
| 19 | n | name | UTF-8, in NFC |
| 19 + n | | the rest | depends on the kind |

**The rest of a folder** is what is in it: again a number of entries, then the entries. All of it comes before the next
entry of the folder around it.

**The rest of a file**

| Offset from the end of the name | Size | Field | Value |
|---:|---:|---|---|
| 0 | 8 | added | when this content came into the vault |
| 8 | 8 | changed | when the file was last changed on the disk it came from |
| 16 | 16 | content id | random, new for every content |
| 32 | 8 | position | where the first chunk starts |
| 40 | 8 | size | how many bytes the file has, not sealed |

- Dates are milliseconds since 1970-01-01 00:00 UTC. A date before that is negative. A folder has no dates.
- An empty folder has the number 0 and no entries. The index of an empty vault is four zero bytes.
- The entries of a folder are sorted by name, but a reader should not count on it.
- The index ends with the last entry of the top folder. Nothing follows.
- Every entry id is there only once. Every content belongs to one file.
- The format sets no limit to how deep folders go, so a reader that calls itself for every folder can run out of stack.

**Names** follow these rules:

- valid UTF-8, in NFC;
- at most 255 UTF-16 code units, counted in NFC, the way it is stored;
- not empty, and not only white space. White space is every Unicode separator (Zs, Zl, Zp), except the no-break spaces
  U+00A0, U+2007 and U+202F, which count as characters;
- not `.` or `..`;
- no `/`, no `\` and no control character (U+0000 to U+001F, U+007F to U+009F).

No two names in one folder may be the same after both are turned to lower case, by the Unicode rules that depend on no
language. `Report.pdf` and `report.pdf` cannot both be there. `Straße` and `STRASSE` can.

A writer refuses a name that breaks a rule. A reader that finds one never uses it as it is. The app makes it usable: `_`
in the place of every character that is not allowed, and of a whole name that is not allowed, such as `..`; a cut when it
is too long; and a number for the second of two names that are the same. So one bad name does not lock anybody out of all
the other files.

## Contents and chunks

A content is cut into chunks of 1,048,576 bytes (1 MiB). Only the last one can be shorter. They are numbered from 0,
sealed one by one, and stored directly one after the other, from the position in the index on.

No length is stored with them; all of them follow from the size in the index:

```
number of chunks       = size / 1048576, rounded up
length of a chunk      = 1048576, for the last one: size - 1048576 * (number of chunks - 1)
sealed chunk i starts  = position + i * (1048576 + 28)
sealed chunk i takes   = its length + 28
the whole content takes = size + 28 * number of chunks
```

An empty file has no chunks. Its position means nothing, so read nothing there.

Each chunk is checked by its own tag. The size and the content id come from the index, which has a tag too. So a chunk
that was changed, moved, taken from another file or cut off is always found.

## How to open a vault

1. Read the two headers, 4,096 bytes at 0 and at 4096. A header is **whole** when all of it is there, it starts with the
   mark, and its checksum is right. If neither is whole, the file is not a vault, or it is damaged beyond repair. If one
   is, go on with that one.
2. Look at the version of every whole header. If it is not 1, stop, and read nothing else in it: only the mark, the
   version and the checksum stay where they are in later formats. Then look at the method, the rounds and the "key file
   needed". If one of them has a value that this page does not allow, stop: this vault is not for a reader of format 1.
3. The whole header with the **higher save number** is the current one. The two numbers are never the same, because one
   is even and the other is odd.
4. Make the password key with the salt and the rounds of the current header, and open its sealed vault key. If that
   fails, the password is wrong. **Do not try the other header with it**: after a crash in the middle of a password
   change, the other one can still have the old password.
5. Open the current header's place of the index with the vault key. Check that the place is inside the file, read the
   index and open it.
6. If anything in step 5 fails, do the same with the other header, when it is whole. The vault key is the same. That
   header belongs to the save before: tell the user that the last change is missing.
7. Read the tree from the index. An index that opens but breaks a rule of this page was written that way, by a program
   with a mistake or by someone with bad intentions. The other header is no way out of that. A bad name can be made
   usable; for anything else refuse the vault.
8. Read the chunks of a file when you need them. A damaged chunk costs only its file.

Do not give anyone a file until all of its chunks have passed their check. The simple way: write it under a temporary
name, and rename it at the end. Never write over a file that is there already.

A crash alone never leads to step 6, because a header is only written when its index is safely on the disk. An index
that does not open was damaged later.

A header that is neither whole nor all zeros is most often the trace of a crash in the middle of a save. That save never
counted, so nothing is lost, and the app opens such a vault without a word. But if the header was damaged later, it may
have been the newer one, and then the last change is missing. The file does not tell which.

## What a reader must check

The tags find every change by someone who does not have the password. These checks are for damage before a tag is
reached, for later formats, and for a vault from someone else, who does know its password.

| What | Rule | If not |
|---|---|---|
| mark, checksum | right | this header is not whole |
| format version, method, key file needed | 1, 1 and 0 | stop: the vault is not for this reader |
| rounds | 600,000 to 10,000,000, checked before PBKDF2 runs | stop: fewer is weaker than this format allows, more would only keep the reader busy |
| place of the index | position at least 8192, size at least 32, end not beyond the end of the file | go to the other header: the end of the file is missing |
| size of the index | what you can hold in memory, because it is opened in one piece | stop |
| every length and number in the index | nothing reads beyond the end of the index | refuse the vault |
| kind of an entry | 1 or 2 | refuse the vault |
| name | the rules above | make it usable, or refuse the vault: a `..` or a `/` would write outside the folder that you extract to |
| names in one folder | no two that differ only in case | give one a number, or refuse the vault: one would overwrite the other on macOS and Windows |
| end of the index | no bytes left over | refuse the vault |
| place of a content that is not empty | position at least 8192, the last chunk ends inside the file | this file is damaged; the others are not |

- Compare without an overflow: `size <= length of the file - position`, not `position + size <= length of the file`.
- Do not reserve memory for as many entries as a folder claims to have. An entry takes at least 24 bytes of the index.
- A date can be any 64-bit number, more than most date types and disks can hold.

The rules for names keep an extracted file in its folder. They do not promise that every system can write the name:
Windows, for one, refuses `a:b` and `CON`. Some systems also take more names for the same than this format does.

## How to write one

**The one rule: append only.** New bytes go to the end of the file. Nothing is ever written over but the headers. Dead
space is not used again. The one exception: a writer may cut off what it has appended since the last save, for example
after a cancelled import, as long as it has not started to write a header for it.

**A save**, when the current one has the number *N*:

1. Append the chunks of the new contents. Each content gets a new random id.
2. Append the new index, sealed with *N* + 1 in its AAD.
3. Flush. That means: wait until the bytes are on the disk itself (`fsync`; on macOS `F_FULLFSYNC`).
4. Write a new header with the number *N* + 1, all 4,096 bytes: at 0 when the number is even, at 4096 when it is odd.
   That is always the place of the older header.
5. Flush.

From here on the new save is the current one. A crash before step 4 leaves only dead space at the end. A crash in step 4
can leave a header with a wrong checksum, but the header of save *N* was not touched. Without the flush in step 3 the
disk could write the header before the index that it points to.

If a step fails, go on from save *N*. The next try has the number *N* + 1 again, and so writes over the
same header, not over the one of save *N*.

Every nonce is 12 new random bytes, also when a save is tried again. Two pieces with the same key and the same nonce
break AES-GCM. With random nonces one key is good for 2^32 pieces.

**A new vault** is 8,192 zeros and then save 1, whose index is that of an empty vault, and which writes header B. Make
it under another name and rename it when it is complete. Then save once more, so that both headers are there.

**After opening**, if one header is not whole, or if the two do not hold the same sealed vault key, save once more with
the password lock of the current header, before anything else changes. This finishes what a crash has interrupted.

**A change of the password** makes a new salt and a new password key, seals the same vault key with it, and then saves
the same index **twice**. The first save makes the new password the one that counts. The second one writes over the
other header, which still opens with the old password.

**A clean-up** gets rid of the dead space. It writes a new file beside the vault: 8,192 zeros, then the sealed chunks of
every content in the index, copied as they are, then one save with the next number and the same password
lock. The content ids and the chunk numbers stay, so the chunks still open. Only the positions in the index are new.
Flush the file, rename it over the vault, and flush the folder that it is in.

**One program at a time.** Before it reads anything, the app takes an exclusive lock of the operating system on one byte
of the file, at position 9,223,372,036,854,775,806 (2^63 - 2). That is far beyond the end, because Windows does not let
other programs, such as a backup, read a locked byte. A program that writes to a vault must take the same lock. One
that only reads can do without: open the file once and keep it open. A save meanwhile does not touch the index and the
contents that the headers named when you read them.

The app makes new files under the name of the vault with a `.` before it and `.new` after it (`.vault.locker.new`), and
deletes what a crash left there when it opens the vault.

## What the format does not protect against

- **A weak password.** Whoever has the file can try passwords for as long as they like. The rounds make each guess slow,
  nothing more.
- **An older copy.** Someone who can write to the file can put an older copy back, or only its headers. It opens without
  a warning, with the password that it had then.
- **An old password with an old copy.** The vault key never changes, not even with the password. Whoever has a copy from
  before the change, and its password, gets the vault key from it, and can read the vault as it is today too.
- **Looking at the file.** It says that it is a vault, how many saves it has seen and how large it is. Whoever compares
  two copies sees how much was added between them.
- **Deleted files.** They stay in the file, encrypted, until a clean-up, and so do the old indexes with their names.
  Someone with the password and enough patience can find them.
- **Destruction.** Someone who can write to the file can make it unreadable.
- **The machine that it is opened on.** A program that runs there can read the memory, with the key and the files in it.
  A file that was extracted is a normal file.

## Values to test with

A real vault takes the salt, the nonces, the ids and the vault key at random. Here they count up, so that you can
compare. The nonce is the first 12 bytes of every sealed piece. The examples do not make up one vault: the header points
to an index of another size.

| Value | |
|---|---|
| password | `correct horse café` |
| rounds | 600,000 |
| salt | `40 41 42` ... `5f` |
| password key | `77c5d898462085618bb9aabf0436ca31bf55c28aafc3746f85735e858b686c02` |
| vault key | `00 01 02` ... `1f` |
| save number | 7 |
| place of the index | position 8192, size 1234 |

The first 161 bytes of the header. Zeros follow, and the checksum is `4b88a957`.

```
4c4f434b4552000100000001000927c0404142434445464748494a4b4c4d4e4f505152535455565758595a5b5c5d
5e5f00808182838485868788898a8b4c2aca86aaf1039eeb5e2c4963850482e4456f3ae91b72c8ede41a020db8c3
54733e4938afc120f7707becc9adbda97f0000000000000007a0a1a2a3a4a5a6a7a8a9aaabe6187c2d45cb22bf62
6587d3077ac40c8f643cd2968d8e4118df1b20e3008073
```

An index with one file in it: `café.txt`, 5 bytes, added at 1000 and changed at -1000. The entry id is `20 21` ... `2f`,
the content id `30 31` ... `3f`, the position 8192.

```
0000000102202122232425262728292a2b2c2d2e2f0009636166c3a92e74787400000000000003e8ffffffffffff
fc18303132333435363738393a3b3c3d3e3f00000000000020000000000000000005
```

The same index, sealed with the vault key above for save 7:

```
c0c1c2c3c4c5c6c7c8c9cacb004827667558b77cbbfdd8841584c17c675fce1113e216d94ba588a3190907c2bc96
97a772db46eb37b2abe6063b9991bd54ed49e6f8962ebc1c14ebdeda05220d2c8b3de9c65cac6295181cf4571f83
22d591c58273311ffc2522f525fb463a
```

The only chunk of that file, number 0, with the bytes `hello`, sealed:

```
d0d1d2d3d4d5d6d7d8d9dadb44c28a0207a3898676293248678fcc828e1bad8e37
```
