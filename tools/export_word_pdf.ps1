param([Parameter(Mandatory=$true)][string]$InputPath,
      [Parameter(Mandatory=$true)][string]$OutputPath)
$ErrorActionPreference='Stop'
$documentPath=(Resolve-Path -LiteralPath $InputPath).Path
$pdfPath=[IO.Path]::GetFullPath($OutputPath)
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $pdfPath) | Out-Null
$word=$null
$document=$null
try {
    $word=New-Object -ComObject Word.Application
    $word.Visible=$false
    $word.DisplayAlerts=0
    $word.AutomationSecurity=3
    $document=$word.Documents.Open($documentPath,$false,$true)
    $document.ExportAsFixedFormat($pdfPath,17)
    Write-Output ('WORD_PDF_EXPORT_OK: '+$pdfPath)
} finally {
    if($document){$document.Close(0);[Runtime.InteropServices.Marshal]::ReleaseComObject($document) | Out-Null}
    if($word){$word.Quit();[Runtime.InteropServices.Marshal]::ReleaseComObject($word) | Out-Null}
}
