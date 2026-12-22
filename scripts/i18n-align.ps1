# Rebuild each locale with the exact file layout, key order and comments of values/.
# A missing or duplicate key is an error: never silently fall back to Spanish.
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '..\app\src\main\res'
$names = @('strings.xml', 'strings_grupo1.xml', 'strings_grupo2.xml', 'strings_grupo3.xml')
$languages = @('en', 'fr', 'de', 'it', 'pt', 'gl')
$pattern = '<string\s+[^>]*name="([^"]+)"[^>]*>(.*?)</string>'
$utf8 = New-Object System.Text.UTF8Encoding($false)

$source = @{}
foreach ($file in $names) {
    $text = [IO.File]::ReadAllText((Join-Path $root "values\$file"), $utf8)
    foreach ($match in [regex]::Matches($text, $pattern)) {
        $key = $match.Groups[1].Value
        if ($source.ContainsKey($key)) { throw "Duplicate source key $key" }
        $source[$key] = $file
    }
}

foreach ($lang in $languages) {
    $directory = Join-Path $root "values-$lang"
    $translations = @{}
    $oldFiles = @(Get-ChildItem $directory -Filter '*.xml' -File)
    foreach ($oldFile in $oldFiles) {
        $text = [IO.File]::ReadAllText($oldFile.FullName, $utf8)
        foreach ($match in [regex]::Matches($text, $pattern)) {
            $key = $match.Groups[1].Value
            if ($translations.ContainsKey($key)) { throw "Duplicate $lang key $key" }
            $translations[$key] = $match.Groups[2].Value
        }
    }
    $missing = @($source.Keys | Where-Object { !$translations.ContainsKey($_) })
    $extra = @($translations.Keys | Where-Object { !$source.ContainsKey($_) })
    if ($missing.Count -or $extra.Count) {
        throw "$lang missing: $($missing -join ', '); extra: $($extra -join ', ')"
    }
    # Validate all languages before removing any of the original files.
    $outputs = @{}
    foreach ($file in $names) {
        $text = [IO.File]::ReadAllText((Join-Path $root "values\$file"), $utf8)
        $outputs[$file] = [regex]::Replace($text, $pattern, [Text.RegularExpressions.MatchEvaluator] {
            param($match)
            $key = $match.Groups[1].Value
            return $match.Value.Substring(0, $match.Groups[2].Index - $match.Index) +
                $translations[$key] + '</string>'
        })
    }
    foreach ($file in $names) {
        [IO.File]::WriteAllText((Join-Path $directory $file), $outputs[$file], $utf8)
    }
    foreach ($oldFile in $oldFiles) {
        if ($oldFile.Name -notin $names) { Remove-Item -LiteralPath $oldFile.FullName }
    }
    Write-Output "$lang : $($translations.Count) keys in the same four files and order"
}
