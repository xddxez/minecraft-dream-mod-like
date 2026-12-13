# The Quiet (Minecraft 1.12.2 Forge horror mod)

## Install
1. Install Forge for Minecraft 1.12.2 (14.23.5.2847 or newer).
2. Put `thequiet-2.3.0.jar` in your `.minecraft/mods` folder.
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
- **Plank dimension:** Inventory wiped, adventure mode, no commands, hunger never drops.
  You get the **lever-finder-5000** (can't be dropped). Hold it to see a word above the hotbar:
  very cold (200+ blocks of walking), cold (120-199), warm (60-119), hot (20-59), lava (1-19).
  After the lever it points to the exit instead.
  - **The maze:** 200x200 blocks of player-built plank rooms, meant to take about 10 minutes.
    Lots of doors, door-lined hallways, mostly empty rooms, some with furnaces, junk chests,
    a notebook of creepy notes, beds or signs. A few huge rooms with no purpose, bottomless pits,
    and stairs up to a fake second floor of closets.
  - **Lights:** most rooms are lit by redstone lamps, some are dark.
  - **Shifting walls:** every 30 seconds some walls and doorways change, only where nobody is looking.
    There is always an open way to the lever (and after the lever, to the exit).
  - **The lever** is in a lever room with 2 entrances, at a random spot on the west half of the maze.
  - **Timer:** a 5:00 countdown at the top of the screen (red in the last minute). At 0 the chat says
    `* joined the game`.
  - **"*":** a black player. He walks slowly (plank footsteps), opens and closes doors and never chats in the maze.
    Every 30 seconds he runs at angry-enderman speed for 10 seconds, louder, and the lights black out for
    15 seconds. After each blackout a couple of rooms lose power for good.
    If he touches you, you die and he vanishes. Dying here means the bedrock cage forever.
  - **Hiding:** closets with iron doors and stone buttons. Close the door and he wanders near,
    walks away, and then teleports about 150 blocks away.
  - **After the lever:** the exit door is outlined in white, through every wall. A white 0:30 timer starts
    (red for the last 10 seconds). At 0 the top of the screen says `im 500 blocks away from you`, and the
    number counts down, slowly, then fast, then very fast. At 0 "*" comes straight for you, through walls.
    Get through the exit door before that.
  - **The bridge:** fence railings, bluish fog, huge bedrock and stone branches, far-off bridges you can't reach.
    Near the iron door, "*" plays his old scene ("why did you left me here", "booga", then he rushes you).
  - **The cobblestone hallway:** through the iron door you lose everything you carry. A 5 wide, 4 tall
    cobblestone hallway with torches, and a dark oak door at the far end that never gets closer
    however long you walk. Turn around, face the wall behind you and walk backwards to reach it.
    Don't switch to second or third person (F5) in there: "*" comes running from the far end.
    Reach the door and you are back at world spawn in the overworld.
- **After the plank rooms:** the thing in the overworld leaves you alone now, but the world is dying.
  - **Trees:** from 100 blocks away from spawn some trees have no leaves, more the farther you go,
    and from 300 blocks none have leaves. From 400 blocks there are no trees at all.
    Once you have been 450 blocks out, every tree everywhere is gone, including the ones you walked past.
    (Logs standing on dirt or grass count as trees.)
  - **The monument:** at the same moment a hollow bedrock monument, 50 by 50 blocks and 100 tall,
    rises at world spawn. Come within 10 blocks of it and you die a second or few later, with no warning.
  - **On top:** you wake up on its roof at midnight, and the night never ends. The moon is all black,
    with a 2x2 pixel red dot in the middle. Look at it, then look away, and you die.
  - **Inside:** you wake up sealed inside the monument. Every block and item texture is wrong, swapped
    with other textures and recoloured, like two texture packs mixed together. There is no way out,
    and dying puts you back inside.
- **DeepSeek (optional):** see "Letting DeepSeek run the caves" below.

## Letting DeepSeek run the caves
With no key set, the mod plays exactly as described above. To hand the caves to DeepSeek:
1. Get an API key from DeepSeek's platform (DeepSeek charges per use).
2. Open `config/thequiet.cfg` (made the first time the game runs with the mod) and put the key after
   `deepseekApiKey=`. Restart the world. The key stays on the server; players never get it.
3. Type `!api` in chat (server owner or operator only). The mod checks that it can reach DeepSeek,
   that DeepSeek's answers can be turned into game commands (nothing is actually run), and DeepSeek
   says in chat that it works.

While a key is set, the built-in cave refill and squeeze switch off. From day 2, about every 45 seconds
per player (`aiSecondsPerPlayer`), the mod sends DeepSeek a short text report about that player: where
they are, health, what they hold and carry, their recent chat, the holes they dug, blocks and torches they
placed, and doors, signs, chests, buttons and levers nearby. DeepSeek answers with up to 3 commands from a
fixed list (place, break, move or replace a block, open and close doors, press a button or lever, play a
sound to one player, rewrite a sign, move a chest item, drop an item, wait, or nothing).
The mod checks every command first: within 48 blocks of a player, out of every player's view, in a
loaded area, no bedrock, command blocks, TNT, lava, fire or portals, nothing in the plank dimension or
the monument, sounds only from a short list (door sounds only near a door, footsteps only when the player
is alone), signs 1 to 25 characters. Skipped and done commands are written to the server log.
DeepSeek never chats.

What DeepSeek is told lives in `config/thequiet/deepseek-instructions.txt`, which starts with your goal text
and the command list. Edit it any time; it is read again for every report. Delete it to get the original back.
Players who join see a one-line note that the server sends what they do and say to DeepSeek
(`aiJoinNotice` turns it off). Players in creative, in the plank dimension or past the plank rooms are not reported.

## Testing quickly
In a test world (outside the plank dimension) use `/time set`:
`/time set 24000` = day 2, `/time set 54000` = day 3 noon, `/time set 72000` = day 4.

## Secret chat commands
Type these in chat. Nobody else sees them.
- `!skip` sends you straight to the plank dimension.
- `!api` (owner or operator) tests the DeepSeek connection. See "Letting DeepSeek run the caves".
- `!C` turns cheats on or off for you (creative/commands allowed, even in the plank rooms).
  It gives you operator rights while on and takes them away when off.

## Settings
`config/thequiet.cfg`: cave level, safe distance, squeeze minimum, torch lifetime, empty world on/off,
dimension ID, "*" walking and running speed.

## Building from source
Needs JDK 17+ and an internet connection (it downloads Gradle 8.10, Java 8 and Minecraft/Forge files).
- Windows: `gradlew.bat build`
- Mac/Linux: `./gradlew build`

The jar appears in `build/libs/thequiet-2.3.0.jar`.

On GitHub, the included workflow (`.github/workflows/build.yml`) builds the jar on every push.
Open the Actions tab, pick the latest run and download `thequiet-jar`.

## Changes in 2.3.0
- Caves can't be farmed any more: a block the caves put back gives no items and no XP when broken,
  so mining the same ore over and over gets nothing. Blocks you place yourself still drop normally.
- The caves remember at most 20,000 holes and forget the oldest first, so old worlds stay fast.
- Optional DeepSeek AI that runs the caves when a key is set, and the `!api` test command.

## Changes in 2.2.0
- After escaping: trees lose their leaves, then vanish, the farther you walk from spawn.
- The bedrock monument at spawn, the black moon with the red dot, and the glitched textures inside.
- The entity in the overworld and the midnight lock no longer go after players who escaped.

## Changes in 2.1.0
- Maze shrunk from 1000x1000 to 200x200 blocks (about 10 minutes to beat). Start a new world for it.
- After the lever: exit outline through walls, 30-second timer, then the "*" tracker.
- Red light, green light removed. New endless cobblestone hallway instead.

## Changes in 2.0.0
- New plank maze, rooms, lighting, blackouts and shifting walls.
- New bridge scenery and fog.
- 5:00 timer, `* joined the game`, and the new "*" (replaces the old Steve entity).
- lever-finder-5000 item.
- No hunger in the plank dimension.
- Secret `!skip` and `!C` commands.
- Removed the old 5-minute footsteps.
