param(
    [ValidateSet('build', 'run', 'checks')]
    [string]$Action = 'build'
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$jar = Join-Path $PSScriptRoot 'lib/flatlaf-3.7.jar'
$expectedHash = '1DC4F08CC0E01122F5BC6CEBE1DCF253872C1FE8126208F43DAB314D7DEB0DA2'
if (-not (Test-Path -LiteralPath $jar)) {
    New-Item -ItemType Directory -Force lib | Out-Null
    Invoke-WebRequest 'https://repo.maven.apache.org/maven2/com/formdev/flatlaf/3.7/flatlaf-3.7.jar' -OutFile $jar
}
if ((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -ne $expectedHash) {
    throw 'FlatLaf checksum mismatch. Restore the official 3.7 JAR.'
}
$javac = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/javac.exe' } else { (Get-Command javac).Source }
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { (Get-Command java).Source }
New-Item -ItemType Directory -Force out | Out-Null
$sources = Get-ChildItem -LiteralPath src -Filter '*.java' | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 --release 8 -Xlint:-options -cp $jar -d out $sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
if ($Action -eq 'run') { & $java -cp 'out;lib/*' FreshFeedApp }
if ($Action -eq 'checks') {
    & $java -cp 'out;lib/*' RecommendationChecks
    if ($LASTEXITCODE -ne 0) { throw 'Existing checks failed.' }
    & $java -cp 'out;lib/*' DashboardChecks
    if ($LASTEXITCODE -ne 0) { throw 'Dashboard checks failed.' }
    & $java -cp 'out;lib/*' CatalogChecks
    if ($LASTEXITCODE -ne 0) { throw 'Catalog checks failed.' }
    & $java -cp 'out;lib/*' OfflineChecks
}
if ($LASTEXITCODE -ne 0) { throw 'Run failed.' }
