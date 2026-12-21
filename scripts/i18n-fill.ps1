param([Parameter(Mandatory = $true)][ValidateSet('en', 'fr', 'de', 'it', 'pt', 'gl')][string]$Language)

$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '..\app\src\main\res'
$source = @{}
$fixed = @{}
Get-ChildItem (Join-Path $root 'values') -Filter 'strings*.xml' | ForEach-Object {
    [xml]$xml = [IO.File]::ReadAllText($_.FullName, [Text.Encoding]::UTF8)
    foreach ($entry in $xml.resources.string) {
        $key = [string]$entry.name
        $source[$key] = [string]$entry.InnerText
        if ($entry.translatable -eq 'false') { $fixed[$key] = $true }
    }
}
$target = Join-Path $root "values-$Language"
$existing = @{}
Get-ChildItem $target -Filter '*.xml' | ForEach-Object {
    [xml]$xml = [IO.File]::ReadAllText($_.FullName, [Text.Encoding]::UTF8)
    foreach ($entry in $xml.resources.string) {
        $key = [string]$entry.name
        if ($existing.ContainsKey($key)) { throw "Duplicate $Language/$key" }
        $existing[$key] = $true
    }
}
$missing = @($source.Keys | Where-Object { !$existing.ContainsKey($_) } | Sort-Object)
$old = Join-Path $target 'auto_completed.xml'
$previous = if (Test-Path $old) {
    @([IO.File]::ReadAllLines($old, [Text.Encoding]::UTF8) |
        Where-Object { $_ -notmatch '^\s*</?resources>\s*$' })
} else { @() }
$client = [Net.WebClient]::new()
$client.Headers.Add('User-Agent', 'Mozilla/5.0')
function Translate([string]$text) {
    $url = 'https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=es&tl=' +
        $Language + '&q=' + [uri]::EscapeDataString($text)
    for ($try = 0; $try -lt 6; $try++) {
        try {
            $bytes = $client.DownloadData($url)
            $result = [Text.Encoding]::UTF8.GetString($bytes) | ConvertFrom-Json
            if ([string]::IsNullOrWhiteSpace([string]$result[0])) {
                throw "Empty translation response for $text"
            }
            return [string]$result[0]
        } catch {
            if ($try -eq 5) { throw }
            Start-Sleep -Seconds ([Math]::Min(20, 2 * ($try + 1)))
        }
    }
}
$out = New-Object System.Collections.Generic.List[string]
$out.Add('<resources>')
foreach ($line in $previous) { $out.Add($line) }
for ($i = 0; $i -lt $missing.Count; $i += 4) {
    $keys = @($missing[$i..([Math]::Min($i + 3, $missing.Count - 1))])
    $texts = @($keys | ForEach-Object { $source[$_] })
    $translated = @(Translate ($texts -join "`n") -split "`n")
    if ($translated.Count -ne $keys.Count) {
        $translated = @($texts | ForEach-Object { Translate $_ })
    }
    for ($j = 0; $j -lt $keys.Count; $j++) {
        $value = if ($fixed.ContainsKey($keys[$j])) { $texts[$j] } else { $translated[$j].Trim() }
        if (!$value) {
            $value = Translate $texts[$j]
            if (!$value) { throw "Empty translation $Language/$($keys[$j]): source=$($texts[$j])" }
        }
        $expected = @([regex]::Matches($texts[$j], '%\d+\$[ds]') | ForEach-Object Value | Sort-Object)
        $actual = @([regex]::Matches($value, '%\d+\$[ds]') | ForEach-Object Value | Sort-Object)
        if (($expected -join ',') -ne ($actual -join ',')) {
            # Translators sometimes change argument markers; retry this string in isolation.
            $value = Translate $texts[$j]
            $actual = @([regex]::Matches($value, '%\d+\$[ds]') | ForEach-Object Value | Sort-Object)
            if (($expected -join ',') -ne ($actual -join ',')) {
                throw "Format arguments changed $Language/$($keys[$j]): $value"
            }
        }
        if ($texts[$j].Contains('\n') -and !$value.Contains('\n')) {
            throw "Newline escape changed $Language/$($keys[$j]): $value"
        }
        $value = $value.Replace('&', '&amp;').Replace('<', '&lt;').Replace('>', '&gt;')
        $value = $value.Replace("'", "\'")
        $out.Add('    <string name="' + $keys[$j] + '">' + $value + '</string>')
    }
    if (($i % 40) -eq 0) { Write-Output "$Language $([Math]::Min($i + 4, $missing.Count))/$($missing.Count)" }
}
$out.Add('</resources>')
$path = Join-Path $target 'auto_completed.xml'
[IO.File]::WriteAllLines($path, $out, [Text.UTF8Encoding]::new($false))
Write-Output "$Language completed $($missing.Count) missing keys"
