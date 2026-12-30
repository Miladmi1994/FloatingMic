$ErrorActionPreference='Stop'
$ProgressPreference='SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12
$base='https://github.com/Miladmi1994/FloatingMic/releases/download/'
if ($env:FM_ACTION -eq 'checkUpdate') {
    $releases=Invoke-RestMethod 'https://api.github.com/repos/Miladmi1994/FloatingMic/releases?per_page=100' -UserAgent 'FloatingMic-Windows' -TimeoutSec 20
    $release=$releases | Where-Object {
        !$_.draft -and !$_.prerelease -and $_.tag_name -match '^v\d{1,6}\.\d{1,6}(\.\d{1,6})?$' -and $_.assets.name -contains 'FloatingMic-Windows.zip'
    } | Sort-Object { [version]$_.tag_name.Substring(1) } -Descending | Select-Object -First 1
    if (!$release) { throw 'No Windows release found' }
    $asset=$release.assets | Where-Object name -eq 'FloatingMic-Windows.zip' | Select-Object -First 1
    if ($asset -and $asset.browser_download_url -cne ($base+$release.tag_name+'/FloatingMic-Windows.zip')) { throw 'Unexpected release URL' }
    [Console]::WriteLine((@{tag=$release.tag_name;url=$asset.browser_download_url;size=$asset.size;digest=$asset.digest} | ConvertTo-Json -Compress))
    exit 0
}
if (!$env:FM_URL.StartsWith($base) -or $env:FM_HASH -notmatch '^sha256:[a-f0-9]{64}$') { throw 'Missing update metadata' }
$root=Split-Path -LiteralPath $env:FM_EXE
$stage=Join-Path $root ('.update-'+$env:FM_PID)
$zip=Join-Path $stage 'download.zip'
if ($env:FM_ACTION -eq 'downloadUpdate') {
    [void][IO.Directory]::CreateDirectory($stage)
    $req=[Net.HttpWebRequest]::Create($env:FM_URL)
    $req.UserAgent='FloatingMic-Windows'
    $req.Timeout=30000
    $resp=$req.GetResponse()
    $total=$resp.ContentLength
    $inputStream=$resp.GetResponseStream()
    $output=[IO.File]::Create($zip)
    $buf=New-Object byte[] 131072
    $timer=[Diagnostics.Stopwatch]::StartNew()
    try {
        while (($n=$inputStream.Read($buf,0,$buf.Length)) -gt 0) {
            $output.Write($buf,0,$n)
            if ($timer.ElapsedMilliseconds -gt 150 -or $output.Position -eq $total) {
                $pct=if ($total -gt 0) {[int](100*$output.Position/$total)} else {-1}
                [Console]::WriteLine((@{percent=$pct;total=$total;downloaded=$output.Position} | ConvertTo-Json -Compress))
                $timer.Restart()
            }
        }
    } finally { $output.Dispose(); $inputStream.Dispose(); $resp.Dispose() }
    if ('sha256:'+(Get-FileHash -LiteralPath $zip).Hash -ne $env:FM_HASH) { throw 'Checksum mismatch' }
    exit 0
}
if ($env:FM_ACTION -ne 'installUpdate') { throw 'Unexpected command' }
$new=Join-Path $stage 'FloatingMic'
$backup=Join-Path $stage 'previous'
try {
    if ('sha256:'+(Get-FileHash -LiteralPath $zip).Hash -ne $env:FM_HASH) { throw 'Checksum mismatch' }
    Expand-Archive -LiteralPath $zip -DestinationPath $stage -Force
    foreach ($name in 'FloatingMic.exe','WebView2Loader.dll','web/renderer.html','web/settings.html','web/model/fa.tzf','web/model/tinyasr.wasm') {
        if (!(Test-Path -LiteralPath (Join-Path $new $name))) { throw 'Incomplete update' }
    }
    $proc=Get-Process -Id $env:FM_PID -ErrorAction SilentlyContinue
    if ($proc -and !$proc.WaitForExit(30000)) {throw 'Application still running'}
    [void][IO.Directory]::CreateDirectory($backup)
    foreach ($name in 'FloatingMic.exe','WebView2Loader.dll','web') {
        Move-Item -LiteralPath (Join-Path $root $name) -Destination $backup
        Move-Item -LiteralPath (Join-Path $new $name) -Destination $root
    }
    Start-Process -FilePath $env:FM_EXE
    Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
} catch {
    foreach ($name in 'FloatingMic.exe','WebView2Loader.dll','web') {
        $old=Join-Path $backup $name
        if (Test-Path -LiteralPath $old) {
            Remove-Item -LiteralPath (Join-Path $root $name) -Recurse -Force -ErrorAction SilentlyContinue
            Move-Item -LiteralPath $old -Destination $root
        }
    }
    Start-Process -FilePath $env:FM_EXE
    throw
}
