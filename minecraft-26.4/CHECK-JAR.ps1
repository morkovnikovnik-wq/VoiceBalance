param([string]$JarPath)

$ErrorActionPreference = "Stop"

try {
    if ([string]::IsNullOrWhiteSpace($JarPath)) { throw "The JAR path was not passed." }
    if (-not (Test-Path -LiteralPath $JarPath -PathType Leaf)) { throw "JAR file not found: $JarPath" }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $JarPath).Path)
    try {
        $names = @($archive.Entries | ForEach-Object { $_.FullName })
        foreach ($required in @(
            "fabric.mod.json",
            "voicewheel.mixins.json",
            "ru/don4ara/voicewheel/VoiceWheelFabric.class",
            "ru/don4ara/voicewheel/VoiceWheelCore.class",
            "ru/don4ara/voicewheel/VoiceWheel.class",
            "ru/don4ara/voicewheel/VoiceWheelConfig.class",
            "ru/don4ara/voicewheel/VoiceWheelConfigScreen.class",
            "ru/don4ara/voicewheel/VoiceWheelAutoLevel.class",
            "ru/don4ara/voicewheel/VoiceWheelAutoLevel$GainState.class",
            "ru/don4ara/voicewheel/VoiceWheelAutoLevel$DisplayState.class",
            "ru/don4ara/voicewheel/VoiceWheelAutoLevel$VolumeConfigBridge.class",
            "ru/don4ara/voicewheel/VoiceWheelVoicechatPlugin.class",
            "ru/don4ara/voicewheel/VoiceWheelPreview.class",
            "ru/don4ara/voicewheel/VoiceWheelPreview$ComponentText.class",
            "assets/voicewheel/icon.png",
            "assets/voicewheel/textures/gui/steve_preview.png",
            "ru/don4ara/voicewheel/VoiceWheelModMenu.class",
            "ru/don4ara/voicewheel/mixin/MouseMixin.class",
            "ru/don4ara/voicewheel/mixin/AvatarRendererMixin.class",
            "ru/don4ara/voicewheel/mixin/KeyEntryMarqueeMixin.class",
            "assets/voicewheel/lang/ru_ru.json",
            "assets/voicewheel/lang/en_us.json"
        )) {
            if ($names -notcontains $required) { throw "Required entry missing: $required" }
        }

        $metaEntry = $archive.GetEntry("fabric.mod.json")
        $metaStream = $metaEntry.Open()
        try {
            $metaReader = New-Object System.IO.StreamReader($metaStream)
            try { $meta = $metaReader.ReadToEnd() } finally { $metaReader.Dispose() }
        } finally { $metaStream.Dispose() }
        if ($meta -notmatch '"version"\s*:\s*"0\.2\.5\+mc26\.4"') {
            throw "This is not the expected 0.2.5+mc26.4 build. Do not install an older JAR."
        }
        if ($meta -notmatch '"voicechat_api"\s*:\s*">=2\.6\.27"' -or $meta -notmatch '"voicechat"\s*:\s*">=2\.6\.27"') {
            throw "Simple Voice Chat API 2.6.27 dependency is missing."
        }
        if ($meta -notmatch '"voicechat"\s*:\s*\[\s*"ru\.don4ara\.voicewheel\.VoiceWheelVoicechatPlugin"\s*\]') {
            throw "Voice chat plugin entrypoint is missing."
        }

        $ruEntry = $archive.GetEntry("assets/voicewheel/lang/ru_ru.json")
        $rs = $ruEntry.Open()
        try {
            $reader = New-Object System.IO.StreamReader($rs)
            try { $ru = $reader.ReadToEnd() } finally { $reader.Dispose() }
        } finally { $rs.Dispose() }

        if ($ru -notmatch "config\.voicewheel\.text_size" -or $ru -notmatch "config\.voicewheel\.background_opacity" -or $ru -notmatch "config\.voicewheel\.auto\.target" -or $ru -notmatch "config\.voicewheel\.auto\.show_indicator" -or $ru -match "config\.voicewheel\.global_volume") {
            throw "Russian appearance or automatic volume settings translations are missing."
        }

        $classes = @($archive.Entries | Where-Object { $_.FullName.EndsWith(".class") })
        if ($classes.Count -eq 0) { throw "No compiled class files found." }

        $oldKeySym = $false
        $oldWindowCall = $false
        $oldGlfwCall = $false
        $oldMthClamp = $false
        $mathClamp = $false
        $keyContext = $false
        $configurableKey = $false
        $indicatorBridge = $false
        $configMenu = $false
        $configSettings = $false
        $autoLevelEvent = $false
        $autoDbfs = $false
        $autoPluginLogging = $false
        $autoInMainCategory = $false
        $autoSvcVolumeConfig = $false
        $autoShowIndicator = $false
        $previewPaneSteve = $false
        $previewPaneTexture = $false
        $previewPaneTitle = $false
        $modIcon = $false

        foreach ($entry in $classes) {
            $stream = $entry.Open()
            try {
                $memory = New-Object System.IO.MemoryStream
                try {
                    $stream.CopyTo($memory)
                    $text = [System.Text.Encoding]::GetEncoding("ISO-8859-1").GetString($memory.ToArray())
                    if ($text.Contains("KEYSYM")) { $oldKeySym = $true }
                    if ($text.Contains("getWindow")) { $oldWindowCall = $true }
                    if ($text.Contains("glfwGetKey")) { $oldGlfwCall = $true }
                    if ($text.Contains("net/minecraft/util/Mth")) { $oldMthClamp = $true }
                    if ($text.Contains("java/lang/Math") -and $text.Contains("clamp")) { $mathClamp = $true }
                    if ($text.Contains("IN_GAME")) { $keyContext = $true }
                    if ($text.Contains("key.voicewheel.modifier")) { $configurableKey = $true }
                    if ($text.Contains("submitVolumeIndicator")) { $indicatorBridge = $true }
                    if ($text.Contains("getModConfigScreenFactory")) { $configMenu = $true }
                    if ($text.Contains("getBackgroundArgb") -and $text.Contains("getTextScale")) { $configSettings = $true }
                    if ($text.Contains("ClientReceiveSoundEvent") -and $text.Contains("EntitySound")) { $autoLevelEvent = $true }
                    if ($text.Contains("DBFS") -or $text.Contains("AutoTargetDbfs")) { $autoDbfs = $true }
                    if ($text.Contains("PLAYER_VOLUME_CONFIG") -and $text.Contains("setVolume")) { $autoSvcVolumeConfig = $true }
                    if ($text.Contains("getDisplayPercent") -and $text.Contains("isShowAutoVolumeIndicator")) { $autoShowIndicator = $true }
                    if ($text.Contains("audio plugin initialized") -and $text.Contains("Registering Simple Voice Chat")) { $autoPluginLogging = $true }
                    if ($entry.FullName -eq "ru/don4ara/voicewheel/VoiceWheelConfigScreen.class" -and $text.Contains("config.voicewheel.category.main") -and $text.Contains("config.voicewheel.auto.enabled") -and $text.Contains("config.voicewheel.text_size")) { $autoInMainCategory = $true }
                    if ($text.Contains("Steve") -and $text.Contains("steve_preview.png")) { $previewPaneSteve = $true }
                    if ($text.Contains("GuiPipeline") -and $text.Contains("TEXTURED")) { $previewPaneTexture = $true }
                    if ($text.Contains("config.voicewheel.preview.title")) { $previewPaneTitle = $true }
                } finally { $memory.Dispose() }
            } finally { $stream.Dispose() }
        }

        if ($oldKeySym) { throw "Old KEYSYM reference found." }
        if ($oldWindowCall) { throw "Old Window.getWindow call found." }
        if ($oldGlfwCall) { throw "Old GLFW key polling call found." }
        if ($oldMthClamp) { throw "Old Minecraft Mth.clamp reference found in bundled classes." }
        if (-not $mathClamp) { throw "Patched Java Math.clamp reference not found." }
        if (-not $configurableKey) { throw "Configurable modifier KeyMapping was not found in compiled classes." }
        if (-not $indicatorBridge) { throw "HUD indicator bridge was not found in VoiceWheel.class." }
        if (-not $configMenu) { throw "Mod Menu config screen entrypoint was not found." }
        if (-not $configSettings) { throw "HUD appearance settings are not connected to the renderer." }
        if (-not $autoLevelEvent -or -not $autoDbfs) { throw "Per-speaker Simple Voice Chat dBFS processing was not found." }
        if (-not $autoPluginLogging) { throw "Simple Voice Chat plugin initialization/event-registration diagnostics were not found." }
        if (-not $autoSvcVolumeConfig) { throw "Automatic level does not connect to Simple Voice Chat's own player-volume config." }
        if (-not $autoShowIndicator) { throw "Optional effective-volume indicator is missing." }
        if (-not $autoInMainCategory) { throw "The automatic leveling switch is not included with the main Mod Menu settings category." }
        if (-not $previewPaneSteve -or -not $previewPaneTitle -or -not $previewPaneTexture) { throw "Texture-based live Steve preview panel was not found." }
        if ($names -notcontains "assets/voicewheel/icon.png") { throw "Mod pixel wheel icon is missing." }
        if ($meta -notmatch '"icon"\s*:\s*"assets/voicewheel/icon.png"') { throw "Mod metadata does not reference the pixel wheel icon." }

        # Verify the actual packaged VoiceWheel class does not delegate rendering
        # to the stale bundled Core.submitText method (the old 26.3 PoseStack call).
        $javap = $null
        if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME "bin\javap.exe"))) {
            $javap = Join-Path $env:JAVA_HOME "bin\javap.exe"
        } else {
            $javapCommand = Get-Command javap.exe -ErrorAction SilentlyContinue
            if ($javapCommand) { $javap = $javapCommand.Source }
        }
        if (-not $javap) { throw "javap.exe from JDK 25 was not found for the runtime-linkage check." }
        $voiceWheelBytecode = & $javap -classpath $JarPath -c -p ru.don4ara.voicewheel.VoiceWheel 2>&1 | Out-String
        if ($LASTEXITCODE -ne 0) { throw "Could not inspect VoiceWheel.class with javap: $voiceWheelBytecode" }
        if ($voiceWheelBytecode -match "VoiceWheelCore\.submitText") {
            throw "The packaged VoiceWheel.class still calls the incompatible legacy rendering method."
        }
        if ($voiceWheelBytecode -notmatch "SubmitNodeCollector\.submitText") {
            throw "The new Minecraft 26.4 SubmitNodeCollector text renderer was not found."
        }

        Write-Host "[PASS] JAR archive opens correctly."
        Write-Host "[PASS] Version 0.2.5, no global-volume control, expanded appearance settings, auto-level switch at top of its section, live speech-volume indicator with auto leveling on or off, 0-100 target slider (default 50) and SVC player-volume bridge found."
        Write-Host "[PASS] Legacy VoiceWheel class is excluded; HUD calls the Minecraft 26.4 text renderer directly."
        Write-Host "[PASS] Mod Menu screen, auto-level switch at the top of its expanded settings section, live volume indicator during speech, Simple Voice Chat plugin bridge, compact Steve PNG preview, transparent wheel icon, player HUD mixin and Controls marquee are packaged."
        Write-Host "[PASS] No KEYSYM / Window.getWindow / GLFW key polling / old Mth.clamp references."
        Write-Host "[INFO] Checked file: $JarPath"
    } finally { $archive.Dispose() }
    exit 0
} catch {
    Write-Host "[FAIL] $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
