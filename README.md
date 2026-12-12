# The Quiet (Minecraft 1.12.2 Forge horror mod)

## Install
1. Install Forge for Minecraft 1.12.2 (14.23.5.2847 or newer).
2. Put `thequiet-2.0.0.jar` in your `.minecraft/mods` folder.
3. Start a NEW world. Turn on subtitles yourself (Options > Music & Sounds > Show Subtitles).

## What happens
- **Day 1:** No animals, monsters or villagers. Nothing spawns, ever.
- **Day 2:** Below Y=56, every block you break is remembered. Tunnel more than 30 blocks
  behind your last broken block refills instantly (original blocks), only where nobody is looking.
  Walk back toward the exit and get within 10 blocks of a sealed part: a cave sound plays once,
  and both sides start closing in as the safe distance shrinks to 3.
  Torches you place last 5 minutes, then vanish the moment you are not looking (timer runs while you are away).
- **Day 3, noon:** The entity appears 30 blocks away. No model, no sound, no name, can't be killed (even `/kill @e`).
  Subtitles say `entities:hidden:watching`. Within 7 blocks: `entities:screaming`, and it runs at you
  (angry-enderman speed, 20 damage, totems work). Animals within 5 blocks of it vanish.
  In creative, within 15 blocks it flies at you through blocks and kills you instantly, then vanishes
  until you play survival. F3+B (hitboxes) is the only way to see it.
- **Day 4:** You can't sleep ("monsters nearby" - there are none). Going underground locks it at midnight
  until the entity kills you. If it kills you on day 4+, you wake up in the plank dimension.
- **Plank dimension (v2):** Inventory wiped, adventure mode, no commands, hunger never drops.
  You get the **lever-finder-5000** (can't be dropped). Hold it to see a word above the hotbar:
  very cold (500+ blocks of walking), cold (250-499), warm (100-249), hot (26-99), lava (1-25).
  - **The maze:** 1000x1000 blocks of player-built plank rooms. Lots of doors, door-lined hallways,
    mostly empty rooms, some with furnaces, junk chests, a notebook of creepy notes, beds or signs.
    Occasional huge rooms with no purpose, bottomless pits, and stairs up to a fake second floor of closets.
  - **Lights:** most rooms are lit by redstone lamps, some are dark.
  - **Shifting walls:** every 30 seconds some walls and doorways change, only where nobody is looking.
    There is always an open way to the lever.
  - **The lever** is in a lever room with 2 entrances, at a random spot (fixed per world).
  - **Timer:** a 5:00 countdown at the top of the screen (red in the last minute). At 0 the chat says
    `* joined the game`.
  - **"*":** a black player. He walks slowly (plank footsteps), opens and closes doors and never chats in the maze.
    Every 30 seconds he runs at angry-enderman speed for 10 seconds, louder, and the lights black out for
    15 seconds. After each blackout a couple of rooms lose power for good.
    If he touches you, you die and he vanishes. Dying here means the bedrock cage forever.
  - **Hiding:** closets with iron doors and stone buttons. Close the door and he wanders near,
    walks away, and then teleports about 150 blocks away.
  - **The way out:** pull the lever, go through the basement to the bridge. The bridge has fence railings
    and sits in bluish fog between huge bedrock and stone branches, with far-off bridges you can't reach.
    Near the iron door, "*" plays his old scene ("why did you left me here", "booga", then he rushes you).
- **Behind the iron door:** Red light, green light with 100 villagers and a giant Steve. 3 lives.
  45 blocks from the end, the giant runs at you.

## Testing quickly
In a test world (outside the plank dimension) use `/time set`:
`/time set 24000` = day 2, `/time set 54000` = day 3 noon, `/time set 72000` = day 4.

## Secret chat commands
Type these in chat. Nobody else sees them.
- `!skip` sends you straight to the plank dimension.
- `!C` turns cheats on or off for you (creative/commands allowed, even in the plank rooms).
  It gives you operator rights while on and takes them away when off.

## Settings
`config/thequiet.cfg`: cave level, safe distance, squeeze minimum, torch lifetime, empty world on/off,
giant speed, red light grace, dimension ID, "*" walking and running speed.

## Building from source
Needs JDK 17+ and an internet connection (it downloads Gradle 8.10, Java 8 and Minecraft/Forge files).
- Windows: `gradlew.bat build`
- Mac/Linux: `./gradlew build`

The jar appears in `build/libs/thequiet-2.0.0.jar`.

On GitHub, the included workflow (`.github/workflows/build.yml`) builds the jar on every push.
Open the Actions tab, pick the latest run and download `thequiet-jar`.

## Changes in 2.0.0
- New plank maze, rooms, lighting, blackouts and shifting walls.
- New bridge scenery and fog.
- 5:00 timer, `* joined the game`, and the new "*" (replaces the old Steve entity).
- lever-finder-5000 item.
- No hunger in the plank dimension.
- Secret `!skip` and `!C` commands.
- Removed the old 5-minute footsteps.
