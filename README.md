# MQSQN Raffle 3.1 (source)

Rewrite of MQSQN Raffle 2.0.0 (CC0). Fabric, Minecraft 26.3, Java 25.

## What's new
- One clean menu (default key **Z**, rebind in Controls): prize, entry word, TikTok @, duration, Start / Draw / Reroll.
- Duration accepts `5m`, `90s`, `1h`, `1m30s`, `1:30` (min 5s, max 24h) plus 1m / 5m / 10m presets.
- Giveaway HUD: prize, "Type <word> to ENTER", entrant count, big countdown. When time is up it shows the winner.
- **MOVE / SCALE HUD**: drag it anywhere, scroll or +/- to scale (50%-300%). Saved automatically.
- Auto-draws a winner when the timer ends (config `auto.pick`), announces in your chat and plays a sound.
- Same bridge protocol and port (8765) as 2.0.0, so your old connector still works.

## Modes (MODES tab)
Pick a category, click a mode, set its options, press START. Only one mode runs at a time.
Stop ends it and keeps the entrants; Reset also clears entrants and past winners.

- Draws: Raffle, Wheel, Slot Machine, Last One Standing, Random Winner.
- Quiz: Trivia Race, Minecraft Trivia, Riddle Challenge, Quick Pick, Your Question.
- Guess: Minecraft Block, Minecraft Mob, Item From Clues, Number, Category Blitz.
- Speed: Word Scramble, Complete the Word, Backwards Word, Math Race, Type Race.

- Answers ignore case, punctuation, spacing and a leading "the". The whole message must be the answer.
- Settings per game: time, rounds to win, guess cooldown, plus difficulty / clue speed / range.
- "Play: entrants" limits a game to people who entered the last giveaway.
- "Repeat wins: off" stops someone winning two matches until you press Reset past winners.

### Your own questions
Put a file with the same name in `config/mqsqn-raffle/games/` to replace a built-in list:
`trivia.txt`, `minecraft_trivia.txt`, `riddles.txt` (`question|answer;other answer`, optionally `|easy`, `|medium` or `|hard`),
`quick_pick.txt` (`question|right|wrong|wrong|wrong`), `blocks.txt`, `mobs.txt`, `items.txt`
(`answer;alias|clue|clue|clue`), `words.txt` (one word per line), `categories.txt`
(`category|answer;alias|answer|...`). Save as UTF-8.

## Build
This repo has no Gradle wrapper. Copy `gradlew`, `gradlew.bat` and the `gradle/` folder from the
Fabric example mod (https://github.com/FabricMC/fabric-example-mod, branch 1.21), then:

    ./gradlew build

The jar is `build/libs/mqsqn-raffle-3.2.0.jar`. If dependency versions fail to resolve, copy the current
`loom_version`, `loader_version` and `fabric_api_version` for 1.21.11 from https://fabricmc.net/develop
into `gradle.properties`.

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
