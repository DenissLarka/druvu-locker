# Druvu Locker

[![CI](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/DenissLarka/druvu-locker/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-27%20(FX)-blue)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

A desktop app that keeps files and folders in one encrypted file, the vault, opened with one password.

> **This is a demo, not for real secrets.** It shows how a complete desktop app is built on
> [druvu-lib-fx](https://github.com/DenissLarka/druvu-lib-fx). Nobody has audited the encryption.

**Status:** under construction. The window opens; the vault is not there yet.

## Run it from the sources

You need Maven and a JDK 27 with JavaFX inside, such as [Azul Zulu FX](https://www.azul.com/downloads/?package=jdk-fx).
druvu-lib-fx comes from GitHub Packages, which asks for a login even for public packages: a server with the id
`github` in your Maven `settings.xml`.

```bash
mvn compile exec:exec   # run the app
mvn verify              # tests and code checks
```

## License

[Apache License 2.0](LICENSE)
