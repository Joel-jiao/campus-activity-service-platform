param(
    [string]$Source = "d:\Code\campus-activity-service-platform\target",
    [string]$Dest = "",
    [switch]$IncludeBackup
)

# ENG-07 evidence archive script: copy target evidence to an external archive directory,
# exclude files containing credential-like content, and generate MANIFEST.sha256 / INDEX.md.
$ErrorActionPreference = "Stop"

if (-not (Test-Path $Source)) {
    throw "source not found: $Source"
}
if ([string]::IsNullOrWhiteSpace($Dest)) {
    $Dest = Join-Path "d:\Code\campus-activity-service-platform-evidence" (Get-Date -Format "yyyyMMdd-HHmmss")
}
New-Item -ItemType Directory -Force -Path $Dest | Out-Null

$patterns = @(
    @{ Name = "token_header"; Regex = 'X-Login-Token\s*[:=]\s*[A-Za-z0-9_\-]{8,}' },
    @{ Name = "login_token_json"; Regex = '"loginToken"\s*:\s*"[^"]{8,}"' },
    @{ Name = "phone_key"; Regex = 'CASP_PHONE_KEY\s*=\s*\S+' },
    @{ Name = "db_password"; Regex = 'CASP_DB_PASSWORD\s*=\s*\S+' },
    @{ Name = "json_password"; Regex = '"password"\s*:\s*"[^"]{4,}"' },
    @{ Name = "app_secret"; Regex = 'AppSecret\s*[:=]\s*[A-Za-z0-9]{8,}' },
    @{ Name = "private_key"; Regex = 'BEGIN (RSA |EC )?PRIVATE KEY' },
    @{ Name = "real_phone"; Regex = '\b(?!1380000)1[3-9]\d{9}\b' }
)

function Test-Sensitive {
    param([string]$Path)
    $ext = [System.IO.Path]::GetExtension($Path).ToLowerInvariant()
    if ($ext -in @(".png", ".jpg", ".jpeg", ".gif", ".webp", ".jar", ".zip", ".xlsx", ".class")) {
        return @()
    }
    $text = Get-Content -Path $Path -Raw -ErrorAction SilentlyContinue
    if ($null -eq $text) {
        return @()
    }
    $hits = @()
    foreach ($p in $patterns) {
        if ($text -match $p.Regex) {
            $hits += $p.Name
        }
    }
    return $hits
}

$items = @()
$dirs = Get-ChildItem -Path $Source -Directory | Where-Object {
    $_.Name -like "*-http" -or ($IncludeBackup -and $_.Name -like "*-backup")
}
foreach ($d in $dirs) {
    $items += Get-ChildItem -Path $d.FullName -File -Recurse
}
$surefire = Join-Path $Source "surefire-reports"
if (Test-Path $surefire) {
    $items += Get-ChildItem -Path $surefire -File -Filter "*.txt"
}
$items += Get-ChildItem -Path $Source -File -Filter "*.log" -ErrorAction SilentlyContinue

$copied = 0
$sensitive = @()
foreach ($f in $items) {
    $rel = $f.FullName.Substring($Source.Length).TrimStart('\')
    $hits = Test-Sensitive -Path $f.FullName
    if ($hits.Count -gt 0) {
        $sensitive += ("{0} :: {1}" -f $rel, ($hits -join ","))
        continue
    }
    $targetPath = Join-Path $Dest $rel
    $parent = Split-Path -Parent $targetPath
    if (-not (Test-Path $parent)) {
        New-Item -ItemType Directory -Force -Path $parent | Out-Null
    }
    Copy-Item -Path $f.FullName -Destination $targetPath -Force
    $copied++
}

if ($sensitive.Count -gt 0) {
    $sensitive | Out-File -FilePath (Join-Path $Dest "SENSITIVE.txt") -Encoding UTF8
}

$manifest = @()
$copiedFiles = Get-ChildItem -Path $Dest -File -Recurse | Where-Object {
    $_.Name -ne "MANIFEST.sha256" -and $_.Name -ne "INDEX.md" -and $_.Name -ne "SENSITIVE.txt"
}
foreach ($cf in $copiedFiles) {
    $rel = $cf.FullName.Substring($Dest.Length).TrimStart('\')
    $h = (Get-FileHash -Path $cf.FullName -Algorithm SHA256).Hash
    $manifest += ("{0} *{1}" -f $h, $rel)
}
$manifest | Out-File -FilePath (Join-Path $Dest "MANIFEST.sha256") -Encoding ASCII

$index = @()
$index += "# Evidence Archive Index"
$index += ""
$index += "- Archived at: " + (Get-Date -Format "yyyy-MM-dd HH:mm:ss")
$index += "- Source: " + $Source
$index += "- Dest: " + $Dest
$index += "- Copied files: " + $copied
$index += "- Sensitive excluded: " + $sensitive.Count
$index += "- Include backup: " + [bool]$IncludeBackup
$index += ""
$index += "| File | SHA256 |"
$index += "| --- | --- |"
foreach ($line in $manifest) {
    $parts = $line -split ' \*', 2
    $index += ("| {0} | {1} |" -f $parts[1], $parts[0])
}
$index | Out-File -FilePath (Join-Path $Dest "INDEX.md") -Encoding UTF8

Write-Output ("ARCHIVE_DEST=" + $Dest)
Write-Output ("COPIED_FILES=" + $copied)
Write-Output ("SENSITIVE_FILES=" + $sensitive.Count)
