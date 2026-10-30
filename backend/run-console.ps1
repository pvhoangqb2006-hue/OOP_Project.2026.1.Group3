param([switch]$SkipBuild)

$ErrorActionPreference = 'Stop'
$previousInputEncoding = [Console]::InputEncoding
$previousOutputEncoding = [Console]::OutputEncoding
$previousPipelineEncoding = $OutputEncoding
Push-Location $PSScriptRoot
try {
    [Console]::InputEncoding = [Text.UTF8Encoding]::new($false)
    [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
    $OutputEncoding = [Console]::OutputEncoding
    if (-not $SkipBuild -or -not (Test-Path -LiteralPath 'target/console-classpath.txt')) {
        & .\mvnw.cmd -q -DskipTests compile dependency:build-classpath '-Dmdep.outputFile=target/console-classpath.txt'
        if ($LASTEXITCODE -ne 0) { throw 'Không biên dịch được backend.' }
    }
    $consoleDependencies = (Get-Content -LiteralPath 'target/console-classpath.txt' -Raw).Trim()
    $consoleClassPath = (Join-Path $PSScriptRoot 'target/classes') + [IO.Path]::PathSeparator + $consoleDependencies
    & java '-Dfile.encoding=UTF-8' '-Dstdin.encoding=UTF-8' '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp $consoleClassPath group3.presentation.console.BackendConsole
    if ($LASTEXITCODE -ne 0) { throw 'Chương trình console kết thúc với lỗi.' }
} finally {
    [Console]::InputEncoding = $previousInputEncoding
    [Console]::OutputEncoding = $previousOutputEncoding
    $OutputEncoding = $previousPipelineEncoding
    Pop-Location
}
