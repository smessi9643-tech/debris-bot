# Debris Bot 1.1 (Fabric, Minecraft 1.21.11, client-side)

## Features
- **Auto-mine ancient debris**: finds the nearest debris in loaded chunks, tunnels to it (flat or staircase),
  mines it, repeats. Strip-mines forward when none is loaded. Never breaks blocks touching lava, never steps
  onto lava/void, pauses under 4 hearts. Keep a good pickaxe in your hotbar.
- **ESP outlines + tracers** (through walls): every loaded ancient debris block gets an orange box; lines run
  from your crosshair to the nearest 16. The block the miner is currently hunting is green.
- **Auto-totem**: fully automatic. The tick after a totem pops, the next one is swapped into your offhand.
- **Auto log-off**: if any other player comes within the radius (default 20 blocks), you are disconnected and
  the miner stops. The disconnect screen tells you who it was.
- **Mod Menu GUI**: Mods -> Debris Bot -> Configure. ON/OFF buttons for the miner, auto-totem, log-off,
  radius, outlines and tracers. Settings are saved to `config/debrisbot.json`.
- Quick key: **K** toggles the miner.

## Build
Needs JDK 21 and Gradle 9.x.

    gradle wrapper
    ./gradlew build        # jar in build/libs/

Install the jar with Fabric API (0.141.3+1.21.11 or newer for 1.21.11) and Mod Menu in `mods/`.

## If the build fails
Not compiled yet. Version-sensitive names are isolated:
- `Compat.java`: window handle, inventory swap click, hotbar slot, chat, disconnect.
- `EspRenderer.java`: all of the rendering (written to match the Fabric 1.21.11 docs example).
If you get an error, send it back and it is a quick fix.

## Notes
Most servers ban ESP/automation. The log-off only sees players your client has loaded.
