[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
  $t.Wait(-1) | Out-Null
  $t.Result
}
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
[void][Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])

$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$cmdFile = Join-Path $dir 'yandexlyrics-cmd.txt'
$coverKeys = @{}
$coverFiles = @{}
$coverSeq = 0

function Save-Cover($props, $app) {
  # Сохраняет обложку трека в квадратный PNG 256x256 рядом с конфигом.
  try {
    if ($props.Thumbnail -eq $null) { return '' }
    $stream = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    $net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $ms = New-Object System.IO.MemoryStream
    $net.CopyTo($ms)
    $ms.Position = 0
    $img = [System.Drawing.Image]::FromStream($ms)
    $bmp = New-Object System.Drawing.Bitmap 256, 256
    $gr = [System.Drawing.Graphics]::FromImage($bmp)
    $gr.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $side = [Math]::Min($img.Width, $img.Height)
    $sx = [int](($img.Width - $side) / 2); $sy = [int](($img.Height - $side) / 2)
    $dst = New-Object System.Drawing.Rectangle 0, 0, 256, 256
    $gr.DrawImage($img, $dst, $sx, $sy, $side, $side, [System.Drawing.GraphicsUnit]::Pixel)
    $script:coverSeq++
    $name = 'yandexlyrics-cover-' + $script:coverSeq + '.png'
    $bmp.Save((Join-Path $dir $name), [System.Drawing.Imaging.ImageFormat]::Png)
    $gr.Dispose(); $bmp.Dispose(); $img.Dispose(); $ms.Dispose(); $net.Dispose()
    if ($coverFiles.ContainsKey($app)) { Remove-Item (Join-Path $dir $coverFiles[$app]) -Force }
    $coverFiles[$app] = $name
    return $name
  } catch { return '' }
}

function Run-Command() {
  if (-not (Test-Path $cmdFile)) { return }
  $raw = Get-Content $cmdFile -Raw -Encoding UTF8
  Remove-Item $cmdFile -Force
  $parts = $raw.Trim().Split('|')
  if ($parts.Count -lt 2) { return }
  $cmd = $parts[0]; $app = $parts[1]
  $arg = 0; if ($parts.Count -ge 3) { [int64]::TryParse($parts[2], [ref]$arg) | Out-Null }
  foreach ($s in $mgr.GetSessions()) {
    if ([string]$s.SourceAppUserModelId -ne $app) { continue }
    try {
      switch ($cmd) {
        'playpause' { [void](Await ($s.TryTogglePlayPauseAsync()) ([bool])) }
        'next'      { [void](Await ($s.TrySkipNextAsync()) ([bool])) }
        'prev'      { [void](Await ($s.TrySkipPreviousAsync()) ([bool])) }
        'seek'      { [void](Await ($s.TryChangePlaybackPositionAsync([int64]($arg * 10000))) ([bool])) }
      }
    } catch {}
    break
  }
}

while ($true) {
  Run-Command
  $out = @()
  foreach ($s in $mgr.GetSessions()) {
    try {
      $app = [string]$s.SourceAppUserModelId
      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $tl = $s.GetTimelineProperties()
      $pb = $s.GetPlaybackInfo()
      $playing = ($pb.PlaybackStatus -eq 'Playing')
      $pos = $tl.Position.TotalMilliseconds
      if ($playing) { $pos += ([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalMilliseconds }
      $key = $app + '|' + [string]$p.Artist + '|' + [string]$p.Title
      if ($coverKeys[$app] -ne $key) {
        $coverKeys[$app] = $key
        [void](Save-Cover $p $app)
      }
      $cover = ''
      if ($coverFiles.ContainsKey($app)) { $cover = $coverFiles[$app] }
      $out += [pscustomobject]@{
        app = $app
        title = [string]$p.Title
        artist = [string]$p.Artist
        pos = [int64]$pos
        dur = [int64]($tl.EndTime.TotalMilliseconds - $tl.StartTime.TotalMilliseconds)
        playing = $playing
        cover = $cover
      }
    } catch {}
  }
  [Console]::Out.WriteLine((ConvertTo-Json -InputObject @($out) -Compress))
  [Console]::Out.Flush()
  Start-Sleep -Milliseconds 250
}
