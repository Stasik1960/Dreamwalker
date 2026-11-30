$ErrorActionPreference='Stop'
& 'C:\Users\vakir\.codex\dreamwalker\Assert-Workspace.ps1'
if (-not $?) {throw 'Workspace unavailable'}
. 'C:\Users\vakir\.codex\dreamwalker\Initialize-Environment.ps1'
Set-Location E:\DreamWalker
$srcRoot=$PSScriptRoot
$buildDir=Join-Path (Get-Location) '.local\weaponeditor\catalog-all\classes'
[IO.Directory]::CreateDirectory($buildDir) | Out-Null
$base='.local/legacy-1.7.10/client/libraries'
$cp=".local/forge1710-dev/forge-client-srg.jar;$base/*;$base/forge/*;$base/lwjgl/*"
$cpmFile=Get-ChildItem '.local/weaponeditor/grip-live/mods/1.7.10' -Filter 'CustomPlayerModels*.jar' | Select-Object -First 1
$cp+=';'+$cpmFile.FullName+';.local/weaponeditor/grip-live/mods/HandmadeGunsOverdrive-3.2.8.jar'
$techJar=Get-Item -LiteralPath '.local/weaponeditor/techguns-review/Techguns.beta.1.2_alphatest4.1.jar'
$cp+=';'+$techJar.FullName
$sources=@((Get-ChildItem "$srcRoot/src" -Filter '*.java').FullName) + @((Get-ChildItem "$srcRoot/techguns/src" -Recurse -Filter '*.java').FullName)
& '.local/tools/jdk-17/bin/javac.exe' -proc:none --release 8 -encoding UTF-8 -cp $cp -d $buildDir $sources
if($LASTEXITCODE -ne 0){throw 'Java compilation failed'}
& '.local/tools/jdk-17/bin/jar.exe' cfm '.local/weaponeditor/catalog-all/DW-Weapon-Poses-preview.jar' "$srcRoot/manifest.mf" -C $buildDir stance -C $buildDir techguns -C "$srcRoot/resources" .
if($LASTEXITCODE -ne 0){throw 'Packaging failed'}
