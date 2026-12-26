#!/usr/bin/env pwsh
# Compiles and runs the app from this clone. JavaFX comes from the JDK on PATH, so that JDK must be a
# build with JavaFX inside, at the pom's java.version (Azul Zulu FX). Extra arguments go to Maven.
$ErrorActionPreference = 'Stop'

& mvn -q -f (Join-Path $PSScriptRoot 'pom.xml') compile exec:exec @args
exit $LASTEXITCODE
