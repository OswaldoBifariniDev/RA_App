param(
    [ValidateSet('local', 'lan', 'publico')]
    [string]$Modo = 'local',
    [string]$HostAnalisis,
    [ValidateRange(1, 65535)]
    [int]$Puerto = 3031,
    [string]$DirectorioRegistros,
    [switch]$PrepararUsb
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSHOME 'Modules\Microsoft.PowerShell.Security\Microsoft.PowerShell.Security.psd1') -ErrorAction Stop
$carpetaPrivada = Join-Path $PSScriptRoot '.local'
$carpetaRegistros = if ($DirectorioRegistros) { [IO.Path]::GetFullPath($DirectorioRegistros) } else { $carpetaPrivada }
if ($Modo -eq 'publico' -and !$env:ANALISIS_AUTH_URL) {
    throw 'El acceso público requiere ANALISIS_AUTH_URL para verificar las sesiones.'
}
$salud = $null
try { $salud = Invoke-RestMethod "http://127.0.0.1:$Puerto/health" -TimeoutSec 2 } catch {}
if ($salud -and ($salud.servicio -ne 'riesgora-analisis' -or $salud.version -ne 2 -or $salud.modo -ne $Modo)) {
    throw "El puerto $Puerto está ocupado por otro servicio o una versión anterior. Revisa el proceso antes de reiniciarlo."
}
if (!$salud) {
    New-Item -ItemType Directory -Path $carpetaRegistros -Force | Out-Null
    $nombresEntorno = @('GEMINI_API_KEY', 'GEMINI_MODEL', 'ANALISIS_MODO', 'ANALISIS_HOST', 'ANALISIS_PORT', 'PORT')
    $valoresAnteriores = @{}
    foreach ($nombreEntorno in $nombresEntorno) {
        $valoresAnteriores[$nombreEntorno] = [Environment]::GetEnvironmentVariable($nombreEntorno, 'Process')
    }
    $puntero = [IntPtr]::Zero
    try {
        if (!$env:GEMINI_API_KEY) {
            $archivoClave = Join-Path $carpetaPrivada 'clave_protegida.txt'
            if (!(Test-Path -LiteralPath $archivoClave)) {
                throw 'Configura GEMINI_API_KEY en el servidor o ejecuta configurar_backend.ps1 una vez en esta computadora.'
            }
            $segura = (Get-Content -LiteralPath $archivoClave -Raw).Trim() | ConvertTo-SecureString
            $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
            $env:GEMINI_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero)
        }
        if (!$env:GEMINI_MODEL) { $env:GEMINI_MODEL = 'gemini-3.1-flash-lite' }
        $env:ANALISIS_MODO = $Modo
        $env:ANALISIS_HOST = if ($HostAnalisis) { $HostAnalisis } elseif ($Modo -eq 'local') { '127.0.0.1' } else { '0.0.0.0' }
        $env:ANALISIS_PORT = [string]$Puerto
        $env:PORT = $null
        $node = (Get-Command node.exe -ErrorAction SilentlyContinue).Source
        if (!$node) { $node = Join-Path $env:ProgramFiles 'nodejs\node.exe' }
        if (!(Test-Path -LiteralPath $node)) { throw 'Instala Node.js compatible para iniciar el servicio de análisis.' }
        $procesoAnalisis = Start-Process -FilePath $node -ArgumentList 'server.js' -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $carpetaRegistros 'servicio.log') -RedirectStandardError (Join-Path $carpetaRegistros 'errores.log')
        Set-Content -LiteralPath (Join-Path $carpetaRegistros 'servicio.pid') -Value $procesoAnalisis.Id
    } finally {
        if ($puntero -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
        foreach ($nombreEntorno in $nombresEntorno) {
            [Environment]::SetEnvironmentVariable($nombreEntorno, $valoresAnteriores[$nombreEntorno], 'Process')
        }
    }
    for ($intento = 0; $intento -lt 20; $intento++) {
        try { $salud = Invoke-RestMethod "http://127.0.0.1:$Puerto/health" -TimeoutSec 1; break } catch { Start-Sleep -Milliseconds 250 }
    }
}
if (!$salud -or !$salud.configurado -or $salud.version -ne 2) { throw 'El servicio de análisis no pudo iniciarse correctamente. Revisa el registro privado del servidor.' }
if ($PrepararUsb) {
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $adb = Join-Path $sdk 'platform-tools\adb.exe'
    if (!(Test-Path -LiteralPath $adb)) { throw 'No se encontró ADB para preparar el enlace USB opcional.' }
    $dispositivos = & $adb devices
    foreach ($linea in $dispositivos) {
        if ($linea -match '^(\S+)\s+device\b') {
            & $adb -s $Matches[1] reverse "tcp:$Puerto" "tcp:$Puerto" | Out-Null
            if ($LASTEXITCODE -ne 0) { throw 'No se pudo preparar el enlace USB.' }
        }
    }
}
Write-Output "Servicio de análisis listo en el puerto $Puerto, modo $Modo. La clave permanece en el servidor."
