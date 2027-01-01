# Crea la clave de subida de Google Play para Mis Gastos.
# Corre en tu propia terminal: la contraseña solo la escribes tú y queda en tu carpeta de usuario,
# nunca en el repositorio.
$ErrorActionPreference = 'Stop'
$dir = Join-Path $env:USERPROFILE '.android-keys'
$jks = Join-Path $dir 'misgastos-upload.jks'
$props = Join-Path $dir 'misgastos-upload.properties'
$candidatos = @(
    (Join-Path $env:USERPROFILE '.jdk17\bin\keytool.exe'),
    (Join-Path $env:LOCALAPPDATA 'AndroidToolchain\jdk17\bin\keytool.exe'),
    $(if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' }),
    'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
) | Where-Object { $_ -and (Test-Path $_) }
$keytool = $candidatos | Select-Object -First 1
if (-not $keytool) { Write-Host 'No encontré keytool (Java). Avísale a Claude.' -ForegroundColor Red; exit 1 }

if (Test-Path $jks) { Write-Host "Ya existe $jks. No se creó otra." -ForegroundColor Yellow; exit 0 }
New-Item -ItemType Directory -Force $dir | Out-Null

do {
    $p1 = Read-Host 'Contraseña para la clave (mínimo 8 caracteres)' -AsSecureString
    $p2 = Read-Host 'Repite la contraseña' -AsSecureString
    $a = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p1))
    $b = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p2))
    if ($a -ne $b) { Write-Host 'No coinciden, intenta de nuevo.' -ForegroundColor Red }
    elseif ($a.Length -lt 8) { Write-Host 'Debe tener al menos 8 caracteres.' -ForegroundColor Red }
} until ($a -eq $b -and $a.Length -ge 8)

$env:MG_KS_PASS = $a
& $keytool -genkeypair -v -keystore $jks -alias upload -keyalg RSA -keysize 4096 -validity 10000 `
    -dname 'CN=Mis Gastos, C=CO' -storepass:env MG_KS_PASS -keypass:env MG_KS_PASS | Out-Null
$codigo = $LASTEXITCODE
Remove-Item Env:MG_KS_PASS
if ($codigo -ne 0 -or -not (Test-Path $jks)) { Write-Host 'keytool falló; no se creó la clave.' -ForegroundColor Red; exit 1 }

$esc = $jks.Replace('\', '/')
@"
storeFile=$esc
storePassword=$a
keyAlias=upload
keyPassword=$a
"@ | Set-Content -Encoding ascii $props

Write-Host ''
Write-Host "Listo. Clave creada en $jks" -ForegroundColor Green
Write-Host 'Guarda una copia de esa carpeta (.android-keys) y la contraseña en un lugar seguro.'
