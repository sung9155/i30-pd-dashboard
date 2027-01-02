<#
  i30 PD 대시보드 창 설치기 — Windows. 사용자는 ZIP 맨 위의 "i30 PD 설치.cmd"를 더블클릭한다(이 파일은 그 옆 files 폴더, 원작 installer/gui.ps1을 옮겨 고친 것).
  창 하나(번호 입력·Enter 없음)에서 단추를 누르면 같은 폴더의 install.ps1을 -Gui로 숨은 창에서 돌리고 그 출력을 줄 단위로
  기록 칸에 보여 준다. 설치 규칙은 모두 install.ps1에 있고 이 파일은 화면만 맡는다. 콘솔 설치기(files 폴더의 설치.cmd 등)는 그대로 둔다.
  콘솔 번호 → 단추: 1) 정식·2) 테스트 = [설치할 버전] + [설치], 3) = [진단 기록], 4)·5) = [시동 안내 화면 (고급)]의 두 단추,
  삭제.cmd = [삭제], 6) = [USB 업데이트 메모리 만들기](-UsbStick, 고른 버전), 7)·8) = [계기판 띄우기]·[내 앱 띄우기](-Launch dash|hub). 새 설치기: 창이 뜨면 install.ps1 -CheckUpdate를 숨은 창에서 돌려 '@@UPDATE <버전>'이 오면 [업데이트]를
  보이고, 누르면 -Gui -Update가 설치기 파일을 바꾼 뒤 '@@OPEN <새 i30 PD 설치.cmd>'를 알린다. 이 창은 그것을 열고 닫힌다.
  install.ps1 -Gui 상태 줄: @@STEP <제목>  @@WAIT <초> <안내>  @@ASK <질문>(예/아니오 창 → y/n을 표준 입력으로)  @@FILE <경로>
                         @@PROG <0..100|-1> <안내>(진행 바, -1 = 흐르는 막대)  @@PROG off(숨김)
                         @@DONE ok|fail <내용>
  시험용 환경 변수(test/run.sh win): VN_GUI_SMOKE=<파일>  창이 뜨면 제목·버전 줄·기록 칸 높이를 그 파일에 쓰고 닫는다.
    VN_GUI_MAXH=<px>  창 높이를 그 값까지로(작은 화면 흉내, W1은 788 = 768 화면).
    VN_GUI_AUTORUN=install|uninstall|diag|bootfast|bootfastremove|update|usb|launchdash|launchhub  창이 뜨면 바로 그 단추를 누른다(확인 창 없이).
    VN_GUI_CHANNEL=test  [설치할 버전]을 테스트로.
    VN_GUI_ANSWER=y|n  @@ASK에 창 대신 이 답(없으면 n).  VN_GUI_ARGS  install.ps1에 덧붙일 인자(가짜 adb 등).
    AUTORUN이 끝나면 VN_GUI_SMOKE 파일에 기록 칸 전체와 'BANNER ok|fail <내용>'을 쓰고 닫는다.
  Windows 기본 powershell.exe(5.1) + WinForms만 쓴다. 이 파일은 UTF-8 BOM + CRLF로 둔다(5.1이 한글을 읽도록).
#>
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()

$ROOT = Split-Path -Parent $MyInvocation.MyCommand.Path
$Script = Join-Path $ROOT 'install.ps1'
$UsbOff = "USB 디버깅 끄기: 시동을 껐다 켜면 저절로 꺼집니다 (계기판 '시동 때 USB 디버깅 켜기'가 꺼져 있을 때). 바로 끄려면 Factory Test에서 0A 01 → 65 00 → 0A 02 (또는 '내 앱' → USB 디버깅 → OFF)"
$Smoke = $env:VN_GUI_SMOKE; $Auto = $env:VN_GUI_AUTORUN

# 이 설치기의 버전·채널 (install.ps1 맨 위의 두 줄)
$verText = '설치기 파일(install.ps1)이 없습니다. 설치기 ZIP을 다시 다운로드해 압축을 푸세요.'
if(Test-Path -LiteralPath $Script){
  $src = [IO.File]::ReadAllText($Script)
  $v = ([regex]::Match($src, "\`$InstallerVersion = '([^']+)'")).Groups[1].Value
  $c = ([regex]::Match($src, "\`$InstallerChannel = '([^']+)'")).Groups[1].Value
  $verText = "설치기 $v · " + $(if($c -eq 'test'){ '테스트 채널(test 사전 배포에서 새 설치기를 찾습니다)' } else { '정식 채널' })
}

$font = New-Object System.Drawing.Font('Malgun Gothic', 10)
$bold = New-Object System.Drawing.Font('Malgun Gothic', 10, [System.Drawing.FontStyle]::Bold)
$form = New-Object System.Windows.Forms.Form
$form.Text = 'i30 PD 대시보드 설치'
$form.Font = $font
$form.ClientSize = New-Object System.Drawing.Size(740, 860)
$form.MinimumSize = New-Object System.Drawing.Size(620, 680)
$form.StartPosition = 'CenterScreen'
if($env:VN_GUI_MAXH){ $form.MaximumSize = New-Object System.Drawing.Size(4000, [int]$env:VN_GUI_MAXH) }   # 시험: 작은 화면(768)처럼 창 높이를 막는다

$layout = New-Object System.Windows.Forms.TableLayoutPanel
$layout.Dock = 'Fill'; $layout.Padding = New-Object System.Windows.Forms.Padding(12); $layout.ColumnCount = 1
$form.Controls.Add($layout)
function Row($control, [string]$sizeType = 'AutoSize', [float]$h = 0){
  $control.Dock = 'Fill'; $control.Margin = New-Object System.Windows.Forms.Padding(0, 2, 0, 2)   # 줄 사이 4 px: 높이 768 화면에서 기록 칸 100 px 이상(run.sh W1, VN_GUI_MAXH)
  $style = New-Object System.Windows.Forms.RowStyle([System.Windows.Forms.SizeType]::$sizeType, $h)
  # 줄 번호를 정해 넣는다. 자동 배치에 맡기면 처음에 숨긴 완료 칸($banner)이 나중에 보일 때 기록 칸 뒤의
  # '남은 공간 전부' 줄로 밀려 기록 칸이 한 줄로 찌그러진다(원작 2ba017c, Windows 실기 화면).
  $layout.RowCount = $layout.RowStyles.Add($style) + 1; $layout.Controls.Add($control, 0, $layout.RowCount - 1)
}
function Label([string]$t, $f = $font, $color = [System.Drawing.Color]::Black){
  $l = New-Object System.Windows.Forms.Label; $l.Text = $t; $l.Font = $f; $l.ForeColor = $color; $l.AutoSize = $true
  $l.MaximumSize = New-Object System.Drawing.Size(700, 0); return $l
}
function New-Box([string]$t){ $g = New-Object System.Windows.Forms.GroupBox; $g.Text = $t; $g.AutoSize = $true; return $g }
function New-Flow(){ $p = New-Object System.Windows.Forms.FlowLayoutPanel; $p.AutoSize = $true; $p.Dock = 'Fill'; return $p }
function Btn($panel, [string]$t, [int]$w = 120){ $b = New-Object System.Windows.Forms.Button; $b.Text = $t; $b.Size = New-Object System.Drawing.Size($w, 40); $panel.Controls.Add($b); return $b }

Row (Label 'i30 PD 대시보드 설치' (New-Object System.Drawing.Font('Malgun Gothic', 15, [System.Drawing.FontStyle]::Bold)))
$verLabel = Label $verText $bold ([System.Drawing.Color]::FromArgb(0, 90, 140)); Row $verLabel
Row (Label '현대자동차 공식 앱이 아닙니다. 순정 시스템에 앱을 설치하는 작업이라 보증/AS 불이익이 있을 수 있고 책임은 본인에게 있습니다. 모든 작업은 정차 · 시동 켠 상태에서 하세요.' $font ([System.Drawing.Color]::FromArgb(150, 90, 0)))

# 차 화면에서 사람이 직접 (콘솔의 '2) 차 화면에서 먼저'와 같은 순서)
$steps = New-Box '차 화면에서 먼저 (직접)'
$sl = New-Object System.Windows.Forms.TableLayoutPanel; $sl.Dock = 'Fill'; $sl.AutoSize = $true; $sl.ColumnCount = 2
[void]$sl.ColumnStyles.Add((New-Object System.Windows.Forms.ColumnStyle([System.Windows.Forms.SizeType]::Percent, 100)))
[void]$sl.ColumnStyles.Add((New-Object System.Windows.Forms.ColumnStyle([System.Windows.Forms.SizeType]::AutoSize)))
$stepText = Label ("1. 설정 → 시스템 정보 → 저장 공간 화면`n" +
  "2. 내용 영역 좌하단 모서리 5회 → 우하단 모서리 1회 탭(엔지니어 모드)`n" +
  "   암호(차 날짜의 연도로): 2026년 0567, 2027년 1278(실차 확인 전). 안 맞으면 다른 해`n" +
  "3. Diagnosis → Factory Test 에서 오른쪽 세 줄을 한 줄씩 입력하고 매번 SEND`n" +
  "   (SEND 뒤 칸은 직접 지움. 자판의 [확인]은 누르지 않음)`n" +
  "4. USB A-A 케이블로 차와 이 PC를 연결한 뒤 아래 [설치] (C-C 케이블은 안 됨)`n" +
  "   ('내 앱'이 있으면 '내 앱' → USB 디버깅 → ON 으로 2·3번 대신)")
$stepText.MaximumSize = New-Object System.Drawing.Size(540, 0)
$codes = New-Object System.Windows.Forms.TextBox
$codes.Multiline = $true; $codes.ReadOnly = $true; $codes.Text = "0A 01`r`n65 01`r`n0A 02"
$codes.Font = New-Object System.Drawing.Font('Consolas', 13, [System.Drawing.FontStyle]::Bold); $codes.Size = New-Object System.Drawing.Size(110, 80)
$copy = New-Object System.Windows.Forms.Button; $copy.Text = '복사'; $copy.AutoSize = $true
$copy.Add_Click({ [System.Windows.Forms.Clipboard]::SetText("0A 01`r`n65 01`r`n0A 02"); $copy.Text = '복사됨' })
$codeBox = New-Object System.Windows.Forms.FlowLayoutPanel; $codeBox.FlowDirection = 'TopDown'; $codeBox.AutoSize = $true
$codeBox.Controls.Add($codes); $codeBox.Controls.Add($copy)
$sl.Controls.Add($stepText, 0, 0); $sl.Controls.Add($codeBox, 1, 0)
$steps.Controls.Add($sl)
Row $steps

# 받을 버전 (콘솔 1·2번)
$chGroup = New-Box '설치할 버전 ([설치]와 [USB 업데이트 메모리 만들기]에 쓰입니다)'; $chFlow = New-Flow
$stable = New-Object System.Windows.Forms.RadioButton; $stable.Text = '정식 (권장) — 실차에서 확인된 버전'; $stable.AutoSize = $true; $stable.Checked = $true
$test = New-Object System.Windows.Forms.RadioButton; $test.Text = '테스트 — 새 기능, 아직 실차 검증 전'; $test.AutoSize = $true
$chFlow.Controls.Add($stable); $chFlow.Controls.Add($test); $chGroup.Controls.Add($chFlow)
if($env:VN_GUI_CHANNEL -eq 'test'){ $test.Checked = $true }
Row $chGroup

# 단추
$buttons = New-Flow; $buttons.Dock = 'Fill'
$installBtn = Btn $buttons '설치'; $installBtn.Font = $bold; $installBtn.BackColor = [System.Drawing.Color]::FromArgb(61, 220, 132)
$removeBtn = Btn $buttons '삭제'; $diagBtn = Btn $buttons '진단 기록'; $cancelBtn = Btn $buttons '취소'; $cancelBtn.Enabled = $false
$fileBtn = Btn $buttons '파일 보기'; $fileBtn.Visible = $false
$updateBtn = Btn $buttons '업데이트' 150; $updateBtn.Visible = $false; $updateBtn.BackColor = [System.Drawing.Color]::FromArgb(255, 214, 102)
Row $buttons

# USB 업데이트 메모리 (콘솔 6번): 차·케이블 없이, 고른 버전의 업데이트를 USB 메모리에
# 상자 없이 한 줄: 기록 칸 높이를 지킨다(작은 화면의 CI에서 W1이 100 px 아래로 내려가지 않게)
$usbFlow = New-Flow
$usbBtn = Btn $usbFlow 'USB 업데이트 메모리 만들기' 210; $usbBtn.Height = 34
$usbText = Label "차에서: 시동 켜고 정차 → USB 메모리 꽂기 → [설치] → [지금 설치]" (New-Object System.Drawing.Font('Malgun Gothic', 9))
$usbText.MaximumSize = New-Object System.Drawing.Size(490, 0); $usbText.Margin = New-Object System.Windows.Forms.Padding(6, 10, 0, 0)
$usbFlow.Controls.Add($usbText)
Row $usbFlow

# 앱 띄우기 (콘솔 7·8번): 아이콘·바로가기가 사라졌을 때 설치된 앱을 차 화면에 연다. 상자 없이 한 줄(기록 칸 높이, 위 USB 줄과 같은 이유)
$launchFlow = New-Flow
$dashBtn = Btn $launchFlow '계기판 띄우기' 150; $dashBtn.Height = 34
$hubBtn = Btn $launchFlow '내 앱 띄우기' 150; $hubBtn.Height = 34
$backBtn = Btn $launchFlow '이전 버전으로' 150; $backBtn.Height = 34   # 콘솔 9번
$launchText = Label '아이콘이 사라졌을 때' (New-Object System.Drawing.Font('Malgun Gothic', 9))
$launchText.Margin = New-Object System.Windows.Forms.Padding(6, 10, 0, 0)
$launchFlow.Controls.Add($launchText)
Row $launchFlow

# 시동 안내 화면 (콘솔 4·5번)
$adv = New-Box '시동 안내 화면 (고급, 콘솔 설치기 4·5번)'
$al = New-Object System.Windows.Forms.TableLayoutPanel; $al.Dock = 'Fill'; $al.AutoSize = $true; $al.ColumnCount = 1
$advText = Label ("시동 때 뜨는 순정 안내 화면을 10초 대신 약 1초 뒤 닫히게 합니다(순정 SystemUI를 이 PC에서 고쳐 설치, 처음엔 " +
  "Java·도구 약 50 MB를 다운로드). 내비 소프트웨어 업데이트 전에는 꼭 [5번: 원래대로]를 먼저 하세요.")
$advText.MaximumSize = New-Object System.Drawing.Size(680, 0)
$advFlow = New-Flow
$fastBtn = Btn $advFlow '4번: 10초 → 1초' 170; $stockBtn = Btn $advFlow '5번: 원래대로' 170
$al.Controls.Add($advText, 0, 0); $al.Controls.Add($advFlow, 0, 1); $adv.Controls.Add($al)
Row $adv

$status = Label '' $bold ([System.Drawing.Color]::FromArgb(180, 100, 0))
Row $status
$bar = New-Object System.Windows.Forms.ProgressBar; $bar.Minimum = 0; $bar.Maximum = 100; $bar.Height = 22; $bar.Visible = $false
$bar.MarqueeAnimationSpeed = 30
Row $bar
$banner = Label '' $bold; $banner.Visible = $false; $banner.Padding = New-Object System.Windows.Forms.Padding(8)
Row $banner

$log = New-Object System.Windows.Forms.TextBox
$log.Multiline = $true; $log.ReadOnly = $true; $log.ScrollBars = 'Vertical'; $log.WordWrap = $true
$log.Font = New-Object System.Drawing.Font('Malgun Gothic', 9); $log.BackColor = [System.Drawing.Color]::White
Row $log 'Percent' 100
$intro = "[설치]는 i30 PD와 시험 차종(아반떼 AD·AD 후기형, 벨로스터 JS, 쏘나타 뉴 라이즈, 그랜저 IG·IG 후기형, 코나, 투싼 TL 후기형, 베뉴, 싼타페 TM, i40, 맥스크루즈, 쏘나타 뉴 라이즈·아이오닉 하이브리드와 플러그인, 그랜저 IG 하이브리드)에만 두 앱을 설치합니다(시험 차종은 실차에서 확인 전). 차가 아닌 기기에는 아무것도 하지 않습니다.`r`n" +
  "[진단 기록]은 차를 읽기만 해서 문제를 알릴 때 보낼 파일을 바탕화면에 만듭니다(다른 차종도).`r`n" +
  "[USB 업데이트 메모리 만들기]는 차와 잇지 않고, 이 PC에 꽂은 USB 메모리에만 씁니다(내장·외장 하드는 목록에 없음).`r`n" +
  "[계기판 띄우기]·[내 앱 띄우기]는 설치된 앱을 차 화면에 열기만 합니다(아이콘이 사라졌을 때).`r`n" +
  "콘솔(번호 입력)이 편하면 files 폴더의 설치.cmd를 쓰세요.`r`n"
$log.AppendText($intro)

# --- 자식 프로세스 (install.ps1 -Gui) ---------------------------------------------
$script:proc = $null; $script:outTask = $null; $script:errTask = $null; $script:done = $false; $script:file = $null
$script:waitMsg = $null; $script:waitBase = 0; $script:waitAt = [Diagnostics.Stopwatch]::new(); $script:lastSaid = ''
$script:mode = ''; $script:openPath = $null
$PS = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'

function Say([string]$m){ $log.AppendText($m + "`r`n") }
function Idle([bool]$on){ foreach($b in $installBtn, $removeBtn, $diagBtn, $updateBtn, $fastBtn, $stockBtn, $usbBtn, $dashBtn, $hubBtn, $backBtn, $stable, $test){ $b.Enabled = $on }; $cancelBtn.Enabled = -not $on }
function Finish([bool]$ok, [string]$msg){
  if($script:done){ return }; $script:done = $true
  $status.Text = ''; $script:waitMsg = $null; $bar.Visible = $false
  $banner.BackColor = $(if($ok){ [System.Drawing.Color]::FromArgb(210, 245, 220) } else { [System.Drawing.Color]::FromArgb(250, 215, 210) })
  $launch = $script:mode -like 'launch*'   # 앱 띄우기: 짧게(설치 안 됨은 고장이 아니라 보낼 것 없음, USB 디버깅은 계속 쓸 수 있게 둔다)
  $banner.Text = $(if($ok){ "완료했습니다. $msg" } elseif(($launch -and $msg -like '설치 안 됨*') -or $msg -like '* 연결 안 됨 · *'){ $msg } else { "중단했습니다: $msg`n$(if($script:file){ '[파일 보기]의 기록 파일을' } else { '기록 칸 내용을' }) 보내 주시면 원인을 볼 수 있습니다." }) +
    $(if($script:mode -ne 'update' -and $script:mode -ne 'usb' -and -not $launch){ "`n$UsbOff" } else { '' })
  $banner.Visible = $true
  Idle $true
  if($Smoke -and $Auto){ [IO.File]::WriteAllText($Smoke, $log.Text + "`r`nBANNER $(if($ok){ 'ok' } else { 'fail' }) $msg`r`n", (New-Object Text.UTF8Encoding $false)); $form.Close(); return }
  # 업데이트를 받았으면 새 창 설치기를 열고 이 창은 닫는다.
  if($ok -and $script:mode -eq 'update' -and $script:openPath){
    try { Start-Process -FilePath $script:openPath -WorkingDirectory (Split-Path -Parent $script:openPath); $form.Close() } catch { Say "새 설치기를 열지 못했습니다: $($_.Exception.Message)`r`n직접 여세요: $($script:openPath)" }
  }
}
$Defaults = @{ install = "차 화면에 '내 앱'이 열립니다."; uninstall = '삭제했습니다.'; diag = '진단 기록 파일을 만들었습니다([파일 보기]).'
               bootfast = '시동 안내 화면 1초를 설치했습니다.'; bootfastremove = '시동 안내 화면을 원래대로 했습니다.'; update = '이미 최신 설치기입니다.'
               usb = 'USB 메모리에 업데이트를 넣었습니다. 안전하게 꺼낸 뒤 차에 꽂으세요.'; launchdash = '계기판 열림'; launchhub = "'내 앱' 열림"; launchback = '이전 버전으로 되돌렸습니다.' }
function Answer([string]$a){
  # ASCII 바이트로 직접 쓴다: StandardInput(StreamWriter)은 콘솔 입력 인코딩이 UTF-8이면 첫 쓰기에 BOM을 붙인다(원작 a2f08a1).
  try { $b = [Text.Encoding]::ASCII.GetBytes("$a`r`n"); $script:proc.StandardInput.BaseStream.Write($b, 0, $b.Length); $script:proc.StandardInput.BaseStream.Flush() } catch {}
}
function Line([string]$l){
  $l = $l.TrimStart([char]0xFEFF).TrimEnd("`r")
  if($l -match '^@@STEP (.*)$'){ $status.Text = $Matches[1]; $script:waitMsg = $null; return }
  if($l -match '^@@WAIT (\d+) (.*)$'){ $script:waitBase = [int]$Matches[1]; $script:waitMsg = $Matches[2]; $script:waitAt.Restart(); return }
  if($l -match '^@@ASK (.*)$'){
    $q = $Matches[1]
    if($Auto){ $yes = ($env:VN_GUI_ANSWER -eq 'y') }
    else {
      # 바로 앞에 찍힌 줄(주의·안내)을 함께 보여 준다: 질문만으로는 무엇을 묻는지 모를 때가 있다(예: '진행할까요?').
      $text = $(if($script:lastSaid.Trim()){ $script:lastSaid.Trim() + "`n`n" + $q } else { $q })
      $yes = ([System.Windows.Forms.MessageBox]::Show($form, $text, '확인', 'YesNo', 'Question') -eq 'Yes')
    }
    Say "$q → $(if($yes){ '예' } else { '아니오' })"; Answer $(if($yes){ 'y' } else { 'n' })
    return
  }
  if($l -match '^@@PROG off'){ $bar.Visible = $false; return }
  if($l -match '^@@PROG (-?\d+) (.*)$'){
    $p = [int]$Matches[1]; $bar.Visible = $true
    if($p -lt 0){ $bar.Style = 'Marquee' } else { $bar.Style = 'Continuous'; $bar.Value = [math]::Min(100, $p) }
    if(-not $script:waitMsg){ $status.Text = $(if($p -lt 0){ $Matches[2] } else { "$($Matches[2])  $p%" }) }   # 기다림 타이머가 돌면 그 줄을 둔다
    return
  }
  if($l -match '^@@FILE (.*)$'){ $script:file = $Matches[1]; $fileBtn.Visible = $true; return }
  if($l -match '^@@OPEN (.*)$'){ $script:openPath = $Matches[1]; Say "새 설치기: $($Matches[1])"; return }
  if($l -match '^@@DONE ok ?(.*)$'){ $m = $Matches[1].Trim(); if(-not $m){ $m = $Defaults[$script:mode] }; Finish $true $m; return }
  if($l -match '^@@DONE fail ?(.*)$'){ Finish $false $Matches[1]; return }
  if($l -match '^@@'){ return }
  $script:waitMsg = $null
  Say $l; if($l.Trim()){ $script:lastSaid = $l }
}
function Start-Run([string]$mode){
  $script:mode = $mode; $script:done = $false; $script:file = $null; $script:openPath = $null; $script:lastSaid = ''
  $fileBtn.Visible = $false; $banner.Visible = $false; $copy.Text = '복사'; $log.Clear(); Idle $false
  $ch = " -Channel $(if($test.Checked){ 'test' } else { 'stable' })"
  $extra = @{ install = $ch; uninstall = ' -Uninstall'; diag = ' -Diag'
              bootfast = ' -BootFast'; bootfastremove = ' -BootFastRemove'; update = ' -Update'; usb = " -UsbStick$ch"
              launchdash = ' -Launch dash'; launchhub = ' -Launch hub'; launchback = ' -Launch back' }[$mode]
  $psi = New-Object System.Diagnostics.ProcessStartInfo
  $psi.FileName = $PS
  $psi.Arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$Script`" -Gui$extra $env:VN_GUI_ARGS"
  $psi.UseShellExecute = $false; $psi.CreateNoWindow = $true
  $psi.RedirectStandardOutput = $true; $psi.RedirectStandardError = $true; $psi.RedirectStandardInput = $true
  $psi.StandardOutputEncoding = New-Object System.Text.UTF8Encoding($false)
  $psi.StandardErrorEncoding = New-Object System.Text.UTF8Encoding($false)
  $psi.WorkingDirectory = $ROOT
  try { $script:proc = [System.Diagnostics.Process]::Start($psi) } catch { Say "install.ps1을 시작하지 못했습니다: $($_.Exception.Message)"; Finish $false '시작 실패'; return }
  $script:outTask = $script:proc.StandardOutput.ReadLineAsync(); $script:errTask = $script:proc.StandardError.ReadLineAsync()
  $timer.Start()
}

# 화면 스레드에서 0.2초마다: 다 읽힌 줄을 처리하고 다음 줄을 기다린다(창이 멈추지 않게). 기다리는 줄에는 경과 초를 붙인다.
$timer = New-Object System.Windows.Forms.Timer; $timer.Interval = 200
# @@ASK의 예/아니오 창이 떠 있는 동안에도 타이머는 돈다. 다시 들어오지 않게 막고, 줄을 처리하기 전에 다음 줄 읽기를 건다.
# (막지 않으면 같은 @@ASK 줄로 질문 창이 계속 겹쳐 뜨다 '호출 수준 오버플로'로 죽었다 — 원작 2ba017c)
$script:inTick = $false
$timer.Add_Tick({
  if($script:inTick){ return }; $script:inTick = $true
  try {
  if($script:proc){
    for($i = 0; $i -lt 200 -and $script:outTask -and $script:outTask.IsCompleted; $i++){
      $l = $script:outTask.Result
      if($null -eq $l){ $script:outTask = $null; break }
      $script:outTask = $script:proc.StandardOutput.ReadLineAsync(); Line $l
      if(-not $script:proc){ break }
    }
    if(-not $script:proc){ return }
    for($i = 0; $i -lt 200 -and $script:errTask -and $script:errTask.IsCompleted; $i++){
      $l = $script:errTask.Result
      if($null -eq $l){ $script:errTask = $null; break }
      if($l.Trim()){ Say $l }; $script:errTask = $script:proc.StandardError.ReadLineAsync()
    }
    if(-not $script:outTask -and -not $script:errTask -and $script:proc.HasExited){
      if(-not $script:done){ Finish $false "설치기가 끝났습니다(종료 코드 $($script:proc.ExitCode))." }
      $script:proc = $null
    }
  }
  if($script:waitMsg){ $status.Text = "⏳ $($script:waitMsg)  $($script:waitBase + [int]$script:waitAt.Elapsed.TotalSeconds)초" }
  # 새 설치기 확인(창이 뜰 때 한 번): 끝나면 '@@UPDATE <버전>'이 있는지 본다.
  if($script:chk -and $script:chk.HasExited){
    $o = ''; try { $o = $script:chkOut.Result } catch {}
    $script:chk = $null
    if($o -match '@@NET ([^\r\n]+)'){ Say $Matches[1] }
    if($o -match '@@UPDATE (\S+)'){ $script:newVersion = $Matches[1]; $updateBtn.Text = "업데이트 $($Matches[1])"; $updateBtn.Visible = $true
      Say "새 설치기 $($Matches[1])이(가) 나왔습니다. [업데이트 $($Matches[1])]를 누르면 다운로드해 확인한 뒤 새 창 설치기를 엽니다." }
  }
  } finally { $script:inTick = $false }
})

$installBtn.Add_Click({ Start-Run 'install' })
$diagBtn.Add_Click({ Start-Run 'diag' })
$fastBtn.Add_Click({ Start-Run 'bootfast' })      # 설치기가 차를 확인한 뒤 '진행할까요?'를 묻는다(콘솔과 같음)
$stockBtn.Add_Click({ Start-Run 'bootfastremove' })
$usbBtn.Add_Click({ Start-Run 'usb' })   # 설치기가 USB 메모리마다 이름·용량·형식을 보이고 묻는다
$dashBtn.Add_Click({ Start-Run 'launchdash' })
$hubBtn.Add_Click({ Start-Run 'launchhub' })
$backBtn.Add_Click({ Start-Run 'launchback' })
$removeBtn.Add_Click({
  # 콘솔 삭제.cmd는 묻지 않지만, 창에서는 잘못 누르기 쉬워 한 번 묻는다.
  $q = "차에서 대시보드와 '내 앱', 그 설정을 지웁니다.`n`n☆ 버튼을 계기판으로 써 왔다면 원래대로(없음) 되돌립니다. " +
       "시동 안내 화면 1초가 설치돼 있으면 함께 되돌릴지 따로 묻습니다.`n`n지울까요?"
  if([System.Windows.Forms.MessageBox]::Show($form, $q, '삭제', 'YesNo', 'Warning') -eq 'Yes'){ Start-Run 'uninstall' }
})
$updateBtn.Add_Click({
  $q = "새 설치기 $($script:newVersion)을(를) 다운로드합니다.`n`n릴리스 정보의 크기·SHA-256으로 확인한 뒤 설치기 파일을 바꾸고, 새 창 설치기를 열고 이 창은 닫습니다. 차에는 아무것도 하지 않습니다.`n`n다운로드할까요?"
  if([System.Windows.Forms.MessageBox]::Show($form, $q, '업데이트', 'YesNo', 'Question') -eq 'Yes'){ Start-Run 'update' }
})
function Stop-Child(){ if($script:proc -and -not $script:proc.HasExited){ & taskkill.exe /T /F /PID $script:proc.Id *> $null } }
$cancelBtn.Add_Click({ Stop-Child; Say '취소했습니다. 설치 중이었다면 차에서는 그 단계가 끝날 수 있습니다. 다시 실행하면 이어서 맞춥니다.'; Finish $false '취소' })
$fileBtn.Add_Click({ if($script:file){ Start-Process explorer.exe "/select,`"$($script:file)`"" } })
$form.Add_FormClosing({ Stop-Child })

# 창이 뜨면: 숨은 창에서 새 설치기를 확인한다(인터넷이 없으면 아무 일도 없다). 시험 때는 그 대신 단추를 누르거나 닫는다.
$script:chk = $null; $script:chkOut = $null; $script:newVersion = ''
$form.Add_Shown({
  $timer.Start()
  if($Auto){ Start-Run $Auto; return }
  if($Smoke){
    $script:smokeT = New-Object System.Windows.Forms.Timer; $script:smokeT.Interval = 1000
    $script:smokeT.Add_Tick({ $script:smokeT.Stop(); [IO.File]::WriteAllText($Smoke, "$($form.Text)`r`n$($verLabel.Text)`r`nLOG $($log.Height)`r`n", (New-Object Text.UTF8Encoding $false)); $form.Close() })
    $script:smokeT.Start(); return
  }
  try {
    $c = New-Object System.Diagnostics.ProcessStartInfo
    $c.FileName = $PS; $c.Arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$Script`" -CheckUpdate"
    $c.UseShellExecute = $false; $c.CreateNoWindow = $true; $c.RedirectStandardOutput = $true
    $c.StandardOutputEncoding = New-Object System.Text.UTF8Encoding($false); $c.WorkingDirectory = $ROOT
    $script:chk = [System.Diagnostics.Process]::Start($c); $script:chkOut = $script:chk.StandardOutput.ReadToEndAsync()
  } catch {}
})
[void]$form.ShowDialog()
