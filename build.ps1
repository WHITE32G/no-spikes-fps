param([string]$Libraries = "$env:APPDATA\PrismLauncher\libraries")
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$dependencies = @(
    'net\java\dev\jna\jna\5.14.0\jna-5.14.0.jar'
    'org\lwjgl\lwjgl\3.3.3\lwjgl-3.3.3.jar'
    'org\lwjgl\lwjgl-glfw\3.3.3\lwjgl-glfw-3.3.3.jar'
    'org\lwjgl\lwjgl-opengl\3.3.3\lwjgl-opengl-3.3.3.jar'
    'net\fabricmc\sponge-mixin\0.15.2+mixin.0.8.7\sponge-mixin-0.15.2+mixin.0.8.7.jar'
    'net\neoforged\fancymodloader\loader\4.0.45\loader-4.0.45.jar'
    'net\neoforged\mergetool\2.0.7\mergetool-2.0.7-api.jar'
)
$cp = ($dependencies | ForEach-Object { (Resolve-Path (Join-Path $Libraries $_)).Path }) -join ';'
$classes = Join-Path 'build' ([guid]::NewGuid().ToString())
New-Item -Path $classes -ItemType Directory | Out-Null
$source = Get-ChildItem src/main/java -Filter *.java -Recurse
javac -proc:none --release 21 -cp $cp -d $classes $source.FullName
jar cf build/No-Spikes-FPS-0.2.0-beta.7-NeoForge-1.21.1.jar -C $classes . -C src/main/resources .
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/Bench.java
java -cp "$classes;$cp" Bench
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/BudgetTest.java
java -ea -cp "$classes;$cp" local.swapclock.BudgetTest
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/PresentationTest.java
java -ea -cp "$classes;$cp" local.swapclock.PresentationTest
java -ea "-Dswapclock.disableEarlyFlush=true" -cp "$classes;$cp" local.swapclock.PresentationTest
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/BufferTest.java
java -ea -cp "$classes;$cp" local.swapclock.BufferTest
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/ControlTest.java
java -ea -cp "$classes;$cp" local.swapclock.ControlTest
javac -proc:none --release 21 -cp $classes -d $classes src/test/java/DynamicCapTest.java
java -ea -cp "$classes;$cp" local.swapclock.DynamicCapTest
java -ea "-Dswapclock.disableHighResTimer=true" -cp "$classes;$cp" local.swapclock.DynamicCapTest
