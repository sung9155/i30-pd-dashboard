<#
  i30 PD 대시보드 설치 — PowerShell. 사용자는 ZIP 맨 위의 "i30 PD 설치.cmd"(창, gui.ps1)를 더블클릭한다. 이 파일과
  번호 메뉴 "설치.cmd"·"삭제.cmd"·"진단기록.cmd"는 그 옆 files 폴더에 있다(이 파일을 직접 열 필요 없음).
  INSTALL.md 3~5단계(연결 확인 · 설치 · '내 앱' 실행)를 대신 한다. 1~2단계(엔지니어 모드 · Factory Test)는
  차 화면에서 사람이 해야 하므로 안내만 한다. 차(product:pd_kr)가 아닌 기기에는 아무것도 하지 않는다.

  무서명 .exe 가 SmartScreen/백신에 막히던 문제를 없애려고 배치 + PowerShell 로 바꿨다. powershell.exe 는
  Microsoft 서명본이라 SmartScreen 평판 차단이 없고, .cmd 는 파란 차단창 없이 노란 경고 한 번만 뜬다.

  버전: 시작할 때 정식(최신 릴리스, 실차 확인) / 테스트('test' 사전 배포, 실차 검증 전) / 진단 기록 모으기 중 고른다.
  테스트 인자: -AdbPath <adb 경로>  -Channel stable|test  -Yes(확인 모두 예, 대기/프롬프트 생략, 정식)  -Uninstall(두 앱 삭제)
              -Diag(설치하지 않고 진단 기록 파일만 만든다)
              -BootFast(시동 안내 화면 10초 → 1초: 이 차의 순정 SystemUI를 이 PC에서 고쳐 설치) -BootFastRemove(순정으로 되돌리기)
              -UsbStick(차에 꽂을 USB 업데이트 메모리 만들기: -Channel 릴리스의 번들을 USB 메모리에, 차·adb 안 씀. 아래 UsbStickMake)
              -Launch dash|hub(설치된 계기판·'내 앱'을 차 화면에 띄우기만: 아이콘·바로가기가 사라졌을 때. 아래 $LaunchApps)
              -Launch back(이전 버전으로: 차에 남은 바로 전 계기판 APK를 pm install -r -d. 아래 '이전 버전으로')
              -Fonts(글꼴 팩도 넣기: 묻지 않고 예. 설치는 차 /sdcard, -UsbStick은 USB 메모리. 아래 FontPackGet)
              시험용: -JavaPath <java.exe> -ToolDir <도구 폴더(다운로드 생략)>
  새 설치기: 시작할 때 이 설치기가 나온 릴리스($InstallerChannel: 정식 = 최신 릴리스, 테스트 = 'test')의 설치기 ZIP이 더 새것이면
             묻고 ZIP을 푼 폴더의 파일을 바꾼 뒤 같은 인자로 다시 시작한다. 시험용: I30PD_API(릴리스 API 주소, 가짜 서버)
  -Migrate: 옛 구조(모든 파일이 한 폴더)를 files 폴더로 정리만 하고 끝낸다(아래 '옛 구조 정리', "i30 PD 설치.cmd"가 부른다).
  창 설치기(gui.ps1)용: -Gui  번호·Enter를 묻지 않고(-Channel이 없으면 정식) 차를 스스로 기다리며, 줄 단위로 찍고 아래 상태 줄을 낸다.
              @@STEP <제목>  @@WAIT <초> <안내>  @@ASK <질문>(표준 입력에서 y/n 한 줄을 읽음)  @@FILE <경로>  @@DONE ok|fail <내용>
              새 설치기는 창의 [업데이트]가 맡는다: -CheckUpdate(더 새것이면 '@@UPDATE <버전>' 한 줄) · -Gui -Update(묻지 않고 바꾼 뒤
              '@@OPEN <새 i30 PD 설치.cmd>'). -Gui일 때 시작할 때의 새 설치기 확인은 건너뛴다.
#>
param([string]$AdbPath, [string]$ApkBase, [string]$Channel, [switch]$Yes, [switch]$Uninstall, [switch]$Diag,
      [switch]$BootFast, [switch]$BootFastRemove, [string]$JavaPath, [string]$ToolDir, [switch]$UsbStick, [switch]$Fonts,
      [switch]$Gui, [switch]$CheckUpdate, [switch]$Update, [switch]$Migrate,
      [string]$Launch)   # no [ValidateSet]: GetNewClosure (the push progress) re-checks it and an empty -Launch fails there

# 'Continue' (not 'Stop'): adb writes its progress to stderr, and under 'Stop' a native
# command's stderr turns into a terminating error (NativeCommandError) that aborts the
# script mid-install. Cmdlets that need try/catch get -ErrorAction Stop explicitly.
$ErrorActionPreference = 'Continue'
$Bound = @{} + $PSBoundParameters   # 새 설치기로 다시 시작할 때 같은 인자를 넘긴다
# 한글이 두 번씩 찍히던 문제(2026-11-04 사진, Windows 터미널): Invoke-WebRequest의 진행률 상자가 창 위쪽을 덮었다가
# 원래 글자를 다시 써 넣을 때, 2칸 글자(한글)의 오른쪽 반 칸이 글자로 한 번 더 그려진다. 진행률 상자를 띄우지 않는다
# (받는 중 안내는 이 스크립트가 직접 찍고, PowerShell 5.1에서는 받기도 훨씬 빨라진다).
$ProgressPreference = 'SilentlyContinue'
try { [Console]::OutputEncoding = [Text.Encoding]::UTF8 } catch {}
# 긴 한글 줄이 겹쳐 찍히던 문제: UTF-8 코드 페이지의 구형 Windows 콘솔은 창 끝에서 줄을 넘길 때 한글(2칸)을 1칸으로 세어,
# 넘어간 부분을 앞 글자 위에 겹쳐 찍고 다음 줄까지 밀어 겹친다(2026-11-03 Windows 10 PC 사진, 노란 경고 두 줄).
# 그래서 이 스크립트의 Write-Host는 모두 아래를 거친다. 창 폭보다 긴 줄은 화면 칸(한글·기호 2칸)으로 세어 띄어쓰기에서
# 직접 나눈 뒤 찍으므로 콘솔이 줄을 넘길 일이 없다. -NoNewline(진행 표시)은 그대로 넘긴다.
function CellWidth([char]$ch){
  $n = [int]$ch
  if($n -eq 0xB7){ return 2 }   # 가운뎃점: 한국어 콘솔 글꼴에서 2칸
  if($n -lt 0x1100){ return 1 }
  if($n -le 0x115F -or ($n -ge 0x2010 -and $n -le 0x2BFF) -or ($n -ge 0x2E80 -and $n -le 0xA4CF) -or ($n -ge 0xAC00 -and $n -le 0xD7A3) -or
     ($n -ge 0xF900 -and $n -le 0xFAFF) -or ($n -ge 0xFE30 -and $n -le 0xFE4F) -or ($n -ge 0xFF00 -and $n -le 0xFF60) -or ($n -ge 0xFFE0 -and $n -le 0xFFE6)){ return 2 }
  return 1
}
function Fit([string]$m, [int]$max = 0){
  if($Gui){ return ,@($m) }   # 창 설치기가 줄을 직접 나눈다
  if($max -le 0){ $max = 78; try { $w = [Console]::WindowWidth; if($w -ge 40){ $max = $w - 2 } } catch {} }
  $out = New-Object System.Collections.Generic.List[string]
  $indent = ''; if($m -match '^( +)'){ $indent = $Matches[1] + '  ' }   # 이어지는 줄은 원래 들여쓰기 + 2칸
  $line = ''; $cells = 0; $space = -1
  foreach($ch in $m.ToCharArray()){
    $cw = CellWidth $ch
    if($cells + $cw -gt $max -and $line.Length -gt $indent.Length){
      if($space -gt $indent.Length){ $out.Add($line.Substring(0, $space)); $line = $indent + $line.Substring($space + 1) }
      else { $out.Add($line); $line = $indent }
      $cells = 0; foreach($c in $line.ToCharArray()){ $cells += CellWidth $c }
      $space = $line.LastIndexOf(' '); if($space -le $indent.Length){ $space = -1 }
    }
    if($ch -eq ' ' -and $line.Length -gt $indent.Length){ $space = $line.Length }
    $line += $ch; $cells += $cw
  }
  $out.Add($line)
  return ,$out.ToArray()
}
function Write-Host {
  param([Parameter(Position=0)][object]$Object = '', [ConsoleColor]$ForegroundColor, [switch]$NoNewline)
  $p = @{}; if($PSBoundParameters.ContainsKey('ForegroundColor')){ $p['ForegroundColor'] = $ForegroundColor }
  if($NoNewline){ Microsoft.PowerShell.Utility\Write-Host $Object -NoNewline @p; return }
  foreach($part in ([string]$Object -split "`r?`n")){ foreach($l in (Fit $part)){ Microsoft.PowerShell.Utility\Write-Host $l @p } }
}
$ROOT = Split-Path -Parent $MyInvocation.MyCommand.Path

# --- 옛 구조 정리 ----------------------------------------------------------------------
# ZIP(i30pd-installer-windows.zip) 맨 위: "i30 PD 설치.cmd"(창), install.ps1·설치.cmd(옛 설치기 업데이트용), files\(이 파일이 있는 곳 = $ROOT,
# 그 위 = $TOP). 2026-11-27b~11-29 설치기는 스스로 업데이트할 때 ZIP 전체를 %LOCALAPPDATA%\i30pd-installer\update\new에 풀지만 맨 위
# install.ps1·설치.cmd가 있어야 쓰고 맨 위 파일만 덮어쓴 뒤, 콘솔은 맨 위 install.ps1을 다시 실행하고 창은 옛 창 설치기.cmd(옛 gui.ps1)를
# 다시 연다(옛 창은 뜨자마자 맨 위 install.ps1 -CheckUpdate를 부른다). 그래서 맨 위 install.ps1(= 이 파일)은 옆에 "i30 PD 설치.cmd"가 있으면:
#   1) update\new의 files\를 가져온다(그 install.ps1이 나와 같을 때만, 같은 릴리스) 2) 맨 위의 옛 파일·업데이트용 두 파일을 지우고 받아 둔
#   platform-tools는 files\로 옮긴다 3) 옛 창이 부른 것이면 새 창("i30 PD 설치.cmd")을 열고 옛 창을 닫는다, 아니면 files\install.ps1로 이어 간다.
# 맨 위 두 파일은 새 구조에서도 첫 실행 때 지운다(아래 $TOP 다음). 사람이 둔 APK·adb.exe는 두고 맨 위에서도 찾는다.
# 돌고 있는 .cmd(설치.cmd 등)는 지우지 않는다: cmd는 이 PowerShell이 끝나면 같은 자리에서 다음 줄(echo. · pause)을 읽는다(지우면 '배치 파일을
# 찾을 수 없습니다'와 종료 코드 1). 맨 끝에 자기를 지우는 줄을 붙여, pause 뒤 (goto)로 배치에서 빠져나와 지우고 종료 코드를 그대로 돌려준다.
function Parents(){ $o = @(); try { $id = $PID; for($i = 0; $i -lt 6 -and $id; $i++){ $p = Get-CimInstance Win32_Process -Filter "ProcessId=$id" -ErrorAction Stop; if($i){ $o += $p }; $id = $p.ParentProcessId } } catch {}; return $o }
function RemoveOurs($dir, $names){
  $cmdLine = [string](@(Parents) | Where-Object { $_.Name -eq 'cmd.exe' } | Select-Object -First 1).CommandLine
  foreach($n in $names){   # 자기 지우기 줄은 번호 메뉴만: 창 설치기.cmd는 한 줄 + exit /b라 돌고 있어도 지워도 된다(붙여도 읽지 않는다)
    $s = Join-Path $dir $n; if(-not (Test-Path -LiteralPath $s)){ continue }
    if(@('설치.cmd','삭제.cmd','진단기록.cmd') -contains $n -and $cmdLine -like "*\$n*"){ [IO.File]::AppendAllText($s, "`r`n(goto) 2>nul & del `"%~f0`" & cmd /c exit %errorlevel%`r`n"); continue }
    Remove-Item -Recurse -Force -LiteralPath $s -ErrorAction SilentlyContinue
  }
}
if((Split-Path -Leaf $ROOT) -ne 'files' -and (Test-Path -LiteralPath (Join-Path $ROOT 'i30 PD 설치.cmd'))){
  $files = Join-Path $ROOT 'files'; $new = Join-Path $env:LOCALAPPDATA 'i30pd-installer\update\new'
  $me = $MyInvocation.MyCommand.Path
  if((Test-Path -LiteralPath (Join-Path $new 'files\install.ps1')) -and (Test-Path -LiteralPath (Join-Path $new 'install.ps1')) -and
     (Get-FileHash -LiteralPath (Join-Path $new 'install.ps1')).Hash -eq (Get-FileHash -LiteralPath $me).Hash){
    New-Item -ItemType Directory -Force -Path $files | Out-Null
    Copy-Item -Path (Join-Path $new 'files\*') -Destination $files -Recurse -Force
  }
  if(Test-Path -LiteralPath (Join-Path $files 'install.ps1')){
    $pt = Join-Path $ROOT 'platform-tools'
    if(Test-Path -LiteralPath $pt){ Remove-Item -Recurse -Force -LiteralPath (Join-Path $files 'platform-tools') -ErrorAction SilentlyContinue; Move-Item -LiteralPath $pt -Destination $files -Force }
    RemoveOurs $ROOT @('gui.ps1','삭제.cmd','진단기록.cmd','알수없는장치_해결.pdf','창 설치기.cmd','설치.cmd','install.ps1')   # install.ps1 = 나(다 읽어 둠)
    if($Migrate){ exit 0 }
    $oldWin = @(Parents)[0]   # 바로 위 부모가 이 폴더의 옛 gui.ps1을 돌리는 PowerShell일 때만(옛 창은 install.ps1을 직접 띄운다)
    if(-not $oldWin -or $oldWin.Name -ne 'powershell.exe' -or [string]$oldWin.CommandLine -notlike ('*' + (Join-Path $ROOT 'gui.ps1') + '*')){ $oldWin = $null }
    if($oldWin){   # 옛 창이 부른 것: 새 창을 열고 옛 창을 닫는다
      Start-Process -FilePath (Join-Path $ROOT 'i30 PD 설치.cmd') -WorkingDirectory $ROOT
      try { Stop-Process -Id $oldWin.ProcessId -Force -ErrorAction Stop } catch {}
      exit 0
    }
    Write-Host "설치기 파일을 files 폴더로 정리했습니다. 다음부터는 'i30 PD 설치'를 더블클릭하세요." -ForegroundColor Yellow
    $argv = @(); foreach($k in $Bound.Keys){ if($Bound[$k] -is [switch]){ if($Bound[$k]){ $argv += "-$k" } } else { $argv += "-$k"; $argv += [string]$Bound[$k] } }
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $files 'install.ps1') @argv
    exit $LASTEXITCODE
  }
}
if($Migrate){ exit 0 }
$TOP = $(if((Split-Path -Leaf $ROOT) -eq 'files'){ Split-Path -Parent $ROOT } else { $ROOT })   # ZIP을 푼 폴더
if($TOP -ne $ROOT -and ((Test-Path -LiteralPath (Join-Path $TOP 'install.ps1')) -or (Test-Path -LiteralPath (Join-Path $TOP '설치.cmd')) -or (Test-Path -LiteralPath (Join-Path $TOP '창 설치기.cmd'))) -and (Test-Path -LiteralPath (Join-Path $TOP 'i30 PD 설치.cmd'))){ RemoveOurs $TOP @('install.ps1','설치.cmd','창 설치기.cmd') }   # 옛 설치기 업데이트용 두 파일(과 2026-11-29c가 남긴 창 설치기.cmd): 첫 실행 때 지운다
$InstallerVersion = '2027-01-02'   # 화면 맨 위에 찍혀, 스크린샷만으로 옛 설치기인지 알 수 있다. 고칠 때마다 올린다.
$InstallerChannel = 'stable'   # 이 설치기가 나온 곳: stable = 최신 정식 릴리스, test = 'test' 사전 배포. ZIP을 만들 때 scripts/release.py installers가 적는다.
$VerifiedBuild = 'eng.vmadmin.20260114.084130'   # 블루링크 D-Audio Plus(HYUNDAIA) — 실차 설치 확인
# 비블루링크 D-Audio Plus LOW(HYUNDAILOWI, device daudiopluslow_*): 2026-01-14 펌웨어 비교상 USB 설정·차량 데이터 데몬이
# 위와 같고, 2026-10-31 실차 설치·동작 확인(다른 LOW 차 한 대는 USB "장치 설명자 요청 실패" — 그 차 포트·배선 문제로 봄).
$LowBuild = 'eng.vmadmin.20260114.084725'
$OldBuild = 'eng.vmadmin.20240205.105401'   # 블루링크 D-Audio Plus 2024-02 빌드 — 2026-11-03 같은 차종 실차에서 설치·값 확인
$PT_URL = 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
$USB_URL = 'https://dl.google.com/android/repository/usb_driver_r13-windows.zip'
# APK를 폴더에서 못 찾으면 공개 배포 레포에서 받는다: 정식 = 최신 릴리스, 테스트 = 'test' 사전 배포(덮어쓰며 갱신).
$Releases = 'https://github.com/sung9155/i30-pd-dashboard/releases'
$Api = $(if($env:I30PD_API){ $env:I30PD_API.TrimEnd('/') } else { 'https://api.github.com/repos/sung9155/i30-pd-dashboard/releases' })   # I30PD_API: 시험용
$Apps = @(
  [pscustomobject]@{ apk='dashboard-i30pd-platform.apk'; pkg='com.veloster.dashboard'; name='대시보드' },
  [pscustomobject]@{ apk='myapps-i30pd-platform.apk';   pkg='com.veloster.carplayhub'; name="'내 앱'" }
)
# -Launch: 띄울 앱의 시작 화면(두 앱 매니페스트의 MAIN/LAUNCHER). 계기판은 열리면 플로팅을 닫고(onResume) 나가면 켜 둔 플로팅을
# 다시 띄운다(onPause FloatService.startIfOn) — 그냥 띄우면 플로팅 설정은 그대로다. 전체 메뉴 아이콘은 넣지 않는다(owner 12-05).
$PrevTmp = '/data/local/tmp/i30pd-prev.apk'; $PrevNew = '/data/local/tmp/i30pd-prev.new'; $PrevCar = '/data/data/com.veloster.dashboard/files/bt-prev/prev.apk'
$LaunchApps = @{ dash = @('com.veloster.dashboard', '.DashboardActivity', '계기판'); hub = @('com.veloster.carplayhub', '.HubActivity', "'내 앱'") }
function LaunchArgs([string]$w){ $a = $LaunchApps[$w]; return @('shell', 'am', 'start', '-n', "$($a[0])/$($a[1])") }
$script:adbExe = $null
# --- 시동 안내 화면 1초 (SystemUI 패치) -------------------------------------------------------------------------
# 순정 SystemUI는 현대 코드라 고친 APK를 배포하지 않는다. 이 PC가 이 차의 원본을 받아, 해시가 확인된 빌드일 때만 그 자리에서
# 고쳐(우리 빌더: 공개 릴리스 i30pd-consent-fast.jar) 설치하고, 원본과 결과는 끝나면 PC에서 지운다. 도구는 해시 고정.
$SysUiKnown = @{ 'V141' = @('9a5f71ba436c368ff98a14b6a1c978a593644e30ae5b51df2cb03e7537eb0f82','2b4a2b62d9e24993f8f8dafd4dc876520b92c25a83b51309699db97b4fab7662') }
$SysUiBoot = 'core','core-junit','bouncycastle','ext','framework','telephony-common','mms-common','android.policy','services','apache-xml','automotive'
$BootTools = @(
  @{ f='baksmali.jar'; u='https://bitbucket.org/JesusFreke/smali/downloads/baksmali-2.5.2.jar'; h='d3116248cce4f82ec5a31eb7f95ee75daff42ddf6eed0ab573973dc53fbad2e5' },
  @{ f='smali.jar'; u='https://bitbucket.org/JesusFreke/smali/downloads/smali-2.5.2.jar'; h='9544299578b16f771d8aa8eaefe0d3718ca03478c16f3c356f2fcf1366bfb116' },
  @{ f='apksig.jar'; u='https://dl.google.com/dl/android/maven2/com/android/tools/build/apksig/8.3.0/apksig-8.3.0.jar'; h='468ee1852fa12461c6629608fe47be70e50f60be7c4744bb7f62ca48e85c0a6c' },
  # 공개 AOSP 4.2.2 테스트 키: 이 차의 SystemUI가 이 키로 서명돼 있어 업데이트로 설치된다(googlesource는 base64 텍스트로 준다)
  @{ f='platform.pk8'; u='https://android.googlesource.com/platform/build/+/android-4.2.2_r1/target/product/security/platform.pk8?format=TEXT'; h='1ad8ef556870edb70f69a9d3c112544c07de5162ba440d84d33f8bb0c5962875'; b64=$true },
  @{ f='platform.x509.pem'; u='https://android.googlesource.com/platform/build/+/android-4.2.2_r1/target/product/security/platform.x509.pem?format=TEXT'; h='9837de028f460c35cc8d3fa45f14eecce30f6fbfe4b93d399aef1acb80c20d14'; b64=$true })
$JreUrl = 'https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jre_x64_windows_hotspot_17.0.21.1_2.zip'
$JreSha = '739d8f2fd286dc2736d55cc8c9260980baefd275ad48cda242335bb0f08e0795'
$BuilderJar = 'i30pd-consent-fast.jar'
# 차에 깔린 두 앱의 버전 한 줄. 1.5-i18n = 릴리스 이름을 넣기 전(v1.16.0까지)의 대시보드.
function Versions {
  ($Apps | ForEach-Object {
    $n = if([string](Adb '-s' $serial 'shell' 'dumpsys' 'package' $_.pkg) -match 'versionName=(\S+)'){ $Matches[1] } else { '없음' }
    "$($_.name) " + $(if($n -eq '1.5-i18n'){ 'v1.16.0 이하' } else { $n })
  }) -join ' · '
}
$LogDir = Join-Path $env:LOCALAPPDATA 'i30pd-installer'
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null
$Log = Join-Path $LogDir ("install_{0}.log" -f (Get-Date -Format yyyyMMdd_HHmmss))

# 기록 파일에 PC 사용자 폴더 이름과 PC 이름은 쓰지 않는다(보내 달라고 하는 파일). 나머지는 그대로: 원인을 찾는 데 쓴다.
function MaskPc([string]$t){
  if($env:USERPROFILE){ foreach($p in $env:USERPROFILE, $env:USERPROFILE.Replace('\','/')){ $t = $t -replace ('(?i)' + [regex]::Escape($p) + '(?![^\\/\s"''])'),'%USERPROFILE%' } }
  $t = $t -replace '(?i)\b([A-Z]:[\\/]+Users[\\/]+)[^\\/\s"''<>|:*?]+(?=[\\/])','$1<사용자>'   # 짧은 이름(KIM~1)·다른 계정
  if("$env:COMPUTERNAME".Length -ge 3){ $t = $t -replace ('(?i)(?<![A-Za-z0-9-])' + [regex]::Escape($env:COMPUTERNAME) + '(?![A-Za-z0-9-])'),'<PC>' }
  return $t
}
function Log($m){ Add-Content -LiteralPath $Log -Value (MaskPc $m) -Encoding UTF8 }   # 기록 파일에만 (문제 제보용)
function Note($m,[string]$c='Gray'){ Write-Host $m -ForegroundColor $c; Log $m }
function Head($m){ $t = Get-Date -Format HH:mm:ss; Write-Host ''; if($Gui){ Write-Host "@@STEP $m" }; Write-Host "$m   [$t]" -ForegroundColor Cyan; Log "== $m == $t" }
# --- 인터넷 탓인 실패 (2027-01-02): 기록을 보내 달라고 하지 않고 [다시 시도]를 묻는다. 자세한 오류는 기록 파일에만 ---
# 답을 받지 못한 실패(이름 풀이 · 연결 · 시간 초과 · 끊김 · TLS)의 짧은 안내. 그 밖(404 등 HTTP 오류, 파일, 디스크)은 $null.
# 인터넷이 되는지는 Windows가 이미 아는 상태(NLM)를 읽는다: 따로 접속해 보지 않는다. 실패한 뒤 안내 글을 고를 때만 쓴다.
function NetText($err,[string]$url){
  $net = $false
  for($x = $err.Exception; $x; $x = $x.InnerException){
    if($x -is [IO.FileNotFoundException] -or $x -is [IO.DirectoryNotFoundException]){ return $null }
    if($x -is [Net.WebException]){ if($x.Response -or $x.Status -eq 'ProtocolError'){ return $null }; $net = $true }
    if($x -is [Net.Sockets.SocketException]){ $net = $true }
  }
  if(-not $net){ return $null }
  $on = $true; try { $on = [Activator]::CreateInstance([Type]::GetTypeFromCLSID([Guid]'DCB00C01-570F-4A9B-8D69-199FDBA5723B')).IsConnectedToInternet } catch {}
  if(-not $on){ return '인터넷 연결 안 됨 · Wi-Fi나 랜선 확인' }
  return "$(if($url -match '//([^/]*(?:google|bitbucket)[^/]*)'){ $Matches[1] } else { 'GitHub' }) 연결 안 됨 · 다른 인터넷으로 변경"
}
# 받기($get)를 하고 인터넷 탓으로 실패하면 묻고 다시 한다. 그만두면 그 오류를 그대로 던지고, 부른 쪽의 Die가 짧은 안내로 끝낸다.
$script:NetMsg = $null
function Net([string]$url,[scriptblock]$get,[string]$hint = ''){
  while($true){
    try { return (& $get) } catch {
      $netm = NetText $_ $url; if(-not $netm){ throw }
      Log "다운로드 실패: $url $($_.Exception.Message)"; Note $netm Yellow; if($hint){ Note $hint Gray }
      if($Yes -or -not (Ask '다시 시도할까요?')){ $script:NetMsg = $netm; throw }
    }
  }
}
function Die($m,$code){
  if($script:NetMsg){ Log "ERROR: $m"; Write-Host ''; Write-Host "중단: $($script:NetMsg)" -ForegroundColor Red; if($Gui){ Write-Host "@@DONE fail $($script:NetMsg)" }; exit $code }
  Write-Host ''; Write-Host $m -ForegroundColor Red; Log "ERROR: $m"
  Write-Host "기록 파일: $Log" -ForegroundColor Yellow
  Write-Host '문제를 알릴 때 이 기록 파일을 함께 보내 주세요.' -ForegroundColor Yellow
  if($Gui){ Write-Host "@@FILE $Log"; Write-Host ('@@DONE fail ' + ([string]$m -split "`r?`n")[0]) }
  elseif(-not $Yes){ try { Start-Process explorer.exe "/select,`"$Log`"" } catch {} }
  exit $code
}
function Done([string]$m = ''){ if($Gui){ Write-Host (("@@DONE ok $m").TrimEnd()) }; exit 0 }   # 창 설치기: 완료 칸에 $m
function Cancel(){ Note '사용자 취소.' Yellow; if($Gui){ Write-Host '@@DONE fail 사용자 취소' }; exit 1 }
function UsbOffNote(){
  Note 'USB 디버깅 끄기: 시동을 껐다 켜면 저절로 꺼집니다 (계기판 ''시동 때 USB 디버깅 켜기''가 꺼져 있을 때). 바로 끄려면 Factory Test에서  0A 01 → 65 00 → 0A 02' Gray
  Note "  (또는 '내 앱' → USB 디버깅 → OFF). 끄면 노트북 연결이 끊깁니다." Gray
}
# 진단 기록에서 사람을 가릴 수 있는 것: MAC 주소, 휴대폰 번호, 메일 주소, adb 기기 번호, 경로 속 Windows 사용자 이름.
function Mask([string]$t){
  $t = $t -replace '\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b','<MAC>'
  $t = $t -replace '(?<![\d.])(?:\+?82[-. ]?1|01)[016789][-. ]?\d{3,4}[-. ]?\d{4}(?![\d.])','<전화번호>'   # Report.mask와 같은 식(+82 10 …도)
  $t = $t -replace '[\w.+-]+@[\w-]+(?:\.[\w-]+)+','<메일>'
  if($serial){ $t = $t.Replace($serial,'<기기번호>') }
  if($env:USERPROFILE){ $t = $t.Replace($env:USERPROFILE,'%USERPROFILE%') }
  return $t
}
# -Gui: 창 설치기가 예/아니오 창을 띄우고 답 한 줄(y/n)을 표준 입력으로 보낸다. 답이 없으면(창이 닫힘) 아니오.
# 답 앞의 ASCII 아닌 글자는 뗀다: 콘솔 입력 인코딩이 UTF-8인 Windows에서 BOM이 붙어 '예'가 '아니오'로 읽힌 일이 있다(원작 a2f08a1).
function Ask($m){
  if($Gui){ Write-Host "@@ASK $m"; $r = (([string][Console]::In.ReadLine()) -replace '^[^\x21-\x7E]+', '').Trim(); Log "$m → $r"; return ($r -match '^[Yy]') }
  if($Yes){ return $true }; $r = Read-Host "$m [Y/n]"; return ($r -eq '' -or $r -match '^[Yy]') }
function Adb([Parameter(ValueFromRemainingArguments=$true)]$a){
  $o = & $script:adbExe @a 2>&1 | Out-String
  Log ("> adb " + ($a -join ' ') + "`n" + $o)
  return $o
}
# 오래 걸릴 수 있는 adb(전송·설치)는 제한 시간 안에서 돌리고, 기다리는 동안 경과 초를 같은 줄에 찍는다:
# 멈춘 화면의 스크린샷만 봐도 어느 단계에서 몇 초째 멈췄는지 보이게. 시간 초과면 $null.
# 진행 바: 콘솔은 영문·숫자만 든 줄을 `r로 고쳐 찍는다(한글이 든 줄을 다시 쓰면 2칸 글자가 깨진다, 위 Fit 참고).
# 창 설치기는 @@PROG <0..100|-1> <안내>(-1 = 얼마나 남았는지 모름: 흐르는 막대), 끝나면 @@PROG off.
function Bar([string]$label,[int]$p){
  if($Gui){ Write-Host "@@PROG $p $label"; return }
  if($p -lt 0){ return }
  $n = [int][math]::Floor([math]::Min(100, $p) / 5); $script:barOn = $true
  Write-Host ("`r    [" + ('#' * $n) + ('-' * (20 - $n)) + ']' + ('{0,4}%' -f $p)) -NoNewline -ForegroundColor Green
}
function BarEnd(){ if($Gui){ Write-Host '@@PROG off' } elseif($script:barOn){ Write-Host ''; $script:barOn = $false } }
# 받기: 받은 바이트로 진행 바를 낸다(Invoke-WebRequest는 진행률 상자 때문에 끔, 위 $ProgressPreference).
function Fetch([string]$url,[string]$dst,[string]$label){
  try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}   # TLS 1.2 on older Windows
  $req = [Net.WebRequest]::Create($url); $req.Timeout = 30000   # file:// too (the tests, a local folder)
  if($req -is [Net.HttpWebRequest]){ $req.UserAgent = 'i30pd-installer'; $req.ReadWriteTimeout = 30000 }
  $res = $req.GetResponse()
  try {
    $len = $res.ContentLength; $in = $res.GetResponseStream(); $out = [IO.File]::Create($dst)
    try {
      $buf = New-Object byte[] 65536; $got = [int64]0; $last = -1
      Bar $label $(if($len -gt 0){ 0 } else { -1 })
      while(($n = $in.Read($buf, 0, $buf.Length)) -gt 0){
        $out.Write($buf, 0, $n); $got += $n
        if($len -gt 0){ $pc = [int][math]::Floor($got * 100 / $len); if($pc -ne $last){ $last = $pc; Bar $label $pc } }
      }
    } finally { $out.Close(); $in.Close() }
  } finally { $res.Close(); BarEnd }
}

# $tick: 1초마다 불러 진행 %(또는 $null)를 받는 블록 — 주면 초 대신 진행 바를 찍는다.
function AdbWait([int]$sec,[string]$what,[string[]]$a,[scriptblock]$tick){
  $out = Join-Path $LogDir 'adb_out.txt'; $err = Join-Path $LogDir 'adb_err.txt'
  $line = ($a | ForEach-Object { if($_ -match '\s'){ '"' + $_ + '"' } else { $_ } }) -join ' '
  Log "> adb $line  (최대 ${sec}초)"
  $p = Start-Process -FilePath $script:adbExe -ArgumentList $line -NoNewWindow -PassThru -RedirectStandardOutput $out -RedirectStandardError $err
  if($Gui){ Write-Host "@@WAIT 0 $what" }
  if($tick){ Write-Host "  $what"; Bar $what 0 } else { Write-Host "  $what " -NoNewline }   # 진행 바 앞에서 줄을 끝낸다
  $t0 = Get-Date; $shown = 0
  while(-not $p.WaitForExit(1000)){
    $s = [int]((Get-Date) - $t0).TotalSeconds
    if($tick){ $pc = & $tick; if($null -ne $pc){ Bar $what ([math]::Min(99, [int]$pc)) } }
    elseif($s -ge $shown + 5){ $shown = $s - $s % 5; Write-Host "${shown}s " -NoNewline -ForegroundColor DarkGray }
    if($s -ge $sec){
      & taskkill.exe /T /F /PID $p.Id *> $null   # 하위 프로세스까지 끝내야 창이 바로 닫힌다
      if($tick){ BarEnd }
      Write-Host "멈춤(${sec}초)" -ForegroundColor Red; Log "  → ${sec}초 넘게 응답 없음, 중단"; return $null
    }
  }
  # "$(...)": an empty file gives '' here, not $null ([string](Get-Content) of an empty file stays $null, so a quiet answer
  # such as 'pm path' of a missing app read as "no answer" — the uninstall said "연결이 끊긴 것 같습니다" for an app that was not there)
  $o = "$(Get-Content -Raw $out -ErrorAction SilentlyContinue)$(Get-Content -Raw $err -ErrorAction SilentlyContinue)"
  $s = [math]::Round(((Get-Date) - $t0).TotalSeconds, 1)
  if($tick){ Bar $what 100; if($Gui){ BarEnd; Write-Host "    (${s}초)" -ForegroundColor DarkGray } else { Write-Host "  (${s}초)" -ForegroundColor DarkGray; $script:barOn = $false } }
  else { Write-Host "(${s}초)" -ForegroundColor DarkGray }
  Log ("$o  (${s}초)")
  return $o
}
# 전송·설치가 멈췄을 때: 멈춘 곳과 할 일, 내비의 설치 로그 끝부분을 화면에 띄우고 끝낸다.
function Stuck($where,$hint){
  Note "멈춘 곳: $where" Red
  Note "  $hint" Yellow
  $lc = AdbWait 15 '내비 설치 로그 읽는 중' @('-s',$serial,'logcat','-d','-t','300','-s','PackageManager:*','PackageParser:*','installd:*','DefContainerService:*','dalvikvm:E')
  if($lc){ Note '  설치 로그(마지막 줄):' DarkGray; ($lc -split "`r?`n" | Where-Object { $_.Trim() } | Select-Object -Last 12) | ForEach-Object { Note "    $_" DarkGray } }
  Die "$where 단계에서 멈췄습니다. 이 화면을 찍어 보내 주시면 원인을 볼 수 있습니다." 1
}

Write-Host ''
try { $Host.UI.RawUI.WindowTitle = "i30 PD 대시보드 — Windows 설치기 $InstallerVersion" } catch {}   # 창 제목이 cmd 경로 대신 이 이름으로
Write-Host $(if($UsbStick){ "  i30 PD USB 업데이트 메모리 만들기   (Windows 설치기 $InstallerVersion)" } elseif($Uninstall){ "  i30 PD 대시보드 삭제   (Windows 설치기 $InstallerVersion)" } elseif($Diag){ "  i30 PD 대시보드 진단 기록   (Windows 설치기 $InstallerVersion)" } else { "  i30 PD 대시보드 설치   (Windows 설치기 $InstallerVersion)" }) -ForegroundColor White
Write-Host '  ----------------------' -ForegroundColor DarkGray
Note '현대자동차 공식 앱이 아닙니다. 순정 시스템에 앱을 설치하는 작업이라 보증/AS 불이익이 있을 수 있고,' Yellow
Note '책임은 본인에게 있습니다. 모든 작업은 정차 · 시동 켠 상태에서 하세요.' Yellow
Note "기록: $Log" DarkGray

# --- 새 설치기 (막지는 않는다) ------------------------------------------------------
# 이 설치기가 나온 릴리스(정식 = 최신 릴리스, 테스트 = 'test')의 Windows ZIP(i30pd-installer-windows.zip)을 받아, 릴리스 정보의 크기·SHA-256과
# 맞고 풀어서 files\install.ps1·설치.cmd가 있을 때만 그 안의 $InstallerVersion과 비교한다. 더 새것이면 묻고, 예면 ZIP을 푼 폴더($TOP)의
# 파일을 같은 자리에 바꾸고 같은 인자로
# 다시 시작한다. 인터넷이 없거나 무엇이든 틀리면 지금 설치기로 계속한다(platform-tools·APK 등 다른 파일은 건드리지 않는다).
function SelfUpdate(){
  if($env:I30PD_UPDATED){ return }   # 방금 바꿔 다시 시작한 것
  if($Gui -and -not $Update){ return }   # 창 설치기: 창의 [업데이트] 단추가 맡는다
  # 창의 [업데이트](-Update): 무엇이든 틀리면 멈춰 창에 알린다. 창이 뜰 때의 확인(-CheckUpdate): 조용히 끝낸다.
  function Skip($m){ if($Update){ Die $m 2 }; if($CheckUpdate){ exit 0 } }
  $ch =$(if($InstallerChannel -eq 'test'){ '테스트' } else { '정식' })
  $up = Join-Path $LogDir 'update'; $zip = Join-Path $up 'installer.zip'; $dir = Join-Path $up 'new'
  try {
    try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}   # TLS 1.2 on older Windows
    $which = $(if($InstallerChannel -eq 'test'){ 'tags/test' } else { 'latest' })
    $r = Invoke-WebRequest -Uri "$Api/$which" -UseBasicParsing -TimeoutSec 8 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop
    $a = @(([Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json).assets | Where-Object { $_.name -eq 'i30pd-installer-windows.zip' })[0]
    if(-not $a){ Log "새 설치기 확인: 릴리스($which)에 Windows 설치기 ZIP 없음"; Skip "릴리스($ch)에 Windows 설치기 ZIP이 없습니다."; return }
    Remove-Item -Recurse -Force -LiteralPath $up -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $up | Out-Null
    Invoke-WebRequest -Uri $a.browser_download_url -OutFile $zip -UseBasicParsing -TimeoutSec 60 -ErrorAction Stop
  } catch { Log "새 설치기 확인 못 함: $($_.Exception.Message)"; $m = NetText $_ $Api
    if($m -and $CheckUpdate){ Write-Host "@@NET $m" }; if($Update){ $script:NetMsg = $m }; Skip "새 설치기를 다운로드하지 못했습니다(인터넷 확인): $($_.Exception.Message)"; return }
  $v = $null; $bad = $null
  try {
    $len = (Get-Item -LiteralPath $zip).Length; $sha = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLower()
    if($len -ne [long]$a.size){ $bad = "크기가 릴리스 정보와 다름($len B)" }
    elseif($a.digest -and $a.digest -ne "sha256:$sha"){ $bad = "SHA-256이 릴리스 정보와 다름($sha)" }
    else {
      Expand-Archive -LiteralPath $zip -DestinationPath $dir -Force -ErrorAction Stop
      $new = Join-Path $dir 'files\install.ps1'
      if(-not (Test-Path -LiteralPath $new) -or -not (Test-Path -LiteralPath (Join-Path $dir 'files\설치.cmd'))){ $bad = 'ZIP에 files\install.ps1·설치.cmd가 없음' }
      elseif([IO.File]::ReadAllText($new) -match "InstallerVersion = '(\d{4}-\d\d-\d\d[^']*)'"){ $v = $Matches[1] }
      else { $bad = 'install.ps1에서 버전을 읽지 못함' }
    }
  } catch { $bad = "ZIP을 풀지 못함($($_.Exception.Message))" }
  if($bad){ Skip "다운로드한 새 설치기($ch)의 확인이 맞지 않아 쓰지 않습니다: $bad"; Note "새 설치기($ch)를 다운로드했지만 확인이 맞지 않아 쓰지 않습니다: $bad. 지금 설치기로 계속합니다." Yellow; return }
  Log "새 설치기 확인($which): $v, 지금 $InstallerVersion"
  if([string]::CompareOrdinal($v, $InstallerVersion) -le 0){ return }
  if($CheckUpdate){ Write-Host "@@UPDATE $v"; exit 0 }
  Note "새 설치기가 나왔습니다: $v ($ch, 지금 쓰는 것 $InstallerVersion)" Yellow
  if(-not $Update -and -not (Ask '새 설치기로 바꾸고 다시 시작할까요? (아니오: 지금 설치기로 계속)')){ Log '새 설치기: 바꾸지 않음'; return }
  try {
    # 내용이 같은 파일은 건드리지 않는다: 설치.cmd는 cmd가 실행 중에도 다음 줄을 다시 읽는다. install.ps1은 이미 다 읽어 둔 상태라 바꿔도 된다.
    $base = (Get-Item -LiteralPath $dir).FullName.TrimEnd('')
    foreach($f in (Get-ChildItem -LiteralPath $dir -File -Recurse)){
      $rel = $f.FullName.Substring($base.Length + 1); if($rel -eq 'install.ps1' -or $rel -eq '설치.cmd'){ continue }   # 맨 위 두 개는 옛 설치기 업데이트용
      $dst = Join-Path $TOP $rel   # ZIP 안 자리 그대로(files\install.ps1 등)
      New-Item -ItemType Directory -Force -Path (Split-Path -Parent $dst) | Out-Null
      if((Test-Path -LiteralPath $dst) -and (Get-FileHash -LiteralPath $dst).Hash -eq (Get-FileHash -LiteralPath $f.FullName).Hash){ continue }
      Copy-Item -LiteralPath $f.FullName -Destination $dst -Force -ErrorAction Stop
    }
  } catch { if($Update){ Die "새 설치기로 바꾸지 못했습니다($($_.Exception.Message))." 2 }; Note "새 설치기($v)로 바꾸지 못했습니다($($_.Exception.Message)). 지금 설치기로 계속합니다." Yellow; return }
  if($Update){   # 창: 새 창 설치기를 열게 알리고 끝낸다(이 창은 닫힌다)
    Note "새 설치기($v)로 바꿨습니다." Green
    $w = Join-Path $TOP 'i30 PD 설치.cmd'; if(Test-Path -LiteralPath $w){ Write-Host "@@OPEN $w" }
    Done '새 설치기를 엽니다.'
  }
  Note "새 설치기($v)로 바꿨습니다. 다시 시작합니다." Green
  $env:I30PD_UPDATED = '1'
  $argv = @(); foreach($k in $Bound.Keys){ if($Bound[$k] -is [switch]){ if($Bound[$k]){ $argv += "-$k" } } else { $argv += "-$k"; $argv += [string]$Bound[$k] } }
  & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $TOP 'files\install.ps1') @argv
  exit $LASTEXITCODE
}
SelfUpdate
if($CheckUpdate){ exit 0 }
if($Update){ Note '이미 최신 설치기입니다.' Green; Done '이미 최신 설치기입니다.' }

# --- 릴리스 정보: 고를 버전의 번호·날짜와 노트 요약 (휴대폰 앱 Flow.describe/summary, 설치.command와 같은 규칙) ---
function CleanMd([string]$t){ $t = [regex]::Replace($t, '\[([^\]]+)\]\([^)]+\)', '$1'); return $t.Replace('**','').Replace('`','') }
function ShortLine([string]$t){
  $i = $t.IndexOf('다. '); if($i -lt 0){ $i = $t.IndexOf('. ') }
  if($i -ge 0){ $t = $t.Substring(0, $i + 2).TrimEnd() }
  if($t.Length -gt 90){ $t = $t.Substring(0, 89) + '…' }
  return $t
}
# 노트를 몇 줄로: 소제목(### 또는 **굵은 줄**)마다 첫 항목의 첫 문장, 설치·서명 절이나 테스트 노트의 지난 기록('> ')에서 멈춘다.
function NotesSummary([string]$body,[int]$heads=6){
  $out = New-Object System.Collections.Generic.List[string]; $n = 0; $want = $false
  foreach($raw in ($body -split "`r?`n")){
    $l = $raw.Trim()
    if($n -gt 0 -and ($l.StartsWith('> ') -or $l.StartsWith('### 설치') -or $l.StartsWith('### 서명'))){ break }
    $h = $null
    if($l.StartsWith('### ')){ $h = $l.Substring(4) } elseif($l.Length -gt 4 -and $l.StartsWith('**') -and $l.EndsWith('**')){ $h = $l.Substring(2, $l.Length - 4) }
    if($h){ if($n -eq $heads){ break }; $n++; $out.Add('■ ' + (CleanMd $h)); $want = $true; continue }
    if($want -and $l.StartsWith('- ')){ $out.Add('   ' + (ShortLine (CleanMd $l.Substring(2)))); $want = $false }
  }
  return ,$out
}
function ReleaseInfo([string]$which,[bool]$test){
  try {
    $r = Invoke-WebRequest -Uri "$Api/$which" -UseBasicParsing -TimeoutSec 8 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop
    $j = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json
    $d = $j.published_at
    if($test){ foreach($a in $j.assets){ if($a.name -eq 'dashboard-i30pd-platform.apk'){ $d = $a.updated_at } } }   # 테스트: APK를 마지막으로 바꾼 날
    $d = $(if($d -is [datetime]){ $d.ToString('yyyy-MM-dd') } else { ([string]$d).Substring(0, 10) })
    $t = $(if($test){ ([string]$j.name -replace '^테스트\s*[—-]\s*', '') + " · 갱신 $d" } else { "$($j.tag_name) · $d" })
    return [pscustomobject]@{ title = $t; lines = (NotesSummary ([string]$j.body)) }
  } catch { Log "릴리스 정보 실패($which): $($_.Exception.Message)"; $script:RelNet = NetText $_ $Api; return $null }
}
function ShowNotes($rel,[string]$url){
  if(-not $rel){ if($script:RelNet){ Note $script:RelNet Yellow }; Note "버전 정보 없음 · 전체 설명: $url" DarkGray; return }
  Head "이번 버전에 들어 있는 것 ($($rel.title))"
  foreach($l in $rel.lines){ Note $l Gray }
  Note "전체 설명: $url" DarkGray
}

# --- 버전 고르기 (-ApkBase 를 주면 그 주소를 그대로 쓴다) ---------------------
if(-not $Uninstall -and -not $Diag -and -not $BootFast -and -not $BootFastRemove -and -not $Launch -and -not $ApkBase){   # -UsbStick: 고른 버전의 노트도 보인다
  $Rel = @{ stable = (ReleaseInfo 'latest' $false); test = (ReleaseInfo 'tags/test' $true) }
  if($Channel -ne 'stable' -and $Channel -ne 'test'){
    if($Yes -or $Gui){ $Channel = 'stable' } else {
      Head '설치할 버전'
      Note ('  1) 정식 (권장)' + $(if($Rel.stable){ " $($Rel.stable.title)" }) + ' — 실차에서 확인된 버전') Gray
      Note ('  2) 테스트' + $(if($Rel.test){ " $($Rel.test.title)" }) + ' — 새 기능, 아직 실차 검증 전. 정식으로 돌아갈 때는 [삭제]한 뒤 정식 설치') Gray
      Note '  3) 진단 기록 모으기 — 설치하지 않고, 문제를 알릴 때 보낼 파일만 만듭니다' Gray
      Note '  4) 시동 안내 화면 10초 → 1초 — 순정 시스템 화면(SystemUI)을 이 PC에서 고쳐 설치합니다 (내비 업데이트 전엔 5번으로 되돌리기)' Gray
      Note '  5) 시동 안내 화면 원래대로 — 4번을 되돌립니다' Gray
      Note '  6) USB 업데이트 메모리 만들기 — 차에 꽂기만 하면 되는 USB 메모리를 만듭니다 (차에 내 앱 1.19 이상 필요)' Gray
      Note '  7) 계기판 띄우기 · 8) 내 앱 띄우기 — 아이콘이 사라졌을 때' Gray
      Note '  9) 이전 버전으로 — 바로 전에 설치돼 있던 계기판으로 되돌립니다' Gray
      $r = (Read-Host '번호를 입력하고 Enter [1]').Trim()
      if($r -eq '7'){ $Launch = 'dash' } elseif($r -eq '8'){ $Launch = 'hub' } elseif($r -eq '9'){ $Launch = 'back' }
      elseif($r -eq '3'){ $Diag = $true } elseif($r -eq '4'){ $BootFast = $true } elseif($r -eq '5'){ $BootFastRemove = $true }
      elseif($r -eq '6'){
        $UsbStick = $true
        $r = (Read-Host ('USB 메모리에 넣을 버전: 1) 정식' + $(if($Rel.stable){ " $($Rel.stable.title)" }) + '  2) 테스트' + $(if($Rel.test){ " $($Rel.test.title)" }) + '  [1]')).Trim()
        $Channel = $(if($r -eq '2'){ 'test' } else { 'stable' })
      }
      else { $Channel = $(if($r -eq '2'){ 'test' } else { 'stable' }) }
    }
  }
  if(-not $Diag -and -not $BootFast -and -not $BootFastRemove -and -not $Launch){
    $ApkBase = $(if($Channel -eq 'test'){ "$Releases/download/test" } else { "$Releases/latest/download" })
    if($Channel -eq 'test'){ Note '버전: 테스트 (실차 검증 전)' Yellow } else { Note '버전: 정식' Green }
    ShowNotes $Rel[$Channel] $(if($Channel -eq 'test'){ "$Releases/tag/test" } else { "$Releases/latest" })
  }
}

# --- 글꼴 팩 (선택, 기본 안 넣음, owner 2026-12-09) ------------------------------------------------------------------------
# 앱에 없는 추가 글꼴 8종(설정 → 글꼴의 '글꼴 팩 필요'). 고른 채널 릴리스의 i30pd-fonts.zip(scripts/fontpack.py)을 받아 크기·SHA-256을
# 릴리스 정보와, 푼 파일을 안의 SHA256SUMS와 맞춰 본다. 차는 /sdcard/i30dashboard/fonts/, USB 메모리는 맨 위 i30dashboard\fonts\.
# 이미 같은 파일이 있으면 건너뛴다. 못 받거나 안 맞으면 알리고 넘어간다(설치·업데이트는 그대로 끝남). 앱이 설치 전에 다시 SHA-256을 본다.
$FontAsk = '글꼴 팩도 넣을까요? (추가 글꼴 8종, 약 13 MB)'
function AskNo($m){   # 기본 아니오: Enter·-Yes = 아니오
  if($Gui){ return (Ask $m) }
  if($Yes){ Log "$m → 아니오(-Yes)"; return $false }; $r = Read-Host "$m [y/N]"; return ($r -match '^[Yy]') }
function FontPackGet(){
  Head '글꼴 팩'
  $which = $(if($Channel -eq 'test'){ 'tags/test' } else { 'latest' })
  $dir = Join-Path $LogDir 'fonts'; Remove-Item -Recurse -Force -LiteralPath $dir -ErrorAction SilentlyContinue; New-Item -ItemType Directory -Force -Path $dir | Out-Null
  try {
    try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}
    $r = Invoke-WebRequest -Uri "$Api/$which" -UseBasicParsing -TimeoutSec 15 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop
    $a = @(([Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json).assets | Where-Object { $_.name -eq 'i30pd-fonts.zip' })[0]
  } catch { Note "글꼴 팩: 릴리스 정보를 다운로드하지 못해 건너뜁니다($($_.Exception.Message))." Yellow; return $null }
  if(-not $a -or -not $a.digest){ Note '글꼴 팩: 이 버전에는 없어 건너뜁니다.' Yellow; return $null }
  $zip = Join-Path $dir 'i30pd-fonts.zip'
  try { Fetch $a.browser_download_url $zip '글꼴 팩 다운로드 중' } catch { Note "글꼴 팩: 다운로드하지 못해 건너뜁니다($($_.Exception.Message))." Yellow; return $null }
  $sha = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLower()
  if((Get-Item -LiteralPath $zip).Length -ne [int64]$a.size -or $a.digest -ne "sha256:$sha"){ Note '글꼴 팩: 다운로드한 파일이 릴리스 정보와 달라 건너뜁니다.' Yellow; return $null }
  try { Expand-Archive -LiteralPath $zip -DestinationPath (Join-Path $dir 'x') -Force -ErrorAction Stop } catch { Note "글꼴 팩: 풀지 못해 건너뜁니다." Yellow; return $null }
  $src = Join-Path $dir 'x\i30dashboard\fonts'; $sums = Join-Path $src 'SHA256SUMS'; $files = @()
  if(Test-Path -LiteralPath $sums){
    foreach($l in [IO.File]::ReadAllLines($sums)){
      if($l -notmatch '^([0-9a-f]{64})  (.+)$'){ continue }
      $f = Join-Path $src $Matches[2]
      if(-not (Test-Path -LiteralPath $f) -or (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash.ToLower() -ne $Matches[1]){ $files = @(); break }
      $files += $Matches[2]
    }
  }
  if(-not $files.Count){ Note '글꼴 팩: 안의 파일이 SHA256SUMS와 달라 건너뜁니다.' Yellow; return $null }
  Note "글꼴 팩 다운로드 완료, 확인함 (SHA-256 $($sha.Substring(0, 12))…)" DarkGray
  return [pscustomobject]@{ src = $src; files = @($files) + 'SHA256SUMS' }
}
function FontPackUsb([string]$root){
  $fp = FontPackGet; if(-not $fp){ return }
  $dst = Join-Path $root 'i30dashboard\fonts'; $n = 0; $skip = 0
  try {
    New-Item -ItemType Directory -Force -Path $dst -ErrorAction Stop | Out-Null
    foreach($f in $fp.files){
      $s = Join-Path $fp.src $f; $d = Join-Path $dst $f; $h = (Get-FileHash -LiteralPath $s -Algorithm SHA256).Hash
      if((Test-Path -LiteralPath $d) -and (Get-FileHash -LiteralPath $d -Algorithm SHA256).Hash -eq $h){ $skip++; continue }
      Copy-Item -LiteralPath $s -Destination $d -Force -ErrorAction Stop
      if((Get-FileHash -LiteralPath $d -Algorithm SHA256).Hash -ne $h){ throw "$f 이(가) 다운로드한 것과 다름" }
      $n++
    }
  } catch { Note "글꼴 팩: USB 메모리에 쓰지 못했습니다($($_.Exception.Message)). 업데이트 파일은 그대로입니다." Yellow; return }
  Note "글꼴 팩: $dst (새로 $n · 이미 있음 $skip)" Green
}
function FontPackCar(){
  $fp = FontPackGet; if(-not $fp){ return }
  $remote = '/sdcard/i30dashboard/fonts'; $have = @{}
  foreach($l in ((Adb '-s' $serial 'shell' 'ls' '-l' "$remote/") -split "`n")){ if($l -match '\s(\d+)\s+\d{4}-\d\d-\d\d \d\d:\d\d (.+?)\s*$'){ $have[$Matches[2]] = [int64]$Matches[1] } }
  $n = 0; $skip = 0
  foreach($f in $fp.files){
    $s = Join-Path $fp.src $f
    if($have[$f] -eq (Get-Item -LiteralPath $s).Length){ $skip++; continue }   # ponytail: 크기만 비교(차에 sha256sum 없음), 다른 내용은 앱이 SHA-256으로 거름
    $o = AdbWait 60 "글꼴 팩 전송 $f" @('-s',$serial,'push',$s,"$remote/$f")
    if($null -eq $o -or $o -match 'error|failed|No such'){ Note "글꼴 팩: $f 전송 실패. 앱은 그대로 씁니다. $("$o".Trim())" Yellow; return }
    $n++
  }
  Note "글꼴 팩: 차 $remote (새로 $n · 이미 있음 $skip). 계기판 → 설정 → 글꼴에서 고르세요." Green
}

# --- USB 업데이트 메모리 만들기 (-UsbStick): 차에 꽂을 USB 메모리. adb도 차 연결도 쓰지 않는다 ------------------------------
# 고른 채널 릴리스의 i30-usb-update.zip(release.py가 업데이트 키로 서명해 올림)을 받아 릴리스 정보의 크기·SHA-256과, 풀어서 manifest의
# APK 크기·SHA-256을 확인한다(서명은 차의 '내 앱'이 확인). 이동식 USB 디스크(BusType USB + Removable Media, 부팅·시스템 디스크 아님)에만
# 맨 위 i30-update 폴더로 넣는다. FAT32면 복사만(다른 파일은 두고 예전 i30-update만 바꿈). 아니면 이름·용량·형식을 보이고 두 번 확인받은 뒤
# diskpart로 MBR + FAT32 하나로 포맷한다: 헤드유닛은 FAT32만 읽는다(같은 세대 i30 N 매뉴얼: FAT12/16/32, NTFS·exFAT 안 됨; 안드로이드
# 4.2 vold도 vfat만). Windows 기본 기능은 32 GB 넘는 FAT32를 만들지 못해 큰 USB는 앞쪽 32000 MB만 쓰고 나머지는 비워 둔다.
# -Yes로는 절대 포맷하지 않는다. 시험용: I30PD_DISKS(가짜 디스크 목록 JSON), I30PD_DISKPART(diskpart 대신 돌릴 가짜 명령).
$UsbMax = 32000   # MB
function UsbDisks(){
  if($env:I30PD_DISKS){ $all = @(Get-Content -Raw -Encoding UTF8 -LiteralPath $env:I30PD_DISKS | ConvertFrom-Json | ForEach-Object { $_ }) }   # 5.1: a JSON array comes out as one object
  else {
    $media = @{}; foreach($d in @(Get-CimInstance Win32_DiskDrive -ErrorAction SilentlyContinue)){ $media[[int]$d.Index] = [string]$d.MediaType }
    $all = @(Get-Disk -ErrorAction SilentlyContinue | ForEach-Object {
      $n = [int]$_.Number
      [pscustomobject]@{ Number = $n; Name = ([string]$_.FriendlyName).Trim(); Size = [int64]$_.Size; Bus = [string]$_.BusType; Media = $media[$n]
        Boot = [bool]$_.IsBoot; System = [bool]$_.IsSystem; Id = [string]$_.UniqueId
        Vols = @(Get-Partition -DiskNumber $n -ErrorAction SilentlyContinue | Where-Object { [string]$_.DriveLetter -match '^[A-Za-z]$' } | ForEach-Object {
          $v = $_ | Get-Volume -ErrorAction SilentlyContinue
          [pscustomobject]@{ Root = "$($_.DriveLetter):\"; Fs = [string]$v.FileSystem; Free = [int64]$v.SizeRemaining } }) }
    })
  }
  # 이동식 USB 메모리만. 내장 디스크, 외장 하드·SSD(Fixed / External hard disk media), 부팅·시스템 디스크는 목록에 넣지 않는다.
  return @($all | Where-Object { $_.Bus -eq 'USB' -and [string]$_.Media -match 'Removable' -and -not $_.Boot -and -not $_.System -and [int64]$_.Size -gt 0 })
}
function UsbDesc($d){
  $v = @($d.Vols | Where-Object { $_ } | ForEach-Object { "$($_.Root) $(if($_.Fs){ $_.Fs } else { '형식 없음' })" })
  "$($d.Name) · {0:N1} GB · {1}" -f ($d.Size / 1e9), $(if($v.Count){ $v -join ', ' } else { '드라이브 없음(형식 없음)' })
}
function UsbFormat($d, [bool]$big){
  # 고른 뒤 다른 USB로 바뀌지 않았는지(뺐다 꽂으면 디스크 번호가 바뀐다) 포맷 바로 앞에서 다시 확인한다.
  if(-not @(UsbDisks | Where-Object { $_.Number -eq $d.Number -and $_.Id -eq $d.Id -and $_.Size -eq $d.Size -and $_.Name -eq $d.Name }).Count){
    Die 'USB 메모리가 빠졌거나 바뀌었습니다. 포맷하지 않았습니다. 다시 하세요.' 1 }
  $sp = Join-Path $LogDir 'usb\diskpart.txt'; $out = Join-Path $LogDir 'usb\diskpart_out.txt'
  $lines = @("select disk $($d.Number)", 'clean', 'convert mbr noerr', $(if($big){ "create partition primary size=$UsbMax" } else { 'create partition primary' }),
             'format fs=fat32 quick label=I30UPDATE', 'assign', 'exit')
  [IO.File]::WriteAllLines($sp, $lines); Log ("diskpart:`n  " + ($lines -join "`n  "))
  Note '포맷하는 중... Windows가 "이 앱이 디바이스를 변경하도록 허용하시겠어요?"(관리자 허락)를 물으면 [예]를 누르세요.' White
  Bar 'FAT32로 포맷하는 중' -1
  try {
    if($env:I30PD_DISKPART){ $null | & $env:I30PD_DISKPART $sp *> $out; $code = $LASTEXITCODE }
    else { $p = Start-Process cmd.exe -Verb RunAs -WindowStyle Hidden -Wait -PassThru -ArgumentList ('/c diskpart /s "' + $sp + '" > "' + $out + '" 2>&1'); $code = $p.ExitCode }
  } catch { BarEnd; Die "포맷하지 않았습니다(관리자 허락을 받지 못함: $($_.Exception.Message))." 1 }
  BarEnd; Log ([string](Get-Content -Raw -LiteralPath $out -ErrorAction SilentlyContinue))
  if($code -ne 0){ Die "포맷하지 못했습니다(diskpart 종료 코드 $code). USB 메모리를 뺐다 꽂고 다시 하거나 다른 USB 메모리를 쓰세요." 1 }
  for($i = 0; $i -lt 30; $i++){   # 새 드라이브 문자가 붙을 때까지
    $v = @(@(UsbDisks | Where-Object { $_.Number -eq $d.Number }) | ForEach-Object { $_.Vols } | Where-Object { $_ -and $_.Fs -eq 'FAT32' })
    if($v.Count){ Note "FAT32로 포맷했습니다: $($v[0].Root)" Green; return $v[0] }
    Start-Sleep -Seconds 1
  }
  Die '포맷은 끝났지만 새 드라이브가 보이지 않습니다. USB 메모리를 뺐다 꽂은 뒤 다시 하면 복사만 합니다.' 1
}
# 받은 i30-update 폴더: manifest.txt의 app= 줄마다 그 파일의 크기·SHA-256이 맞는지. 맞으면 넣을 파일 이름들, 아니면 Die.
function UsbFiles([string]$src){
  $m = Join-Path $src 'manifest.txt'; $sig = Join-Path $src 'manifest.sig'
  if(-not (Test-Path -LiteralPath $m) -or -not (Test-Path -LiteralPath $sig) -or (Get-Item -LiteralPath $sig).Length -ne 256){ Die '다운로드한 USB 업데이트 파일에 manifest가 없습니다. 다시 해 보세요.' 2 }
  $lines = @([IO.File]::ReadAllLines($m)); if($lines[0] -ne 'I30USB1'){ Die '다운로드한 USB 업데이트 파일의 형식이 다릅니다. 새 설치기가 필요할 수 있습니다.' 2 }
  $files = @('manifest.txt', 'manifest.sig'); $names = @()
  foreach($l in $lines){
    if($l -notmatch '^app=([^,]+),\d+,(\d+),([0-9a-f]{64}),([a-z0-9.-]+\.apk),(.+)$'){ continue }
    $f = Join-Path $src $Matches[4]; $want = $Matches[3]; $len = [int64]$Matches[2]
    $names += $(if($Matches[1] -eq 'com.veloster.dashboard'){ "대시보드 $($Matches[5])" } else { "'내 앱' $($Matches[5])" })
    if(-not (Test-Path -LiteralPath $f) -or (Get-Item -LiteralPath $f).Length -ne $len -or (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash.ToLower() -ne $want){
      Die "다운로드한 USB 업데이트 파일의 $($Matches[4])이(가) manifest와 다릅니다. 다시 해 보세요." 2 }
    $files += $Matches[4]
  }
  if($files.Count -lt 3){ Die '다운로드한 USB 업데이트 파일에 앱이 없습니다.' 2 }
  Note ("들어 있는 것: " + ($names -join ' · ')) Gray
  return ,$files
}
function UsbStickMake(){
  $ch = $(if($Channel -eq 'test'){ '테스트' } else { '정식' }); $which = $(if($Channel -eq 'test'){ 'tags/test' } else { 'latest' })
  Head "USB 업데이트 메모리 만들기 ($ch)"
  Note '차에 꽂을 USB 메모리에 업데이트 파일(i30-update 폴더)을 넣습니다. 차와 PC를 케이블로 잇지 않아도 됩니다.' Gray
  $dir = Join-Path $LogDir 'usb'; Remove-Item -Recurse -Force -LiteralPath $dir -ErrorAction SilentlyContinue; New-Item -ItemType Directory -Force -Path $dir | Out-Null
  try {
    try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}
    $r = Net $Api { Invoke-WebRequest -Uri "$Api/$which" -UseBasicParsing -TimeoutSec 15 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop }
    $a = @(([Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json).assets | Where-Object { $_.name -eq 'i30-usb-update.zip' })[0]
  } catch { Die "릴리스 정보를 다운로드하지 못했습니다(인터넷 확인): $($_.Exception.Message)" 2 }
  if(-not $a){
    Die ("$ch 버전에는 아직 USB 업데이트 파일(i30-usb-update.zip)이 없습니다.`n" +
         "USB 업데이트는 '내 앱' 1.19 이상이 든 릴리스에만 올라옵니다. 다른 버전(정식/테스트)을 골라 다시 하거나, 평소처럼 [설치]로 업데이트하세요.") 2 }
  $zip = Join-Path $dir 'i30-usb-update.zip'
  try { Net $a.browser_download_url { Fetch $a.browser_download_url $zip 'i30-usb-update.zip 다운로드 중' } } catch { Die "USB 업데이트 파일을 다운로드하지 못했습니다(인터넷 확인): $($_.Exception.Message)" 2 }
  $sha = (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLower()
  if((Get-Item -LiteralPath $zip).Length -ne [int64]$a.size -or ($a.digest -and $a.digest -ne "sha256:$sha")){ Die '다운로드한 파일이 릴리스 정보(크기·SHA-256)와 다릅니다. 다시 해 보세요.' 2 }
  try { Expand-Archive -LiteralPath $zip -DestinationPath (Join-Path $dir 'x') -Force -ErrorAction Stop } catch { Die "다운로드한 파일을 풀지 못했습니다: $($_.Exception.Message)" 2 }
  $src = Join-Path $dir 'x\i30-update'; $files = UsbFiles $src
  Note "다운로드 완료, 확인함 (SHA-256 $($sha.Substring(0, 12))…)" DarkGray

  Head 'USB 메모리 고르기'
  $disks = @(UsbDisks)   # not ,@() in UsbDisks: Where-Object on that one array object would let every disk through
  if(-not $disks.Count){ Die "USB 메모리를 찾지 못했습니다. USB 메모리를 이 PC에 꽂고 다시 하세요.`n(내장 디스크와 외장 하드·SSD는 실수로 지우지 않게 목록에 넣지 않습니다.)" 1 }
  $pick = $null
  foreach($d in $disks){ $t = UsbDesc $d; Note "USB 메모리: $t" White; if(Ask "이 USB 메모리에 만들까요? $t"){ $pick = $d; break } }
  if(-not $pick){ Cancel }
  $vol = @($pick.Vols | Where-Object { $_ -and $_.Fs -eq 'FAT32' })[0]
  if($vol){ Note "FAT32입니다: 포맷하지 않고 복사만 합니다(USB 메모리의 다른 파일은 그대로)." Green }
  else {
    $t = UsbDesc $pick; $big = [int64]$pick.Size -gt [int64]$UsbMax * 1MB
    Note "이 USB 메모리는 FAT32가 아닙니다: $t" Yellow
    Note '차는 FAT32만 읽습니다. FAT32로 포맷(초기화)해야 합니다.' Yellow
    if($big){ Note '32 GB보다 커서 앞쪽 32 GB만 FAT32로 만들고 나머지는 비워 둡니다(Windows 기본 기능의 한계. 업데이트에는 충분합니다).' Yellow }
    Note '이 디스크의 모든 파일이 지워집니다.' Red
    if($Yes -or -not (Ask "포맷할까요? 이 디스크의 모든 파일이 지워집니다: $t")){ Cancel }
    if(-not (Ask "정말 지울까요? 되돌릴 수 없습니다. 이 디스크의 모든 파일이 지워집니다: $t")){ Cancel }
    $vol = UsbFormat $pick $big
  }

  Head 'USB 메모리에 넣기'
  $need = [int64]0; foreach($f in $files){ $need += (Get-Item -LiteralPath (Join-Path $src $f)).Length }
  if($vol.Free -gt 0 -and $vol.Free -lt $need + 1MB){ Die ("USB 메모리에 빈 공간이 모자랍니다(필요 {0:N0} MB). 파일을 지우거나 다른 USB 메모리를 쓰세요." -f ($need / 1MB + 1)) 1 }
  $dst = Join-Path $vol.Root 'i30-update'
  Bar 'USB 메모리에 쓰는 중' -1
  try {
    if(Test-Path -LiteralPath $dst){ Remove-Item -Recurse -Force -LiteralPath $dst -ErrorAction Stop }   # 예전 업데이트만 바꾼다
    New-Item -ItemType Directory -Force -Path $dst -ErrorAction Stop | Out-Null
    foreach($f in $files){ Copy-Item -LiteralPath (Join-Path $src $f) -Destination (Join-Path $dst $f) -Force -ErrorAction Stop }
  } catch { BarEnd; Die "USB 메모리에 쓰지 못했습니다: $($_.Exception.Message)" 1 }
  BarEnd
  foreach($f in $files){   # 쓴 것을 다시 읽어 확인
    if((Get-FileHash -LiteralPath (Join-Path $dst $f) -Algorithm SHA256).Hash -ne (Get-FileHash -LiteralPath (Join-Path $src $f) -Algorithm SHA256).Hash){
      Die "USB 메모리에 쓴 $f 이(가) 다운로드한 것과 다릅니다. USB 메모리가 망가졌을 수 있습니다. 다른 USB 메모리로 다시 하세요." 1 }
  }
  Note "넣었습니다: $dst (다시 읽어 SHA-256 확인함)" Green
  if($Fonts -or (AskNo $FontAsk)){ FontPackUsb $vol.Root }
  Note '이제:' White
  Note '  1. 작업 표시줄의 USB 아이콘 → 꺼내기(안전하게 제거)를 한 뒤 USB 메모리를 뽑습니다.' White
  Note '  2. 차: 시동을 켜고 정차한 상태에서 USB 메모리를 꽂습니다.' White
  Note "  3. 'USB 업데이트' 창이 뜨면 [설치] → [지금 설치]. 안 뜨면 '내 앱' → USB 업데이트." White
  Note "  (차에 '내 앱' 1.19 이상이 있어야 합니다. 없으면 먼저 [설치]로 한 번 설치하세요.)" Gray
  Done "USB 메모리($($vol.Root))에 업데이트를 넣었습니다. 안전하게 꺼낸 뒤 차에 꽂으세요."
}

if($UsbStick){ UsbStickMake }

# --- adb 찾기/받기 ------------------------------------------------------------
Head '1) adb 준비'
if($AdbPath){ $script:adbExe = $AdbPath }
if(-not $script:adbExe){
  foreach($c in @((Join-Path $ROOT 'platform-tools\adb.exe'), (Join-Path $ROOT 'adb.exe'), (Join-Path $TOP 'platform-tools\adb.exe'), (Join-Path $TOP 'adb.exe'))){   # 사람이 맨 위에 둔 것도
    if(Test-Path $c){ $script:adbExe = $c; break }
  }
}
if(-not $script:adbExe){
  $w = Get-Command adb.exe -ErrorAction SilentlyContinue
  if($w){ $script:adbExe = $w.Source }
}
if(-not $script:adbExe){
  Note 'adb(platform-tools)가 없습니다.' Gray
  if(-not (Ask 'Google 공식 주소에서 다운로드할까요?')){ Die 'adb가 없어 중단합니다.' 2 }
  $zip = Join-Path $LogDir 'platform-tools.zip'
  Note '다운로드 중...' Gray
  try { Net $PT_URL { Invoke-WebRequest -Uri $PT_URL -OutFile $zip -UseBasicParsing -ErrorAction Stop } } catch { Die "다운로드 실패: $($_.Exception.Message)" 2 }
  try { Expand-Archive -LiteralPath $zip -DestinationPath $ROOT -Force -ErrorAction Stop } catch { Die "압축 해제 실패: $($_.Exception.Message)" 2 }
  $script:adbExe = Join-Path $ROOT 'platform-tools\adb.exe'
  if(-not (Test-Path $script:adbExe)){ Die 'adb를 준비하지 못했습니다.' 2 }
}
Note "adb: $script:adbExe" DarkGray
Log ("환경: Windows $([Environment]::OSVersion.Version) / PowerShell $($PSVersionTable.PSVersion) / " + ((& $script:adbExe version 2>&1 | Select-Object -First 1) -join ''))

# --- APK 준비 (폴더에 있으면 쓰고, 없으면 공개 레포에서 받기) -----------------
# 받은 APK의 SHA-256을 그 채널 릴리스 정보(digest)와 비교해 다르면 멈춘다(owner 12-12). 정보를 못 받거나 digest가 없으면 건너뛴다.
$script:RelAssets = $null
function RelDigest([string]$name){
  if($null -eq $script:RelAssets){
    $w = $(if($ApkBase -match '/download/test$'){ 'tags/test' } else { 'latest' })
    try {
      try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}
      $r = Invoke-WebRequest -Uri "$Api/$w" -UseBasicParsing -TimeoutSec 15 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop
      $script:RelAssets = @(([Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json).assets)
    } catch { Note '릴리스 정보를 못 받아 SHA-256 확인은 건너뜁니다.' Yellow; $script:RelAssets = @() }
  }
  $a = @($script:RelAssets | Where-Object { $_.name -eq $name })[0]
  if($a -and "$($a.digest)" -match '^sha256:[0-9a-f]{64}$'){ return "$($a.digest)".Substring(7) }
  return $null
}
$NoApps = $Uninstall -or $Diag -or $BootFast -or $BootFastRemove -or $Launch   # these modes install no app
if(-not $NoApps){ Head '0) 앱 파일 준비' }
foreach($app in $(if($NoApps){ @() } else { $Apps })){
  $local = Join-Path $TOP $app.apk; if(-not (Test-Path $local)){ $local = Join-Path $ROOT $app.apk }   # 'i30 PD 설치' 옆(또는 files)에 둔 APK
  # 브라우저로 받은 GitHub 페이지(HTML)가 .apk 이름으로 저장된 경우가 있어, 'PK'로 시작할 때만 폴더 것을 쓴다.
  $ok=$false; if(Test-Path $local){ $fs=[IO.File]::OpenRead($local); $mg=New-Object byte[] 2; [void]$fs.Read($mg,0,2); $fs.Close(); $ok=($mg[0] -eq 0x50 -and $mg[1] -eq 0x4B) }
  if((Test-Path $local) -and -not $ok){ Note "$($app.apk): 폴더 파일이 APK가 아니라 무시하고 다운로드합니다." Yellow }
  if($ok){ $app | Add-Member -NotePropertyName path -NotePropertyValue $local -Force; Note "$($app.apk): 설치기 폴더에 있는 파일을 씁니다 (위에서 고른 버전과 상관없이 이 파일이 설치됩니다)" Yellow; continue }
  $url = "$ApkBase/$($app.apk)"; $dst = Join-Path $LogDir $app.apk
  Note "$($app.apk): 폴더에 없어 다운로드합니다..." Gray
  $beside = "인터넷이 안 되는 곳이라면, 다른 곳에서 다운로드한 APK 두 개를 'i30 PD 설치' 옆에 두고 실행하면 됩니다."
  try { Net $url { Fetch $url $dst "$($app.apk) 다운로드 중" } $beside } catch {
    Die ("APK 다운로드 실패: $($app.apk)`n$beside`n" +
         "$url`n$($_.Exception.Message)") 2
  }
  # APK(=ZIP)는 'PK'(0x50 0x4B)로 시작. 404 안내문 등이 저장된 경우를 거른다.
  $fs=[IO.File]::OpenRead($dst); $magic=New-Object byte[] 2; [void]$fs.Read($magic,0,2); $fs.Close()
  if($magic[0] -ne 0x50 -or $magic[1] -ne 0x4B){ Die "다운로드한 파일이 APK가 아닙니다($($app.apk)). 공개 여부/URL 확인: $url" 2 }
  $want = RelDigest $app.apk
  if($want -and (Get-FileHash -LiteralPath $dst -Algorithm SHA256).Hash.ToLower() -ne $want){
    Remove-Item -Force -LiteralPath $dst; Die "다운로드한 파일이 릴리스 정보(SHA-256)와 다릅니다($($app.apk)). 설치하지 않았습니다. 잠시 뒤 다시 하세요." 2 }
  $app | Add-Member -NotePropertyName path -NotePropertyValue $dst -Force
  Note ("$($app.apk): 다운로드 완료 ({0} KB)" -f [math]::Round((Get-Item $dst).Length/1KB)) DarkGray
}

# --- 차 화면 안내 + 연결 대기 -------------------------------------------------
Head '2) 차 화면에서 먼저 (사람이 직접)'
Note '  (1) 설정 → 시스템 정보 → 저장 공간 화면' Gray
Note '  (2) 내용 영역 좌하단 모서리 5회 탭 → 우하단 모서리 1회 탭 (엔지니어 모드)' Gray
Note '  (3) 암호 입력(차 날짜의 연도로): 2026년 0567, 2027년 1278(실차 확인 전). 안 맞으면 다른 해 암호도' Gray
Note '      → Diagnosis → Factory Test 에서  0A 01 → 65 01 → 0A 02  한 줄씩 SEND' Gray
Note '        SEND 뒤에는 칸에 남은 글자를 직접 지우고 다음 줄 입력. 자판의 [확인]은 누르지 않음' Gray
Note '  (4) USB A-A 데이터 케이블 연결 (C-C 케이블은 인식 안 됨)' Gray
if(-not $Yes -and -not $Gui){ Read-Host '위 단계가 끝나고 USB를 연결했으면 Enter' | Out-Null }

Head '3) 차 연결 확인'
& $script:adbExe start-server *> $null

# adb에 안 보일 때 Windows 장치 목록으로 원인을 가른다. 차는 USB 디버깅을 켜면 Google VID 18D1로 잡힌다(검증 차:
# PID D00D = adb 단독; init.rc상 mass_storage,adb는 DEED, accessory,adb는 2D01 — 블루링크 없는 모델 등 기기가 다르면
# 다를 수 있다). Google USB 드라이버 INF에 이 PID들이 없어 드라이버가 자동으로 안 붙는다("알 수 없는 장치").
# VID_0000&PID_0002는 "장치 설명자 요청 실패"(코드 43) = USB 연결 자체가 안 된 것이라 드라이버로는 못 고친다.
# 오류 상태인 USB 장치 ID는 화면·기록에 남겨, 모르는 기기라도 사용자가 그대로 알려 줄 수 있게 한다.
# 기록 파일에는 USB 장치 목록 전체를 바뀔 때마다 시각과 함께 남긴다(케이블을 꽂는 순간 무엇이 나타났는지 보이게).
$script:badIds = ''; $script:usbLast = ''
function UsbProblem(){
  $usbAll = @(Get-CimInstance Win32_PnPEntity -ErrorAction SilentlyContinue | Where-Object { $_.PNPDeviceID -match '^USB\\' } | Sort-Object PNPDeviceID)
  $txt = ($usbAll | ForEach-Object { "$($_.PNPDeviceID) [$($_.Name)] $($_.Status) 코드 $($_.ConfigManagerErrorCode)" }) -join "`n  "
  if($txt -ne $script:usbLast){ Log ("[{0:HH:mm:ss}] USB 장치 목록:`n  {1}" -f (Get-Date), $txt); $script:usbLast = $txt }
  $bad = @($usbAll | Where-Object { $_.ConfigManagerErrorCode -ne 0 })
  $script:badIds = ($bad | ForEach-Object { "$($_.PNPDeviceID) [$($_.Name)] 코드 $($_.ConfigManagerErrorCode)" }) -join "`n  "
  if(@($bad | Where-Object { $_.PNPDeviceID -match 'VID_18D1&PID_' }).Count){ return 'driver' }
  if(@($bad | Where-Object { $_.PNPDeviceID -match 'VID_0000&PID_0002' }).Count){ return 'cable' }
  if($bad.Count){ return 'other' }
  return $null
}
function DriverHelp(){
  Note '→ 차는 연결됐지만 Windows에 드라이버가 없습니다(장치 관리자에 "알 수 없는 장치"/"DiPO"/"Telechips").' Yellow
  Note "  오류 장치: $script:badIds" DarkGray
  Note '  Google 드라이버 목록에 이 장치 번호가 없어 자동으로 안 잡힙니다. 한 번만 직접 지정하면 됩니다:' Yellow
  Note '  장치 관리자 → 그 장치 우클릭 → 드라이버 업데이트 → 내 컴퓨터에서 드라이버 찾아보기' Gray
  Note '  → 컴퓨터의 사용 가능한 드라이버 목록에서 직접 선택 → (모든 장치 표시) → 디스크 있음' Gray
  Note '  → 아래 android_winusb.inf → Android ADB Interface → "호환되지 않을 수 있음" 경고에 예' Gray
  Note '  (하드웨어 ID 끝에 &MI_01 처럼 MI_ 가 붙어 있으면 Android Composite ADB Interface 를 고릅니다.)' Gray
  Note '  (INF 파일에 장치 번호를 직접 추가하지 마세요 — 서명이 깨져 Windows가 설치를 거부합니다.)' DarkGray
  $inf = Join-Path $LogDir 'usb_driver\android_winusb.inf'
  if(-not (Test-Path $inf) -and (Ask 'Google 공식 USB 드라이버를 다운로드할까요?')){
    $zip = Join-Path $LogDir 'usb_driver.zip'
    try { Invoke-WebRequest -Uri $USB_URL -OutFile $zip -UseBasicParsing -ErrorAction Stop; Expand-Archive -LiteralPath $zip -DestinationPath $LogDir -Force -ErrorAction Stop }
    catch { Note "드라이버 다운로드 실패: $($_.Exception.Message)" Yellow }
  }
  if(Test-Path $inf){ Note "  드라이버 파일: $inf" White }
  if(Ask '장치 관리자를 열까요?'){ Start-Process devmgmt.msc }
}

$serial = $null
$tries = 0
$hinted = $null
# 기다리는 동안 같은 안내를 5초마다 다시 찍지 않는다: 바뀔 때만 새 줄, 같으면 그 줄 끝의 경과 초만 고친다.
$script:waitMsg = $null; $waitT0 = Get-Date
function Wait($m,[string]$c='Gray'){
  if($Gui){ if($m -ne $script:waitMsg){ Log $m; $script:waitMsg = $m }; Write-Host ("@@WAIT {0} {1}" -f [int]((Get-Date) - $waitT0).TotalSeconds, $m); return }
  if($m -ne $script:waitMsg){ if($script:waitMsg){ Write-Host '' }; Log $m; $script:waitMsg = $m }
  Write-Host ("`r{0}  {1}초 " -f $m, [int]((Get-Date) - $waitT0).TotalSeconds) -NoNewline -ForegroundColor $c
}
function WaitEnd(){ if($script:waitMsg){ if(-not $Gui){ Write-Host '' }; $script:waitMsg = $null } }
while(-not $serial){
  $dl = & $script:adbExe devices -l 2>&1 | Out-String
  Log $dl
  $pd = @(); $others = @()
  foreach($line in ($dl -split "`r?`n")){
    if($line -match '^(\S+)\s+device\b'){
      $sn = $Matches[1]   # capture before the next -match overwrites $Matches
      # exactly pd_kr, not pd_kr2. 다른 차종 (owner 12-22, CarModel): 아래 정규식의 차(시험)도 앱 설치·삭제(ad_kr 말고는 신호 표가 든 앱만, 아래), 진단 기록은 D-Audio Plus 차 전부. 시동 안내 1초 패치는 pd_kr만
      if($line -match 'product:pd_kr(\s|$)' -or ($line -match 'product:(ad|js|lffl|adpe|ig|os|os19|tlfl|qx|tm|ig19|vf|vfsd|nc18|lfflhev|lfflphev|aehev|aephev|ighev|ighev19)_kr(\s|$)' -and -not $BootFast -and -not $BootFastRemove) -or ($Diag -and $line -match 'device:daudioplus')){ $pd += $sn } else { $others += $sn }
    }
  }
  if($pd.Count -gt 0){ $serial = $pd[0]; break }
  if($Yes){ Die '차(pd_kr)를 찾지 못했습니다.' 1 }
  $usb = UsbProblem
  if($dl -match 'unauthorized'){ Wait '→ 차 화면에 "USB 디버깅 허용" 창이 뜨면 [항상 허용] 하세요.' Yellow }
  elseif($usb -eq 'driver'){ if($hinted -ne 'driver'){ WaitEnd; DriverHelp; $hinted='driver' } else { Wait '→ 드라이버 지정을 기다리는 중... (위 안내 참고)' } }
  elseif($usb -eq 'cable' -and $hinted -ne 'cable'){
    WaitEnd
    Note '→ USB 장치 하나가 연결에 실패했습니다("알 수 없는 USB 장치(장치 설명자 요청 실패)").' Yellow
    Note '  가장 흔한 원인은 Factory Test 입력 실수입니다: 케이블을 빼고  0A 01 / 65 01 / 0A 02  를 띄어쓰기까지 정확히,' Yellow
    Note '  한 줄씩 지우고 입력해 SEND 한 뒤 다시 꽂으세요(실제 사례: 코드를 고쳐 입력하자 바로 설치됨).' Yellow
    Note '  차라면 드라이버 문제가 아니라 연결 문제입니다. 케이블(A-A 데이터 케이블, C-C는 안 됨)이나 PC 포트를 바꿔 보세요.' Yellow
    Note '  차 쪽도 확인: 음악 USB가 재생되는 데이터 포트인지, 폰(카플레이)을 빼고 재시동 후 Factory Test를 다시 했는지.' Yellow
    Note '  같은 케이블·PC로 다른 차는 된다면 이 차의 USB 포트·배선 쪽입니다(블루링크 없는 내비도 설치된 사례가 있습니다).' Yellow
    $hinted='cable'
  }
  elseif($usb -eq 'other' -and $hinted -ne 'other'){
    WaitEnd
    Note '→ 오류 상태인 USB 장치가 있습니다. 차를 꽂은 뒤 생긴 장치라면 아래 ID를 Issues에 알려 주세요(차종·블루링크 유무와 함께).' Yellow
    Note "  $script:badIds" DarkGray
    $hinted='other'
  }
  elseif($others.Count -gt 0){
    if($hinted -ne 'others'){
      WaitEnd
      Note '  차인데 여기 보인다면 기기 이름(product:)이 검증된 pd_kr과 다른 내비입니다. 이 줄을 Issues에 알려 주세요:' Gray
      foreach($line in ($dl -split "`r?`n")){ if($line -match '^\S+\s+device\b'){ Note "  $line" DarkGray } }
      $hinted='others'
    }
    Wait '→ 차가 아닌 기기만 보입니다(휴대폰 등). 그 기기는 건드리지 않습니다.' Yellow
  }
  else { Wait '→ 차를 기다리는 중... USB 디버깅/Factory Test(0A 01/65 01/0A 02) 다시 확인.' }
  $tries++
  # 5초 간격으로 1분. 사람이 할 일이 남았으면(드라이버 지정, 차 화면 허용) 3분까지 기다린다.
  $limit = if($hinted -eq 'driver' -or $dl -match 'unauthorized'){ 36 } else { 12 }
  if($Gui){ $limit = 60 }   # 창 설치기: Enter로 준비를 알리지 않으므로 차 화면 단계를 할 시간까지 5분 기다린다
  if($tries -ge $limit){
    WaitEnd
    # 못 찾음: 마지막 상태를 한눈에 요약한다(자세한 시간순 기록은 기록 파일에).
    $why = if($dl -match 'unauthorized'){ '차 화면에서 USB 디버깅 허용을 누르지 않음' }
      elseif($usb -eq 'driver'){ '차는 보였지만 Windows 드라이버가 지정되지 않음' }
      elseif($usb -eq 'cable'){ 'USB 연결 실패(장치 설명자 요청 실패) — Factory Test 입력부터 다시, 그다음 케이블·포트' }
      elseif($others.Count -gt 0){ 'pd_kr이 아닌 기기만 보임' }
      elseif($usb -eq 'other'){ '오류 상태인 USB 장치만 있음' }
      else { 'PC에 차가 전혀 나타나지 않음 — Factory Test(0A 01/65 01/0A 02)·케이블·포트 확인' }
    Note "마지막 상태: $why" Yellow
    if($script:badIds){ Note "  오류 장치: $script:badIds" DarkGray }
    Die "시간 초과($($limit*5)초). 차를 찾지 못했습니다. 위 상태를 고친 뒤 설치기를 다시 실행하세요." 1
  }
  Start-Sleep -Seconds 5
}
WaitEnd
Note "차 연결됨: $serial" Green

# --- 내비 정보 · 빌드 확인 -------------------------------------------------------
# 정해 둔 항목만 읽는다: getprop 전체에는 시리얼·블루투스 주소 등 개인 정보가 있어, 공개 Issues에 올라갈 기록 파일에 넣지 않는다.
$pv = @{}
foreach($k in 'ro.product.name','ro.product.device','ro.build.product','ro.build.version.incremental','ro.build.fingerprint',
              'sys.usb.config','sys.usb.state','persist.sys.usb.config','persist.sys.dipo.state','persist.sys.key.custom',
              'ro.daudio.telematics.features','ro.product.vcrm.model','ro.product.vehicleinfo1','ro.product.vehicleinfo2','ro.product.name2'){   # 순정 CAN 표를 고르는 값 (다른 차종, CarModel)
  $pv[$k] = (Adb '-s' $serial 'shell' 'getprop' $k).Trim()
}
$build = $pv['ro.build.version.incremental']; $device = $pv['ro.product.device']
$board = if($device -match 'daudiopluslow'){ 'D-Audio Plus LOW (블루링크 없음)' } elseif($device -match 'daudioplus'){ 'D-Audio Plus (블루링크)' } else { "확인 안 됨 ($device)" }
Note "내비: $board / 빌드 $build / USB $($pv['sys.usb.state'])" DarkGray
if($pv['ro.product.name'] -ne 'pd_kr'){ Note "다른 차종: $($pv['ro.product.name']) $(if($pv['ro.product.name'] -in 'ad_kr','js_kr','lffl_kr','adpe_kr','ig_kr','os_kr','os19_kr','tlfl_kr','qx_kr','tm_kr','ig19_kr','vf_kr','vfsd_kr','nc18_kr','lfflhev_kr','lfflphev_kr','aehev_kr','aephev_kr','ighev_kr','ighev19_kr'){ '(시험 · 실차에서 확인 전)' } else { '(기록만)' })" Yellow }
if($device -like 'daudiopluslow*' -and $pv['ro.product.name'] -in 'ig_kr','ig19_kr','ighev_kr','os_kr','os19_kr','nc18_kr'){ Note '이 차의 블루링크 없는 표준형 내비는 RPM · 속도 · 온도 같은 차 값을 앱에 보내지 않습니다. 설치는 되지만 값은 전부 —로 나옵니다. 테스트 버전에는 엔진에 직접 묻는 시험 기능(설정 → 진단 → OBD로 읽기)이 있지만 실차 확인 전이라 답이 없을 수 있습니다.' Yellow }
# v1.36.1까지의 앱에는 JS 신호 표가 없다: 표가 든 앱은 ZIP 안에 assets/cars/js_kr이 있다(이름은 압축되지 않음). 폴더에 둔 APK도 여기서 걸린다. 벨로스터 N(jsn_kr)은 위에서 걸린다(두 차는 ro.product.vcrm.model이 둘 다 js라 product로만 가른다).
# 쏘나타 뉴 라이즈(lffl_kr)는 test-1225l부터, 아반떼 AD 후기형(adpe_kr)은 test-1225r부터, 그랜저 IG(ig_kr)는 test-1225s부터, 정식은 v1.38.0부터. 코나(os_kr·os19_kr)·투싼 TL 후기형(tlfl_kr)·베뉴(qx_kr)·싼타페 TM(tm_kr)·그랜저 IG 후기형(ig19_kr)은 v1.40.0부터(테스트는 test-1228f, 그랜저는 test-1228h). i40(vf_kr·vfsd_kr)·맥스크루즈(nc18_kr)·쏘나타 뉴 라이즈와 아이오닉의 하이브리드·플러그인(lfflhev_kr·lfflphev_kr·aehev_kr·aephev_kr)은 test-1230d부터. 그랜저 IG 하이브리드(ighev_kr·ighev19_kr)는 test-1231f부터.
if($pv['ro.product.name'] -in 'js_kr','lffl_kr','adpe_kr','ig_kr','os_kr','os19_kr','tlfl_kr','qx_kr','tm_kr','ig19_kr','vf_kr','vfsd_kr','nc18_kr','lfflhev_kr','lfflphev_kr','aehev_kr','aephev_kr','ighev_kr','ighev19_kr' -and -not $NoApps -and
   -not [Text.Encoding]::GetEncoding(28591).GetString([IO.File]::ReadAllBytes(($Apps | Where-Object { $_.pkg -eq 'com.veloster.dashboard' }).path)).Contains("assets/cars/$($pv['ro.product.name'])")){
  if($pv['ro.product.name'] -eq 'lffl_kr'){ Die '이 앱 파일에는 쏘나타 뉴 라이즈용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 설치기 옆에 둔 APK가 있으면 지우고 새 버전을 다시 받으세요.' 1 }
  if($pv['ro.product.name'] -eq 'ig_kr'){ Die '이 앱 파일에는 그랜저 IG용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 설치기 옆에 둔 APK가 있으면 지우고 새 버전을 다시 받으세요.' 1 }
  if($pv['ro.product.name'] -eq 'adpe_kr'){ Die '이 앱 파일에는 아반떼 AD 후기형용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 설치기 옆에 둔 APK가 있으면 지우고 새 버전을 다시 받으세요.' 1 }
  if($pv['ro.product.name'] -ne 'js_kr'){ Die "이 앱 파일에는 이 차($($pv['ro.product.name']))용 신호 표가 없습니다. 아무것도 설치하지 않았습니다. 설치기 옆에 둔 APK가 있으면 지우고 새 버전을 다시 받으세요." 1 }
  Die '이 앱 파일에는 벨로스터 JS용 신호 표가 없습니다(v1.36.1 이하). 아무것도 설치하지 않았습니다. 설치기 옆에 둔 APK가 있으면 지우고 새 버전을 다시 받으세요.' 1 }
$cur = Versions
Note "차에 설치된 버전: $cur" DarkGray
# 받을 버전을 바로 아래에: 정식은 차의 대시보드와 이름이 같으면 그 사실을 알린다(테스트 빌드 이름은 릴리스 정보에 없다).
if(-not $NoApps -and $Rel -and $Channel -and $Rel[$Channel]){
  $tag = ($Rel[$Channel].title -split ' ')[0]
  if($Channel -eq 'test'){ Note "설치할 버전: 테스트 ($($Rel.test.title))" DarkGray }
  elseif((" $cur ").Contains(" $tag ")){ Note "설치할 버전: $tag — 차에 이미 같은 버전이 있습니다. 그대로 다시 설치합니다." DarkGray }
  else { Note "설치할 버전: $tag" DarkGray }
}

# --- 진단 기록 모드: 읽기만 한다 -------------------------------------------------
# 정해 둔 속성, 두 앱의 버전, 우리 앱 태그·충돌·설치 기록만. 차 기록 전체에는 블루투스로 붙은 폰 이름·번호·연락처가 섞인다.
if($Diag){
  Head '진단 기록 모으기 (차에는 아무것도 바꾸지 않습니다)'
  $sb = New-Object Text.StringBuilder
  # 신고 번호 (owner 12-25): 난수만. 붙여 넣은 신고의 답을 설치 안내의 자주 묻는 문의에서 이 번호로 찾는다. 글자는 Report.LETTERS
  $rnd = New-Object byte[] 8; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($rnd)
  $no = (-join ($rnd | ForEach-Object { '23456789ABCDEFGHJKMNPQRSTUVWXYZ'[$_ % 31] })).Insert(4, '-')
  [void]$sb.AppendLine("신고 번호: $no")
  [void]$sb.AppendLine("i30 PD 진단 기록 — $(Get-Date -Format 'yyyy-MM-dd HH:mm') / PC 설치기 $InstallerVersion (Windows)").AppendLine().AppendLine('[내비]')
  foreach($k in ($pv.Keys | Sort-Object)){ [void]$sb.AppendLine("${k}: $($pv[$k])") }
  [void]$sb.AppendLine("시각: $((Adb '-s' $serial 'shell' 'date').Trim())").AppendLine().AppendLine('[앱]')
  foreach($app in $Apps){
    $v = @((Adb '-s' $serial 'shell' 'dumpsys' 'package' $app.pkg) -split "`r?`n" | Where-Object { $_ -match '(versionCode|versionName|firstInstallTime|lastUpdateTime|codePath)=' } | ForEach-Object { '  ' + $_.Trim() } | Select-Object -Unique)
    [void]$sb.AppendLine("$($app.name) ($($app.pkg))")
    if($v.Count){ $v | ForEach-Object { [void]$sb.AppendLine($_) } } else { [void]$sb.AppendLine('  설치돼 있지 않음') }
  }
  Note '기록 읽는 중...' Gray
  $tags = @('VehicleDash:V','VNCarPlayHub:V','VNQuickEntry:V','NDashboard:V','DtcDialog:V','VNDiag:V','AndroidRuntime:E','PackageManager:I')
  $lc = & $script:adbExe -s $serial shell logcat -d -v time -s @tags 2>&1 | Out-String   # 설치기 기록에는 안 남긴다(아래에 그 기록을 붙임)
  [void]$sb.AppendLine().AppendLine("[기록: $($tags -join ' ')]").AppendLine(((($lc -split "`r?`n") | Select-Object -Last 3000) -join "`r`n"))
  # 두 앱의 오류 기록(ErrorLog: 예외 종류·코드 위치만, files/diagnostics): 디버그 빌드라 run-as로 읽기만 한다(휴대폰 설치기와 같음, owner 12-12)
  [void]$sb.AppendLine().AppendLine('[앱 오류 기록]')
  foreach($app in $Apps){ foreach($f in 'errors.previous.log','errors.log'){
    $o = ((Adb '-s' $serial 'shell' 'run-as' $app.pkg 'cat' "files/diagnostics/$f") -replace "`r",'').Trim()
    if(-not $o -or $o -match 'No such file'){ [void]$sb.AppendLine("$($app.name) ${f}: 없음") }
    elseif(-not $o.StartsWith('VN-ERROR')){ [void]$sb.AppendLine("$($app.name) ${f}: 읽지 못함 ($(($o -split "`n")[0]))") }
    else { [void]$sb.AppendLine("$($app.name) ${f}:").AppendLine(((($o -split "`n") | Select-Object -Last 400) -join "`r`n")) }
  } }
  # 순정 CAN 표 줄('[CAN]==========> support Can2BPDMessage', 시동 때 한 번): 이 줄만 남긴다(전체 기록에는 폰 이름·번호)
  $can = @(((& $script:adbExe -s $serial shell logcat -d -v time 2>&1 | Out-String) + (& $script:adbExe -s $serial shell logcat -b mobis -d -v time 2>&1 | Out-String)) -split "`r?`n" | Where-Object { $_ -match 'support Can' } | ForEach-Object { $_.Trim() })
  [void]$sb.AppendLine().AppendLine('[CAN 표]').AppendLine($(if($can.Count){ $can -join "`r`n" } else { '없음 (시동 직후 다시)' }))
  [void]$sb.AppendLine().AppendLine('[이 PC 설치기 기록]').Append((Get-Content -Raw -LiteralPath $Log -Encoding UTF8))
  $desk = [Environment]::GetFolderPath('Desktop'); if(-not $desk -or -not (Test-Path $desk)){ $desk = $LogDir }
  $out = Join-Path $desk ("i30pd_진단기록_{0}.txt" -f (Get-Date -Format yyyyMMdd_HHmmss))
  [IO.File]::WriteAllText($out, (Mask $sb.ToString()), (New-Object Text.UTF8Encoding $true))
  Note "만든 파일: $out" Green
  Note '문제를 알릴 때 이 파일을 보내 주세요. 증상(언제, 어떤 화면에서, 무엇이)도 함께 알려 주세요.' White
  Note "신고 번호: $no (답은 설치 안내 → 자주 묻는 문의에서 이 번호로)" White
  if($Gui){ Write-Host "@@FILE $out" } elseif(-not $Yes){ Start-Process explorer.exe "/select,`"$out`"" }
  UsbOffNote; Done '진단 기록 파일을 만들었습니다([파일 보기]).'
}
# --- 앱 띄우기: 설치된 앱의 시작 화면만 연다(아무것도 설치·삭제하지 않음) ---------------------------------------
# --- 이전 버전으로 (I1, owner 12-19): 바로 전 계기판 APK 하나. 이 설치기가 설치 전에 남긴 /data/local/tmp/i30pd-prev.apk 와
# 폰으로 업데이트 때 차가 남긴 files/bt-prev/prev.apk(BtInstall.keepPrev, 누구나 읽기) 중 더 새로 남긴 것. -d: 낮은 versionCode도.
# 내비에서 실제로 내려 설치되는지는 실차 확인 남음(12-19).
if($Launch -eq 'back'){
  Head '이전 버전으로'
  $pick = "f=$PrevTmp; g=$PrevCar; if [ -r `$g ] && { [ ! -r `$f ] || [ `$g -nt `$f ]; }; then f=`$g; fi; [ -r `$f ] && echo `$f"
  $f = ("$(Adb '-s' $serial 'shell' $pick)").Trim()
  if($f -notmatch '^/.+\.apk$'){ Note '남은 이전 버전 없음 · 다음 설치부터 남김' Yellow; if($Gui){ Write-Host '@@DONE fail 남은 이전 버전 없음' }; exit 1 }
  Note "지금: $(Versions)" Gray
  Bar '설치 (내비)' -1
  $o = AdbWait 120 '설치 (내비)' @('-s',$serial,'shell','pm','install','-r','-d',$f)
  BarEnd
  if($null -eq $o){ Stuck '이전 버전 설치' $BootHint }
  if($o -notmatch 'Success'){ Die "이전 버전 설치 실패:`n$($o.Trim())" 1 }
  if($f -eq $PrevTmp){ AdbWait 15 '정리' @('-s',$serial,'shell','rm','-f',$PrevTmp) | Out-Null }
  Note "이전 버전 설치 완료 · 지금: $(Versions)" Green
  UsbOffNote; Done '이전 버전으로 되돌렸습니다.'
}
if($Launch){
  $a = $LaunchApps[$Launch]; if(-not $a){ Die '-Launch dash|hub|back' 2 }
  Head "$($a[2]) 띄우기"
  $p = AdbWait 30 '설치 확인' @('-s', $serial, 'shell', 'pm', 'path', $a[0])
  if($null -ne $p -and $p.Trim() -eq ''){ Note '설치 안 됨 · 먼저 설치' Yellow; if($Gui){ Write-Host '@@DONE fail 설치 안 됨 · 먼저 설치' }; exit 1 }
  if($null -eq $p -or $p -notmatch 'package:'){ Die "차 응답 없음 · 케이블 확인`n$("$p".Trim())" 1 }   # adb error or no answer: not "not installed"
  $o = AdbWait 30 '띄우는 중' (@('-s', $serial) + (LaunchArgs $Launch))
  if($null -eq $o -or $o -match 'Error'){ Die "띄우지 못함`n$("$o".Trim())" 1 }
  Note "$($a[2]) 열림" Green
  if($Launch -eq 'dash'){ Note '나가면 플로팅 다시 표시(켜 둔 경우)' Gray }
  Note "아이콘 다시: '내 앱' → 바로가기 버튼 → 버튼 + 알림" Gray
  Done "$($a[2]) 열림"
}
# --- 시동 안내 화면 1초: 되돌리기 · 설치 (위 $SysUiKnown 설명 참고) -----------------------------------------
function SysUiPath(){ ((Adb '-s' $serial 'shell' 'pm' 'path' 'com.android.systemui') -replace '\s','') -replace '^package:','' }
function SysUiCode(){ if([string](Adb '-s' $serial 'shell' 'dumpsys' 'package' 'com.android.systemui') -match 'versionCode=(\d+)'){ $Matches[1] } else { '?' } }
$BootHint = '내비가 응답하지 않습니다. 차 화면에 확인 창이 떠 있으면 누르고, 없으면 시동을 껐다 켠 뒤 다시 실행하세요.'
if($BootFastRemove){
  Head '시동 안내 화면 원래대로'
  $p = SysUiPath
  if($p -notmatch '^/data/app/'){ Note "이미 순정입니다 ($p)." Green; UsbOffNote; Done '이미 순정입니다.' }
  $o = AdbWait 90 '되돌리는 중' @('-s',$serial,'uninstall','com.android.systemui')
  if($null -eq $o){ Stuck '시동 안내 되돌리기' $BootHint }
  $p = SysUiPath
  if($p -match '^/system/'){
    Note '되돌림 완료: 다음 시동부터 순정(10초 뒤 닫힘)입니다. 화면 위 상태 표시줄이 잠깐 다시 그려질 수 있습니다.' Green
    UsbOffNote; Done '시동 안내 화면을 원래대로 되돌렸습니다.' }
  Die "되돌리지 못했습니다 (지금: $p):`n$("$o".Trim())" 1
}
if($BootFast){
  Head '시동 안내 화면 10초 → 1초'
  Note '시동 때 뜨는 순정 안내 화면("실제 교통 법규를 준수하여…")이 10초 대신 약 1초 뒤 스스로 닫히게 합니다.' Gray
  Note '순정 시스템 화면(SystemUI)을 이 차에서 가져와 이 PC에서 고쳐 설치합니다. 고친 파일은 어디에도 올리지 않고 끝나면 이 PC에서도 지웁니다.' Gray
  Note '내비 소프트웨어 업데이트 전에는 반드시 설치기 5번(원래대로)을 먼저 하세요. 업데이트 뒤 고친 화면이 남아 있으면 내비가 이상해질 수 있습니다.' Yellow
  $p = SysUiPath
  if($p -match '^/data/app/'){
    $vc = SysUiCode
    if($vc -eq '18'){ Note '이미 설치돼 있습니다(시동 안내 1초). 되돌리려면 설치기 5번.' Green; UsbOffNote; Done '이미 설치돼 있습니다(시동 안내 1초).' }
    Die "SystemUI에 이미 다른 업데이트가 설치돼 있습니다($p, versionCode $vc). 손대지 않고 멈춥니다." 1
  }
  if($p -notmatch '^/system/app/HKMC_SystemUI\.apk$'){ Die "순정 SystemUI 위치가 예상과 다릅니다($p). 손대지 않고 멈춥니다." 1 }
  if(-not (Ask '진행할까요?')){ Cancel }
  try { [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor 3072 } catch {}   # TLS 1.2 on older Windows
  $cf = Join-Path $LogDir 'bootfast'; $cap = Join-Path $cf 'cap'; $outApk = Join-Path $cf 'SystemUI-1s.apk'
  function BootClean(){ Remove-Item -Recurse -Force -LiteralPath $cap,$outApk -ErrorAction SilentlyContinue }   # Hyundai code: never left on this PC
  function BDie($m,$c){ BootClean; Die $m $c }
  function Sha($f){ (Get-FileHash -LiteralPath $f -Algorithm SHA256).Hash.ToLower() }
  BootClean; New-Item -ItemType Directory -Force -Path (Join-Path $cap 'framework') | Out-Null

  Note '① 이 차의 SystemUI 가져오기' White
  foreach($f in 'HKMC_SystemUI.apk','HKMC_SystemUI.odex'){
    $o = AdbWait 120 $f @('-s',$serial,'pull',"/system/app/$f",(Join-Path $cap $f))
    if($null -eq $o){ BootClean; Stuck "$f 가져오기" $BootHint }
    if(-not (Test-Path (Join-Path $cap $f))){ BDie "차에서 $f 를 가져오지 못했습니다.`n$("$o".Trim())" 1 }
  }
  $ha = Sha (Join-Path $cap 'HKMC_SystemUI.apk'); $ho = Sha (Join-Path $cap 'HKMC_SystemUI.odex')
  $known = @($SysUiKnown.Keys | Where-Object { $SysUiKnown[$_][0] -eq $ha -and $SysUiKnown[$_][1] -eq $ho })
  Log "SystemUI apk $ha odex $ho -> $($known -join ',')"
  if($known.Count -eq 0){ BDie ("이 내비의 SystemUI는 아직 확인되지 않은 빌드라 멈춥니다. 차에는 아무것도 바꾸지 않았습니다.`n" +
                        "이 기능을 원하시면 이 기록 파일을 보내 주세요(내비 빌드 $build).") 3 }
  Note "  확인된 빌드: $($known[0])" DarkGray
  foreach($b in $SysUiBoot){
    $o = AdbWait 120 "$b.odex" @('-s',$serial,'pull',"/system/framework/$b.odex",(Join-Path $cap "framework\$b.odex"))
    if($null -eq $o){ BootClean; Stuck "$b.odex 가져오기" $BootHint }
    if(-not (Test-Path (Join-Path $cap "framework\$b.odex"))){ BDie "차에서 $b.odex 를 가져오지 못했습니다.`n$("$o".Trim())" 1 }
  }

  Note '② 도구 준비 (처음 한 번만 다운로드합니다)' White
  $java = $JavaPath
  if(-not $java){ $j = Get-ChildItem -Path (Join-Path $LogDir 'jre17') -Recurse -Filter java.exe -ErrorAction SilentlyContinue | Select-Object -First 1; if($j){ $java = $j.FullName } }
  if(-not $java){ try { $c = (Get-Command java -ErrorAction Stop).Source; if((& $c -version 2>&1 | Out-String) -match 'version "(\d+)' -and [int]$Matches[1] -ge 11){ $java = $c } } catch {} }
  if(-not $java){
    Note '  Java(Eclipse Temurin 17, 약 44 MB) 다운로드 중...' Gray
    $z = Join-Path $LogDir 'jre17.zip'
    try { Net $JreUrl { Invoke-WebRequest -Uri $JreUrl -OutFile $z -UseBasicParsing -ErrorAction Stop } } catch { BDie "Java를 다운로드하지 못했습니다(인터넷 확인).`n$JreUrl`n$($_.Exception.Message)" 2 }
    if((Sha $z) -ne $JreSha){ Remove-Item -Force $z; BDie 'Java 파일 해시가 맞지 않아 쓰지 않습니다. 다시 실행해 보세요.' 2 }
    Expand-Archive -LiteralPath $z -DestinationPath (Join-Path $LogDir 'jre17') -Force; Remove-Item -Force $z
    $java = (Get-ChildItem -Path (Join-Path $LogDir 'jre17') -Recurse -Filter java.exe | Select-Object -First 1).FullName
  }
  Log "java: $java"
  $td = if($ToolDir){ $ToolDir } else { Join-Path $cf 'tools' }
  New-Item -ItemType Directory -Force -Path $td | Out-Null
  foreach($t in $BootTools){
    $f = Join-Path $td $t.f
    if((Test-Path $f) -and (Sha $f) -eq $t.h){ continue }
    Note "  $($t.f) 다운로드 중..." Gray
    try { Net $t.u { Invoke-WebRequest -Uri $t.u -OutFile "$f.part" -UseBasicParsing -ErrorAction Stop } } catch { BDie "$($t.f) 를 다운로드하지 못했습니다(인터넷 확인).`n$($t.u)`n$($_.Exception.Message)" 2 }
    if($t.b64){ [IO.File]::WriteAllBytes($f, [Convert]::FromBase64String([IO.File]::ReadAllText("$f.part").Trim())); Remove-Item -Force "$f.part" }
    else { Move-Item -Force "$f.part" $f }
    if((Sha $f) -ne $t.h){ Remove-Item -Force $f; BDie "$($t.f) 해시가 맞지 않아 쓰지 않습니다." 2 }
  }
  $bj = Join-Path $td $BuilderJar
  if(-not $ToolDir){   # our builder: from the public release (stable first, then the test pre-release)
    # 받은 빌더는 이 PC에서 돌리는 코드다: 그 릴리스 정보(GitHub API)의 크기·SHA-256과 같을 때만 쓴다(위 새 설치기 확인과 같은 방법).
    # 릴리스 정보를 못 받았거나 digest가 없어도 쓰지 않는다.
    Remove-Item -Force -LiteralPath $bj -ErrorAction SilentlyContinue; $ba = $null
    foreach($w in 'latest','tags/test'){
      $u = $(if($w -eq 'latest'){ "$Releases/latest/download/$BuilderJar" } else { "$Releases/download/test/$BuilderJar" })
      try { Net $u { Invoke-WebRequest -Uri $u -OutFile $bj -UseBasicParsing -ErrorAction Stop } }
      catch { Log "빌더 다운로드 실패: $u $($_.Exception.Message)"; Remove-Item -Force -LiteralPath $bj -ErrorAction SilentlyContinue; if($script:NetMsg){ break }; continue }
      try {
        $r = Invoke-WebRequest -Uri "$Api/$w" -UseBasicParsing -TimeoutSec 15 -Headers @{ 'User-Agent' = 'i30pd-installer' } -ErrorAction Stop
        $ba = @(([Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json).assets | Where-Object { $_.name -eq $BuilderJar })[0]
      } catch { Log "빌더 릴리스 정보 다운로드 실패($w): $($_.Exception.Message)" }
      break
    }
    if(Test-Path -LiteralPath $bj){
      $len = (Get-Item -LiteralPath $bj).Length; $sha = Sha $bj
      if(-not $ba -or -not $ba.digest -or $len -ne [int64]$ba.size -or $ba.digest -ne "sha256:$sha"){
        Log "빌더 확인 실패: 릴리스 정보 $($ba.size) B $($ba.digest), 다운로드한 파일 $len B sha256:$sha"; Remove-Item -Force -LiteralPath $bj
        BDie "빌더($BuilderJar)가 릴리스 정보(크기·SHA-256)와 맞는지 확인하지 못해 쓰지 않습니다. 다시 실행해 보세요." 2 }
    }
  }
  $ok = $false; if(Test-Path $bj){ $fs=[IO.File]::OpenRead($bj); $mg=New-Object byte[] 2; [void]$fs.Read($mg,0,2); $fs.Close(); $ok=($mg[0] -eq 0x50 -and $mg[1] -eq 0x4B) }
  if(-not $ok){ BDie "빌더($BuilderJar)를 다운로드하지 못했습니다. $Releases" 2 }

  Note '③ 고치기 (1~2분)' White
  $bo = (& $java -jar $bj $cap $td $outApk 2>&1 | Out-String); $rc = $LASTEXITCODE; Log $bo
  if($rc -eq 3){ BDie "확인되지 않은 SystemUI 빌드라 멈춥니다. 차에는 아무것도 바꾸지 않았습니다.`n$($bo.Trim())" 3 }
  if($rc -ne 0 -or -not (Test-Path $outApk)){ BDie "고치는 중 멈췄습니다(코드 $rc). 차에는 아무것도 바꾸지 않았습니다.`n$($bo.Trim())" 1 }
  Note "  $(($bo.Trim() -split "`r?`n")[-1])" DarkGray

  Note '④ 설치' White
  $remote = '/data/local/tmp/SystemUI-1s.apk'
  $o = AdbWait 60 '전송 (USB)' @('-s',$serial,'push',$outApk,$remote)
  if($null -eq $o){ BootClean; Stuck '시동 안내 전송' 'USB로 파일을 보내다 멈췄습니다. 케이블·포트를 바꾸고 Factory Test부터 다시 한 뒤 실행하세요.' }
  $o = AdbWait 120 '설치 (내비)' @('-s',$serial,'shell','pm','install','-r',$remote)
  AdbWait 15 '정리' @('-s',$serial,'shell','rm','-f',$remote) | Out-Null
  BootClean
  if($null -eq $o){ Stuck '시동 안내 설치' $BootHint }
  $p = SysUiPath; $vc = SysUiCode
  if($o -notmatch 'Success' -or $p -notmatch '^/data/app/' -or $vc -ne '18'){ Die "설치되지 않았습니다 (지금: $p, versionCode $vc):`n$("$o".Trim())" 1 }
  Note '설치 완료.' Green
  Note '시동을 완전히 끄고(문을 잠가 내비가 꺼질 때까지) 다시 켜면 그때부터 안내 화면이 약 1초 뒤 닫힙니다.' Green
  Note '후방 카메라·검은 화면이 먼저 떠 있으면 그게 끝난 뒤 1초입니다(순정 동작).' Gray
  Note '되돌리기: 설치기 5번(시동 안내 화면 원래대로). 내비 소프트웨어 업데이트 전에 꼭 되돌리세요.' Yellow
  UsbOffNote; Done '시동을 완전히 껐다 켜면 안내 화면이 약 1초 뒤 닫힙니다.'
}

if($build -eq $LowBuild){
  Note '블루링크 없는 내비(LOW 보드) — 설치가 확인된 빌드입니다.' DarkGray
} elseif($build -eq $OldBuild){
  Note '블루링크 내비 2024-02 빌드 — 설치와 값이 확인된 빌드입니다.' DarkGray
} elseif($build -and $build -ne $VerifiedBuild -and -not $Uninstall -and -not $BootFast -and -not $BootFastRemove){   # BootFast checks the SystemUI files themselves   # removing needs no "values may be wrong" question
  Note "주의: 검증된 빌드($VerifiedBuild)와 다릅니다. 값이 틀릴 수 있습니다." Yellow
  if(-not (Ask '그래도 계속할까요?')){ Cancel }
}

# --- 삭제 모드 --------------------------------------------------------------
if($Uninstall){
  Head '앱 삭제'
  # 계기판의 내비 패치가 깔려 있으면 고친 내비가 /data/app에 있다(순정은 /system/app). 되돌리기(원래대로)는 계기판만 할 수 있어,
  # 패치가 남아 있으면 아무것도 지우지 않고 멈춘다. 내비를 못 찾거나 답이 없으면 그대로 진행한다(아래에서 연결 끊김을 잡는다).
  if(([string](Adb '-s' $serial 'shell' 'pm' 'path' 'com.mnsoft.navi') -replace '\s','') -match '^package:/data/app/'){
    Die ("내비 패치가 설치돼 있습니다. 차 화면에서 계기판 → 설정 → 내비 → 원래대로 를 먼저 한 뒤 다시 삭제하세요.`n" +
         "지금은 아무것도 지우지 않았습니다.") 1 }
  # '내 앱'이 ☆ 버튼을 계기판으로 돌려 놨으면 순정 "없음"으로 되돌린다(앱이 사라지면 ☆가 아무것도 안 하게 됨).
  # IModeManager.setCustomKey(트랜잭션 34): '내 앱'과 같은 호출, 서비스 쪽 권한 검사 없음.
  if($pv['persist.sys.key.custom'] -eq 'com.veloster.carplayhub.STAR_KEY'){
    Adb '-s' $serial 'shell' 'service' 'call' 'com.hkmc.micom.mode' '34' 's16' 'com.mobis.intent.action.CUSTOM_SHORTCUT' | Out-Null
    if((Adb '-s' $serial 'shell' 'getprop' 'persist.sys.key.custom').Trim() -eq 'com.veloster.carplayhub.STAR_KEY'){
      Note '☆ 버튼: 되돌리지 못했습니다. 삭제 뒤 ☆를 길게 눌러 설정 화면에서 기능을 다시 고르세요.' Yellow
    } else { Note '☆ 버튼: 원래대로(없음) 되돌림' Green }
  }
  # 시동 안내 1초(설치기 4번)가 깔려 있으면 함께 되돌릴지 묻는다(-Yes면 되돌림: 삭제는 순정으로 돌아가는 것).
  $sysUiKept = $false
  if((SysUiPath) -match '^/data/app/' -and (SysUiCode) -eq '18'){
    if(Ask '시동 안내 화면 1초(설치기 4번)도 순정으로 되돌릴까요?'){
      $o = AdbWait 90 '시동 안내 화면 되돌리기' @('-s',$serial,'uninstall','com.android.systemui')
      if((SysUiPath) -match '^/system/'){ Note '시동 안내 화면: 순정으로 되돌림' Green } else { Note "시동 안내 화면: 되돌리지 못했습니다. 설치기 5번으로 다시 해 보세요. $("$o".Trim())" Yellow; $sysUiKept = $true }
    } else { Note '시동 안내 화면 1초는 그대로 둡니다(되돌리기: 설치기 5번).' Gray; $sysUiKept = $true }
  }
  foreach($app in $Apps){
    $o = AdbWait 60 "$($app.name) 삭제" @('-s',$serial,'uninstall',$app.pkg)
    if($null -eq $o){ Stuck "$($app.name) 삭제(내비)" '차 화면에 확인 창이 떠 있으면 누르고, 없으면 시동을 껐다 켠 뒤 다시 실행하세요.' }
    if($o -match 'Success'){ Note "$($app.name): 삭제됨" Green; continue }
    # Not Success: either it was never installed or the uninstall failed. pm path tells the two apart.
    $p = AdbWait 30 "$($app.name) 확인" @('-s',$serial,'shell','pm','path',$app.pkg)
    if($null -ne $p -and $p -match 'package:'){ Die "$($app.name) 삭제 실패 (앱이 아직 차에 있습니다):`n$($o.Trim())" 1 }
    # pm path prints nothing for an app that is not there. Anything else (an adb error, no answer) is a lost connection, not a removed app.
    if($null -eq $p -or $p.Trim() -ne ''){ Die "차와 연결이 끊긴 것 같습니다. $($app.name) 삭제를 확인하지 못했습니다.`n케이블을 확인하고 다시 실행하세요.`n$("$p".Trim())" 1 }
    Note "$($app.name): 설치돼 있지 않음" Gray
  }
  if($sysUiKept){ Note '앱 삭제 완료. 시동 안내 화면 1초만 남아 있습니다(설치기 5번으로 되돌리기).' Green }
  else { Note '삭제 완료. 순정 상태로 돌아갔습니다.' Green }
  UsbOffNote; Done $(if($sysUiKept){ '앱을 지웠습니다. 시동 안내 화면 1초는 남아 있습니다(5번으로 되돌리기).' } else { '삭제 완료. 순정 상태로 돌아갔습니다.' })
}

# --- 설치 -------------------------------------------------------------------
Head '4) 앱 설치'
# adb install 대신 ① 전송(push) ② 설치(pm install) 두 단계로 나눠, 멈추면 USB 쪽인지 내비 쪽인지 바로 갈린다.
$pushHint = 'USB로 파일을 보내다 멈췄습니다. 케이블·노트북 포트(USB 2.0 권장)를 바꾸고 Factory Test부터 다시 한 뒤 실행하세요.'
$pmHint = '내비가 설치를 끝내지 않았습니다. 차 화면에 확인 창이 떠 있으면 누르고, 없으면 시동을 껐다 켠 뒤 다시 실행하세요.'
foreach($app in $Apps){
  $apk = $app.path; $remote = "/data/local/tmp/$($app.apk)"
  # 내비는 설치한 APK를 바이트 그대로 보관한다: 받아 와서 같으면 같은 버전이니 건너뛴다.
  $pp = ((Adb '-s' $serial 'shell' 'pm' 'path' $app.pkg) -replace '\s','') -replace '^package:',''
  $have = Join-Path $LogDir "installed_$($app.apk)"; Remove-Item -LiteralPath $have -ErrorAction SilentlyContinue
  if($pp -match '^/.+\.apk$' -and $null -ne (AdbWait 60 "$($app.name) 설치된 파일 비교" @('-s',$serial,'pull',$pp,$have)) -and
     (Test-Path $have) -and (Get-FileHash $have).Hash -eq (Get-FileHash $apk).Hash){
    Note "$($app.name): 이미 같은 버전이 설치돼 있습니다 — 건너뜀" Green; continue
  }
  Note ("{0} ({1} KB)" -f $app.name, [math]::Round((Get-Item $apk).Length / 1KB)) White
  # 전송 중 1초마다 차에 쌓인 파일 크기를 읽어 진행 바로 (adb push는 화면이 아니면 진행을 찍지 않는다)
  $size = (Get-Item $apk).Length; $adbX = $script:adbExe; $sr = $serial
  $sent = { $l = [string](& $adbX -s $sr shell ls -l $remote 2>$null); if($l -match '\s(\d+)\s+\d{4}-\d\d-\d\d'){ [int]([int64]$Matches[1] * 100 / $size) } }.GetNewClosure()
  $o = AdbWait 60 '① 전송 (USB)' @('-s',$serial,'push',$apk,$remote) $sent
  if($null -eq $o){ Stuck "$($app.name) ① 전송" $pushHint }
  if($o -match 'error|failed|No such'){ Die "$($app.name) 전송 실패:`n$($o.Trim())" 1 }
  # 이전 버전으로(9번): 바꾸기 전 계기판을 옆 이름으로 남기고, 설치가 된 뒤에만 먼저 남긴 것과 바꾼다. 잘린 복사(공간 부족)는 버린다.
  $kept = $false
  if($app.pkg -eq 'com.veloster.dashboard' -and $pp -match '^/.+\.apk$' -and (Test-Path $have)){
    AdbWait 60 '이전 버전 남기기' @('-s',$serial,'shell',"cat $pp > $PrevNew") | Out-Null
    $kept = ([string](Adb '-s' $serial 'shell' 'ls' '-l' $PrevNew)) -match "\s$((Get-Item $have).Length)\s+\d{4}-"
    if(-not $kept){ AdbWait 15 '정리' @('-s',$serial,'shell','rm','-f',$PrevNew) | Out-Null; Note '이전 버전: 이번 것은 못 남김 (먼저 남긴 것은 그대로)' Gray }
  }
  Bar '② 설치 (내비)' -1   # 창 설치기: 내비는 끝날 때까지 아무것도 알려 주지 않아 흐르는 막대
  $o = AdbWait 120 '② 설치 (내비)' @('-s',$serial,'shell','pm','install','-r',$remote)
  BarEnd
  if($null -eq $o){ Stuck "$($app.name) ② 설치" $pmHint }
  if($kept -and $o -match 'INSUFFICIENT_STORAGE'){   # 공간 부족: 방금 남긴 것을 비우고 한 번 더
    AdbWait 15 '정리' @('-s',$serial,'shell','rm','-f',$PrevNew) | Out-Null; $kept = $false
    $o = AdbWait 120 '② 설치 (내비)' @('-s',$serial,'shell','pm','install','-r',$remote)
    if($null -eq $o){ Stuck "$($app.name) ② 설치" $pmHint }
  }
  # Only a signature clash is fixed by uninstalling; any other failure (storage full, ...) must not remove the working app.
  if($o -match 'INCONSISTENT_CERTIFICATES|UPDATE_INCOMPATIBLE'){
    Note "$($app.name): 기존에 다른 서명으로 설치돼 있습니다." Yellow
    if(Ask '지우고 다시 설치할까요? (앱 설정도 지워집니다)'){
      $u = AdbWait 60 '기존 앱 삭제' @('-s',$serial,'uninstall',$app.pkg)
      if($null -eq $u){ Stuck "$($app.name) 기존 앱 삭제" $pmHint }
      if($u -notmatch 'Success'){ Die "$($app.name) 기존 앱 삭제 실패:`n$($u.Trim())" 1 }
      $o = AdbWait 120 '② 설치 (내비)' @('-s',$serial,'shell','pm','install','-r',$remote)
      if($null -eq $o){ Stuck "$($app.name) ② 설치" $pmHint }
    }
  }
  AdbWait 15 '정리' @('-s',$serial,'shell','rm','-f',$remote) | Out-Null
  if($kept){ $mv = $(if($o -match 'Success'){ @('mv',$PrevNew,$PrevTmp) } else { @('rm','-f',$PrevNew) }); AdbWait 15 '정리' (@('-s',$serial,'shell') + $mv) | Out-Null }
  if($o -match 'Success'){ Note "$($app.name) 설치 완료" Green }
  elseif($o -match 'VERSION_DOWNGRADE'){ Die "$($app.name) 설치 실패:`n$($o.Trim())`n정식으로 돌아가려면 [삭제] 뒤 설치" 1 }   # 테스트 → 정식: 내 앱 versionCode가 내려감(-d는 실차 확인 뒤, owner 12-12)
  else { Die "$($app.name) 설치 실패:`n$($o.Trim())" 1 }
}
Note "지금 차에 설치된 버전: $(Versions)" Green
if($Fonts -or (AskNo $FontAsk)){ FontPackCar }

# --- '내 앱' 실행 -----------------------------------------------------------
Head "5) '내 앱' 실행"
Adb '-s' $serial 'shell' 'am' 'start' '-n' 'com.veloster.carplayhub/.HubActivity' | Out-Null
# 돌아갈 길: 계기판이 플로팅 창 켬/끔을 '내 앱'에 알리고, 플로팅·바로가기·☆·MODE가 모두 꺼져 있으면 '내 앱'이 바로가기 버튼을 켠다
# (판정은 앱 QuickEntryPolicy.wayBackNeeded 한 곳). 처음 설치는 업데이트 방송이 없어 여기서 묻는다. -f 32 = 한 번도 안 연 앱에도.
Adb '-s' $serial 'shell' 'am' 'broadcast' '-f' '32' '-n' 'com.veloster.dashboard/.BootReceiver' '-a' 'com.veloster.dashboard.WAY_BACK_ASK' | Out-Null
Write-Host ''
Note "완료! 차 화면 '내 앱'에서  바로가기 버튼 → 버튼 + 알림 → 저장  을 고르면" Green
Note "노트북 없이 가장자리 '계기판' 버튼으로 대시보드가 열립니다." Green
UsbOffNote
Done "차 화면에 '내 앱'이 열립니다."
