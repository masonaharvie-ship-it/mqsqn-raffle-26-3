# mqsqn Raffle 3.0 - Minecraft 26.3 version (source)

This is the **26.3** port. The 1.21.11 version lives in its own project and is unchanged.
Fabric Loader 0.19.5+, Fabric API 0.161.0+26.3, Java 25.


Rewrite of mqsqn Raffle 2.0.0 (CC0). Fabric, Minecraft 26.3, Java 25.

## What's new
- One clean menu (default key **Z**, rebind in Controls): prize, entry word, TikTok @, duration, Start / Draw / Reroll.
- Duration accepts `5m`, `90s`, `1h`, `1m30s`, `1:30` (min 5s, max 24h) plus 1m / 5m / 10m presets.
- Giveaway HUD: prize, "Type <word> to ENTER", entrant count, big countdown. When time is up it shows the winner.
- **MOVE / SCALE HUD**: drag it anywhere, scroll or +/- to scale (50%-300%). Saved automatically.
- Auto-draws a winner when the timer ends (config `auto.pick`), announces in your chat and plays a sound.
- Same bridge protocol and port (8765) as 2.0.0, so your old connector still works.

## Build
Push to GitHub and the Actions tab builds it (Java 25, Gradle 9.6.0). Download the artifact and use the jar
with **no** `-sources` or `-slim` in its name: `mqsqn-raffle-26.3-3.0.0.jar`.

## TikTok chat connection
The mod itself can't talk to TikTok; the bridge script does, and sends chat to the mod over 127.0.0.1.

    cd bridge
    pip install -r requirements.txt
    python tiktok_bridge.py

1. Launch Minecraft once so `config/mqsqn-raffle.properties` exists.
2. Press Z, type your TikTok @ in the menu. The status line turns green when connected.
3. You must be LIVE on TikTok. Start the giveaway in the menu; viewers type the entry word.

The unofficial TikTokLive library may break when TikTok changes; `pip install -U TikTokLive` usually fixes it.

## Not tested
This was written without being able to compile against Minecraft 1.21.11. Expect to fix a few
mapping or signature differences on the first build (most likely spots: `Identifier`,
`KeyMapping.Category.register`, the mouse event methods, and `EditBox`).
