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
- **DeepSeek (optional):** see "Letting DeepSeek haunt the world" below.

## Letting DeepSeek haunt the world
With no key set, the mod plays exactly as described above. To hand the overworld to DeepSeek:
1. Get an API key from DeepSeek's platform (DeepSeek charges per use).
2. Click the small **API** button in the top-left corner of Minecraft's main menu or pause menu, paste the
   key (Ctrl+V, or Cmd+V on a Mac) and press Save. It shows as stars, with only the last 4 characters
   visible so you can check the paste. It is saved in `config/thequiet.cfg` and works right away.
   - From the main menu, or the pause menu in a single-player world: the key is for the worlds you
     play on this computer.
   - From the pause menu on a multiplayer server: the key is sent to that server and saved in the
     server's config. Only an operator can set it; anyone else gets "Only an operator can set this
     server's DeepSeek key." Other players never receive the key. The server tells everyone online that
     the AI is now on.
   - "Remove key" takes it out again.
   You can still put the key in `config/thequiet.cfg` after `deepseekApiKey=` by hand.
3. Type `!api` in chat (server owner or operator only). The mod checks that it can reach DeepSeek,
   that DeepSeek's answers can be turned into game commands (nothing is actually run), and DeepSeek
   says in chat that it works.
4. Type `!check` (server owner or operator only) to have DeepSeek really use every ability once.
   The mod builds a small test area in the air above you (a stone floor with a door, a lever, a sign,
   two chests and a few blocks), DeepSeek aims one command of each kind at it, the mod runs them and
   says in chat which worked, with an error code for any that didn't. The test area is removed 5 seconds later.

While a key is set, the built-in cave refill and squeeze switch off, and DeepSeek acts anywhere in the
overworld where players are: the surface, their houses and the caves. From day 2, about every 45 seconds
per player (`aiSecondsPerPlayer`), the mod sends DeepSeek a report about that player: where they are,
health, what they hold and carry, their recent chat, the action log, the holes they dug, blocks and torches
they placed, doors, signs, chests, buttons and levers nearby, and any houses within 20 blocks
(wood plus windows and a door is a house; doors and windows with no wood is a cave house).

**Pictures.** Each report comes with a top-down map picture the server draws of the 64x64 blocks around
the player (underground, a flat slice at their feet), with players marked. Every 4th report
(`aiScreenPictureEvery`) the mod also asks that player's game for one small picture of their screen
(480 pixels wide, sent in pieces, used once and not saved). DeepSeek's vision guide (December 2026) says
`deepseek-flash` takes pictures; `deepseekVisionModel` sets the model used when there are pictures.
If DeepSeek refuses the pictures, that report is sent again as text and pictures pause for 10 minutes.
With `aiImages=false`, or while pictures are paused, a small text map goes in the report instead.
A player can refuse screen pictures in their own game with `sendScreenPictures=false`.

**Signs.** When a player writes on a sign in the overworld, the text is saved. From day 2 (`aiStartDay`)
DeepSeek writes an answer of up to 40 characters (`signReplyMaxChars`); signs written on day 1 get their
answer once day 2 comes. A question is always answered first, and DeepSeek sees that player's earlier signs
and its answers, so it keeps a conversation going. Signs use `deepseekSignModel` (default `deepseek-v4-pro`,
a smarter model; if DeepSeek does not take that name, `deepseekModel` is used). The mod puts the answer on
the sign only when no player is looking at it, or every player is more than 32 blocks away; if someone is
looking, it waits. Answers that mention AI are thrown away.

**Hide and seek.** Now and then (`signGameChance`, 20%, at most once every 10 minutes per player) a sign that
is not a question gets "want to play a game?" instead of an answer. If that player's next sign says no, the
conversation just carries on. If it says yes, the sign answers "here i come", a yellow " joined the game"
line appears with no name, and a one-minute timer (`hideSeekSeconds`) shows at the top of every overworld
player's screen. A tall black being with red eyes searches the caves near you, flying through stone, and
gets closer the longer it looks. One touch kills, in any game mode. In creative or spectator it flies
straight at you, faster than you can fly. It cannot be hurt or killed. When the minute is up (or nobody is
left) it leaves the game.

**Action log.** While a key is set, every hotbar switch, chat message, death, hit and kill is written with
the time to `thequiet-actions.log` in the world folder (it starts a new file past 10 MB), and the latest
ones go into that player's report.

DeepSeek's answer to a report has up to 3 commands from a
fixed list (place, break, move or replace a block, open and close doors, press a button or lever, play a
sound to one player, rewrite a sign, move a chest item, drop an item, wait, or nothing).
The mod checks every command first: within 48 blocks of a player, out of every player's view, in a
loaded area, no bedrock, command blocks, TNT, lava, fire or portals, nothing in the plank dimension or
the monument, sounds only from a short list (door sounds only near a door, footsteps only when the player
is alone), signs 1 to 25 characters. Skipped and done commands are written to the server log.
DeepSeek never chats.

What DeepSeek is told lives in `config/thequiet/deepseek-instructions.txt`, which starts with your goal text
and the command list. Edit it any time; it is read again for every report. Delete it to get the original back.
Players who join see a short note that the server sends what they do and say (and now and then a screen
picture) to DeepSeek and logs their actions (`aiJoinNotice` turns it off).
A file from 2.3.0 is updated to the new text the first time 2.4.0 runs; the old one is kept as
`deepseek-instructions-2.3.0.txt`.

### Error codes
`!api`, `!check` and the server log show these codes when something doesn't work.

| Code | Meaning | What to do |
|---|---|---|
| D01 | No API key set | Put the key in `config/thequiet.cfg` and restart the world |
| D02 | Could not connect to DeepSeek | Check the server's internet and `deepseekUrl` |
| D03 | DeepSeek took too long | Try again; DeepSeek may be busy |
| D04 | DeepSeek refused the API key | Copy the key again from DeepSeek's platform |
| D05 | The DeepSeek account has no balance | Top up on DeepSeek's platform |
| D06 | DeepSeek rejected the request | Check the model names; tell the mod's maker if it keeps happening |
| D07 | DeepSeek didn't accept the settings | Check `deepseekModel` and `deepseekVisionModel` |
| D08 | Too many requests | Raise `aiSecondsPerPlayer` |
| D09 | DeepSeek's servers are having trouble | Wait and try again |
| D10 | Some other error from DeepSeek | Look at the server log |
| D11 | DeepSeek's answer was empty or unreadable | Try again |
| D12 | DeepSeek's answer wasn't JSON | Check the instructions file still asks for JSON |
| D13 | DeepSeek refused the pictures | Text only for 10 minutes; check `deepseekVisionModel` |
| D14 | DeepSeek sent no chat message in a test | Try again |
| A10 | Spot not allowed (too far, in view, not loaded, monument, outside the test area) | Normal in play; in `!check`, DeepSeek used the wrong coordinates |
| A20 | Against the mod's rules (banned block, item or sound) | Normal; the mod blocked it |
| A30 | The world didn't match (no door there, chest full, spot taken) | Normal in play; in `!check`, try again |
| A40 | Command written wrong | Check the command list in the instructions file |
| A41 | Unknown action | Same |
| A50 | The action crashed | Send the server log to the mod's maker |
| A60 | Ran but nothing changed | Same |
| C01 | DeepSeek gave no command for that ability in `!check` | Try again |
| C02 | No free space above you for the test area | Stand under open sky | Players in creative, in the plank dimension or past the plank rooms are not reported.

## Testing quickly
In a test world (outside the plank dimension) use `/time set`:
`/time set 24000` = day 2, `/time set 54000` = day 3 noon, `/time set 72000` = day 4.

## Secret chat commands
Type these in chat. Nobody else sees them.
- `!skip` sends you straight to the plank dimension.
- `!api` (owner or operator) tests the DeepSeek connection. See "Letting DeepSeek haunt the world".
- `!check` (owner or operator) has DeepSeek really use each ability once in a test area above you, then removes it.
- `!talk message` (owner or operator, for testing) sends the message to DeepSeek, which answers normally as
  itself (not as the haunting being), in chat only for you. Nobody else sees your message or the answer,
  and ordinary chat is still never answered. It uses the model set in `deepseekModel`.
- `!C` turns cheats on or off for you (creative/commands allowed, even in the plank rooms).
  It gives you operator rights while on and takes them away when off.

## Settings
`config/thequiet.cfg`: cave level, safe distance, squeeze minimum, torch lifetime, empty world on/off,
dimension ID, "*" walking and running speed.

## Building from source
Needs JDK 17+ and an internet connection (it downloads Gradle 8.10, Java 8 and Minecraft/Forge files).
- Windows: `gradlew.bat build`
- Mac/Linux: `./gradlew build`

The jar appears in `build/libs/thequiet-2.5.0.jar`.

On GitHub, the included workflow (`.github/workflows/build.yml`) builds the jar on every push.
Open the Actions tab, pick the latest run and download `thequiet-jar`.

## Changes in 2.5.0
- Fixed: pulling the maze lever turned the screen grey. The white exit outline switched the game's fog on
  after drawing, so everything drawn after it (hand, HUD) came out in fog colour. It now puts every
  drawing setting back exactly as it found it.
- Signs answer questions first, remember the conversation, use a smarter model (`deepseekSignModel`),
  can be up to 40 characters, and only start answering on day 2.
- Hide and seek: the occasional "want to play a game?" on a sign; yes starts a one-minute hunt.
- New settings: `deepseekSignModel`, `signReplyMaxChars`, `signGameChance`, `hideSeekSeconds`.

## Changes in 2.4.2
- `!talk` now gets a normal, out-of-character answer, marked [DeepSeek].

## Changes in 2.4.1
- `!talk message` for operators, to talk to DeepSeek directly while testing. Only you see the answer.

## Changes in 2.4.0
- DeepSeek acts in the whole overworld, not only the caves, and is told about houses and cave houses.
- Sign replies: DeepSeek answers what players write on signs, once nobody is looking.
- Action log: hotbar switches, chat, deaths, hits and kills, with times, in the world folder and the reports.
- Pictures: a top-down map drawn by the server, a screen picture from the player's game now and then,
  and a text map when pictures are off.
- Error codes, and the `!check` command that runs every ability once in a test area.
- An **API** button in the main menu and pause menu to paste the DeepSeek key, no file editing.
- The join note now mentions the action log and screen pictures.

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
