<#
.SYNOPSIS
  Builds and starts the whole Elevate system at once on Windows, and
  stops it cleanly.

.DESCRIPTION
  Starts, in this order and each in its own window:
    1. central control        (port 8080)
    2. elevators A, B, ...    (port 8081 + position of the letter)
    3. the user interface     (--gui, talks to the central on 8080)
    4. with -Evaluation, the evaluation system (port 8070), which runs
       one scenario and keeps its window open with the results

  Every program runs from its own jar (java -jar target\...jar), which
  Maven builds first, without running the tests.

  With -Evaluation every elevator is started with
  --evaluation http://localhost:8070, so that it sends its events to the
  evaluation system too.

  Each program starts only after the one before it listens on its port.
  Everything is stopped when the window of the user interface is closed,
  or when Enter or Ctrl+C is pressed here. The ports are then checked
  again, so that no program is left running.

  If this window was closed before the stop, run the script with -Stop.

.PARAMETER Floors
  Number of floors of the building (3-200).

.PARAMETER Elevators
  Number of elevators (2-20, letters A-T).

.PARAMETER UiFloor
  The floor where the user interface stands.

.PARAMETER Mvn
  Path of mvn or mvn.cmd, when Maven is neither on the PATH nor in
  MAVEN_HOME nor in IntelliJ IDEA.

.PARAMETER SkipBuild
  Starts what is already built, without running Maven.

.PARAMETER NoUi
  Starts only the central control and the elevators.

.PARAMETER Evaluation
  Also builds and starts the evaluation system, and makes the elevators
  send their events to it. Use it with -NoUi, so that only the requests
  of the scenario are measured.

.PARAMETER Scenario
  Scenario of the evaluation: morning, evening, random or a CSV file.

.PARAMETER Passengers
  Passengers of a generated scenario (1-1000).

.PARAMETER Seed
  Seed of a generated scenario.

.PARAMETER EvaluationArgs
  More options for the evaluation system, e.g. "--timeout 120".

.PARAMETER Stop
  Stops what an earlier run of the script left running, and exits.

.PARAMETER CentralDir
  Folder of central-control. By default the one next to this script.

.PARAMETER ElevatorDir
  Folder of elevator-control. By default the one next to this script.

.PARAMETER UiDir
  Folder of elevator-ui. By default the one next to this script.

.PARAMETER EvaluationDir
  Folder of evaluation-system. By default the one next to this script.

.EXAMPLE
  .\start-system.bat
  .\start-system.bat -Floors 20 -Elevators 4
  .\start-system.bat -NoUi -Evaluation -Scenario morning -Passengers 20
  .\start-system.bat -Stop
#>
[CmdletBinding()]
param(
  [ValidateRange(3, 200)] [int] $Floors = 10,
  [ValidateRange(2, 20)] [int] $Elevators = 2,
  [int] $UiFloor = 0,
  [string] $Mvn,
  [switch] $SkipBuild,
  [switch] $NoUi,
  [switch] $Evaluation,
  [string] $Scenario = 'random',
  [ValidateRange(1, 1000)] [int] $Passengers = 20,
  [long] $Seed = 42,
  [string] $EvaluationArgs = '',
  [switch] $Stop,
  [string] $CentralDir,
  [string] $ElevatorDir,
  [string] $UiDir,
  [string] $EvaluationDir
)

$ErrorActionPreference = 'Stop'

$CentralPort = 8080
$FirstElevatorPort = 8081
# Proposed port of the evaluation system: 8090 of the contract is taken
# by elevator J when there are 10 or more elevators.
$EvaluationPort = 8070
$EvaluationUrl = "http://localhost:$EvaluationPort"
# The runnable jar of each module, as named in its pom.xml.
$CentralJar = 'target/central-control-1.0-SNAPSHOT.jar'
$ElevatorJar = 'target/elevator-control-1.0-SNAPSHOT.jar'
$UiJar = 'target/elevator-ui-0.1.0.jar'
$EvaluationJar = 'target/evaluation-system-0.1.0.jar'
$StateFile = Join-Path $env:TEMP 'elevate-system.json'
$Root = Split-Path -Parent $PSScriptRoot

function Write-Step([string] $Text) {
  Write-Host "==> $Text" -ForegroundColor Cyan
}

function Get-Listener([int] $Port) {
  Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
    Select-Object -First 1
}

function Get-ProcessName([int] $ProcessId) {
  $p = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
  if ($p) { return $p.ProcessName } else { return '?' }
}

# Waits until a program listens on the port, or until its window has
# closed (the program failed), or until the time runs out.
function Wait-Port([int] $Port, [System.Diagnostics.Process] $Process, [string] $Name) {
  $deadline = (Get-Date).AddSeconds(60)
  while ((Get-Date) -lt $deadline) {
    if (Get-Listener $Port) { return }
    if ($Process.HasExited) {
      throw "$Name stopped before it listened on port $Port. See its window."
    }
    Start-Sleep -Milliseconds 300
  }
  throw "$Name did not listen on port $Port within 60 seconds."
}

# The real java.exe of the JDK. The java.exe in ...\Common Files\Oracle\
# Java\javapath is only a launcher: stopping it can leave the program
# alive, so it is used only when no other java is found.
function Find-Java {
  if ($env:JAVA_HOME) {
    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
    if (Test-Path $java) { return $java }
  }
  $all = @(Get-Command java.exe -All -ErrorAction SilentlyContinue |
    ForEach-Object { $_.Source })
  $real = $all | Where-Object { $_ -notmatch '\\javapath\\' } | Select-Object -First 1
  if ($real) { return $real }
  if ($all.Count -gt 0) { return $all[0] }
  throw 'Java was not found. Set JAVA_HOME to a JDK (27 or newer).'
}

function Find-Maven {
  if ($Mvn) {
    if (Test-Path $Mvn) { return $Mvn }
    throw "-Mvn $Mvn does not exist."
  }
  $onPath = Get-Command mvn.cmd, mvn -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($onPath) { return $onPath.Source }
  if ($env:MAVEN_HOME) {
    $m = Join-Path $env:MAVEN_HOME 'bin\mvn.cmd'
    if (Test-Path $m) { return $m }
  }
  $idea = Get-ChildItem 'C:\Program Files\JetBrains\*\plugins\maven\lib\maven3\bin\mvn.cmd' `
    -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1
  if ($idea) { return $idea.FullName }
  throw 'Maven was not found. Give its path with -Mvn "...\bin\mvn.cmd".'
}

function Invoke-Maven([string] $Maven, [string] $Dir, [string[]] $MavenArgs) {
  # Maven runs inside the module folder, with relative paths only, so
  # that folder names with spaces or Greek letters reach it intact.
  Write-Step "Building $(Split-Path -Leaf $Dir)"
  Push-Location $Dir
  try {
    & $Maven -q -DskipTests @MavenArgs
    if ($LASTEXITCODE -ne 0) { throw "The build of $Dir failed." }
  } finally {
    Pop-Location
  }
}

# Starts a program in its own window, titled with its name. If the
# program fails, the window stays open so that its error can be read;
# with -KeepOpen it stays open in any case.
function Start-Program([string] $Title, [string] $Dir, [string] $Java, [string] $CommandArgs,
                       [switch] $KeepOpen) {
  $after = if ($KeepOpen) { '& pause' } else { '|| pause' }
  $line = "/c title Elevate - $Title & `"$Java`" $CommandArgs $after"
  Start-Process -FilePath $env:ComSpec -ArgumentList $line -WorkingDirectory $Dir -PassThru
}

function Save-State($Processes, [int[]] $Ports) {
  @{ pids = @($Processes | ForEach-Object { $_.Id }); ports = $Ports } |
    ConvertTo-Json | Set-Content -Path $StateFile -Encoding UTF8
}

# Stops the given processes with all their children, then makes sure no
# java is left listening on the ports of the system.
function Stop-System([int[]] $ProcessIds, [int[]] $Ports) {
  Write-Step 'Stopping the system'
  # A program may end between the check and taskkill; taskkill then
  # writes to stderr, which must not stop the rest of the cleanup.
  $ErrorActionPreference = 'Continue'
  foreach ($id in $ProcessIds) {
    if (Get-Process -Id $id -ErrorAction SilentlyContinue) {
      try { & taskkill.exe /T /F /PID $id 2>&1 | Out-Null } catch { }
    }
  }
  Start-Sleep -Milliseconds 500
  $left = @()
  foreach ($port in $Ports) {
    $l = Get-Listener $port
    if (-not $l) { continue }
    $name = Get-ProcessName $l.OwningProcess
    if ($name -eq 'java') {
      Stop-Process -Id $l.OwningProcess -Force -ErrorAction SilentlyContinue
      Start-Sleep -Milliseconds 300
    }
    if (Get-Listener $port) { $left += "$port (PID $($l.OwningProcess), $name)" }
  }
  Remove-Item $StateFile -ErrorAction SilentlyContinue
  if ($left.Count -gt 0) {
    Write-Warning ("Still listening: " + ($left -join ', '))
  } else {
    Write-Host "All stopped. Ports $($Ports -join ', ') are free." -ForegroundColor Green
  }
}

if ($Stop) {
  if (Test-Path $StateFile) {
    $state = Get-Content $StateFile -Raw | ConvertFrom-Json
    Stop-System @($state.pids) @($state.ports)
  } else {
    $ports = @($CentralPort) + @(0..($Elevators - 1) | ForEach-Object { $FirstElevatorPort + $_ }) +
      @($EvaluationPort)
    Stop-System @() $ports
  }
  exit 0
}

if (-not $CentralDir) { $CentralDir = Join-Path $Root 'central-control' }
if (-not $ElevatorDir) { $ElevatorDir = Join-Path $Root 'elevator-control' }
if (-not $UiDir) { $UiDir = Join-Path $Root 'elevator-ui' }
if (-not $EvaluationDir) { $EvaluationDir = Join-Path $Root 'evaluation-system' }
foreach ($d in $CentralDir, $ElevatorDir, $UiDir) {
  if (-not (Test-Path (Join-Path $d 'pom.xml'))) { throw "No pom.xml in $d." }
}
$CentralDir = (Resolve-Path $CentralDir).Path
$ElevatorDir = (Resolve-Path $ElevatorDir).Path
$UiDir = (Resolve-Path $UiDir).Path
if ($Evaluation) {
  $main = Join-Path $EvaluationDir 'src\main\java\evaluation\EvaluationMain.java'
  if (-not (Test-Path $main)) {
    throw "No evaluation program in $EvaluationDir (evaluation\EvaluationMain.java is missing)."
  }
  $EvaluationDir = (Resolve-Path $EvaluationDir).Path
}
if ($UiFloor -lt 0 -or $UiFloor -ge $Floors) {
  throw "-UiFloor must be between 0 and $($Floors - 1)."
}

$letters = @(0..($Elevators - 1) | ForEach-Object { [string][char](65 + $_) })
$ports = @($CentralPort) + @(0..($Elevators - 1) | ForEach-Object { $FirstElevatorPort + $_ })
if ($Evaluation) { $ports += $EvaluationPort }

# Every port must be free before anything starts.
$busy = @()
foreach ($port in $ports) {
  $l = Get-Listener $port
  if ($l) { $busy += "$port (PID $($l.OwningProcess), $(Get-ProcessName $l.OwningProcess))" }
}
if ($busy.Count -gt 0) {
  Write-Host ("Ports already in use: " + ($busy -join ', ')) -ForegroundColor Red
  Write-Host 'Stop those programs first, or run: start-system.bat -Stop' -ForegroundColor Red
  exit 1
}

$java = Find-Java
Write-Step "Java: $java"

if (-not $SkipBuild) {
  $maven = Find-Maven
  Write-Step "Maven: $maven"
  Invoke-Maven $maven $CentralDir @('package')
  Invoke-Maven $maven $ElevatorDir @('package')
  if (-not $NoUi) { Invoke-Maven $maven $UiDir @('package') }
  if ($Evaluation) { Invoke-Maven $maven $EvaluationDir @('package') }
}
$jars = @((Join-Path $CentralDir $CentralJar), (Join-Path $ElevatorDir $ElevatorJar))
if (-not $NoUi) { $jars += Join-Path $UiDir $UiJar }
if ($Evaluation) { $jars += Join-Path $EvaluationDir $EvaluationJar }
foreach ($jar in $jars) {
  if (-not (Test-Path $jar)) {
    throw "$jar is missing. Run the script once without -SkipBuild."
  }
}

$started = @()
try {
  Write-Step "Starting central control on port $CentralPort"
  $central = Start-Program 'central' $CentralDir $java `
    "-jar $CentralJar --floors $Floors --elevators $Elevators"
  $started += $central
  Save-State $started $ports
  Wait-Port $CentralPort $central 'Central control'

  for ($i = 0; $i -lt $Elevators; $i++) {
    $letter = $letters[$i]
    $port = $FirstElevatorPort + $i
    Write-Step "Starting elevator $letter on port $port"
    $p = Start-Program "elevator $letter" $ElevatorDir $java `
      ("-jar $ElevatorJar --elevator $letter --floors $Floors" +
       $(if ($Evaluation) { " --evaluation $EvaluationUrl" } else { '' }))
    $started += $p
    Save-State $started $ports
  }
  for ($i = 0; $i -lt $Elevators; $i++) {
    Wait-Port ($FirstElevatorPort + $i) $started[$i + 1] "Elevator $($letters[$i])"
  }

  $ui = $null
  if (-not $NoUi) {
    Write-Step "Starting the user interface on floor $UiFloor"
    $ui = Start-Program 'user interface' $UiDir $java `
      ("-jar $UiJar --gui --floor $UiFloor " +
       "--floors $Floors --elevators $Elevators --port $CentralPort")
    $started += $ui
    Save-State $started $ports
  }

  # The evaluation ends by itself after its scenario, so its end does
  # not stop the system; its window stays open with the results.
  $evaluator = $null
  if ($Evaluation) {
    Write-Step "Starting the evaluation system on port $EvaluationPort (scenario $Scenario)"
    $scenarioArg = if ($Scenario -match '[\s"]') { "`"$Scenario`"" } else { $Scenario }
    $generated = if ($Scenario -in 'morning', 'evening', 'random') {
      " --passengers $Passengers --seed $Seed"
    } else { '' }
    $evaluator = Start-Program 'evaluation' $EvaluationDir $java `
      ("-jar $EvaluationJar --central http://localhost:$CentralPort " +
       "--port $EvaluationPort --floors $Floors --elevators $Elevators " +
       "--scenario $scenarioArg$generated $EvaluationArgs") -KeepOpen
    $started += $evaluator
    Save-State $started $ports
  }

  Write-Host ''
  Write-Host ("The system runs: central on $CentralPort, elevators $($letters -join ', ') " +
    "on $($FirstElevatorPort)-$($FirstElevatorPort + $Elevators - 1).") -ForegroundColor Green
  if ($evaluator) {
    Write-Host 'The evaluation writes its results in its window and in evaluation-system\results.' -ForegroundColor Green
  }
  if ($ui) {
    Write-Host 'Close the window of the user interface, or press Enter here, to stop everything.' -ForegroundColor Green
  } else {
    Write-Host 'Press Enter here to stop everything.' -ForegroundColor Green
  }

  while ($true) {
    if ($ui -and $ui.HasExited) { break }
    $dead = $started | Where-Object { $_ -ne $ui -and $_ -ne $evaluator -and $_.HasExited } |
      Select-Object -First 1
    if ($dead) {
      Write-Warning 'A program of the system has stopped. See its window.'
      break
    }
    # Without a console to read keys from (input redirected), only the
    # window of the interface, a stopped program or -Stop ends the run.
    if (-not [Console]::IsInputRedirected -and [Console]::KeyAvailable -and
        [Console]::ReadKey($true).Key -eq 'Enter') {
      break
    }
    Start-Sleep -Milliseconds 300
  }
} finally {
  Stop-System @($started | ForEach-Object { $_.Id }) $ports
}
