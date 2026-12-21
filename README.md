# SwapClock

Client-side frame limiter for Minecraft 1.21.1, NeoForge 21.1 and Java 21. Experimental release 0.1.0.

SwapClock waits immediately before GLFW swaps buffers. It reads the in-game FPS limit for the next frame, sleeps for most of the remaining interval and uses a short spin at the end. A late frame resets the schedule. The final spin can increase CPU use. Frames that take longer to render than the target interval can still stutter.

## Install

1. Copy SwapClock-0.1.0-NeoForge-1.21.1.jar into the client mods folder.
2. Disable other frame limiter mods and external caps for the test.
3. Set Max Framerate in Minecraft. At 120 FPS the target interval is 8.33 ms. Unlimited bypasses pacing after one frame.

## Build

Use a JDK 21 with javac, java and jar on PATH. Run ./build.ps1 in PowerShell 7 with a Prism Launcher installation containing NeoForge 21.1.268. Pass -Libraries to specify another Prism libraries directory. The script builds the mod and runs a synthetic timing check. Results depend on system scheduling and do not measure in-game performance.
