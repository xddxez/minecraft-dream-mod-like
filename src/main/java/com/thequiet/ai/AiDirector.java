package com.thequiet.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thequiet.QuietConfig;
import com.thequiet.logic.Afterlife;
import com.thequiet.util.Visibility;
import com.thequiet.world.QuietData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * When a DeepSeek key is set: every so often, for each player in the overworld, the mod writes a short
 * text report of what is around them and asks DeepSeek what to do. DeepSeek answers with up to 3
 * commands from a fixed list (see AiActions), which run only if they pass the mod's checks.
 */
public final class AiDirector {
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Set<UUID> WAITING = new HashSet<>();
    private static final Map<UUID, Deque<String>> CHAT = new HashMap<>();
    private static final Map<UUID, Deque<long[]>> PLACED = new HashMap<>();
    /** Reports sent per player, to know when to ask for a screen picture. */
    private static final Map<UUID, Integer> COUNT = new HashMap<>();
    /** Waiting for a screen picture until this tick, then the report goes anyway. */
    private static final Map<UUID, Long> SHOT_UNTIL = new HashMap<>();
    private static long lastApiTest;

    private AiDirector() {}

    public static boolean enabled() {
        return DeepSeek.hasKey();
    }

    public static void reset() {
        NEXT.clear();
        WAITING.clear();
        CHAT.clear();
        PLACED.clear();
        COUNT.clear();
        SHOT_UNTIL.clear();
        Screens.reset();
        SignReplies.reset();
        ActionLog.reset();
        AiCheck.reset();
        AiTalk.reset();
        HideAndSeek.reset();
    }

    // ---------- what the players do ----------

    public static void recordChat(EntityPlayer p, String msg, long time) {
        Deque<String> d = CHAT.computeIfAbsent(p.getUniqueID(), k -> new ArrayDeque<>());
        d.addLast(time + "|" + msg);
        while (d.size() > 6) d.removeFirst();
    }

    public static void recordPlace(EntityPlayer p, BlockPos pos, long time) {
        if (p.dimension != 0) return;
        Deque<long[]> d = PLACED.computeIfAbsent(p.getUniqueID(), k -> new ArrayDeque<>());
        d.addLast(new long[]{pos.toLong(), time});
        while (d.size() > 20) d.removeFirst();
    }

    /** A short note for each player who joins while the AI is on. */
    public static void onLogin(EntityPlayerMP p) {
        if (!enabled() || !QuietConfig.aiJoinNotice) return;
        boolean pics = QuietConfig.aiImages && QuietConfig.aiScreenPictureEvery > 0;
        TextComponentString msg = new TextComponentString(
                "This server uses DeepSeek AI. What you do and say in the overworld"
                        + (pics ? ", and now and then a picture of your screen," : "")
                        + " is sent to it, and your chat, hits, kills, deaths and hotbar switches are logged on the server."
                        + (pics ? " To stop screen pictures, set sendScreenPictures=false in your config/thequiet.cfg." : ""));
        msg.getStyle().setColor(TextFormatting.DARK_GRAY);
        p.sendMessage(msg);
    }

    // ---------- the loop ----------

    public static void tick(WorldServer ow, QuietData data, int day) {
        if (!enabled() || day < QuietConfig.aiStartDay) return;
        long now = ow.getTotalWorldTime();
        if (now % 20 != 0) return;
        long gap = Math.max(10, QuietConfig.aiSecondsPerPlayer) * 20L;
        for (EntityPlayerMP p : ow.getMinecraftServer().getPlayerList().getPlayers()) {
            if (p.dimension != 0 || p.isDead || p.isSpectator() || p.isCreative()) continue;
            if (Afterlife.isIn(p)) continue;
            UUID id = p.getUniqueID();
            if (WAITING.contains(id)) continue;
            Long shotBy = SHOT_UNTIL.get(id);
            if (shotBy != null) {
                if (now < shotBy && !Screens.answered(id)) continue;
                SHOT_UNTIL.remove(id);
                send(ow, data, p, day, true);
                continue;
            }
            Long next = NEXT.get(id);
            if (next == null) {
                NEXT.put(id, now + 20L * 10); // first report ten seconds after they show up
                continue;
            }
            if (now < next) continue;
            NEXT.put(id, now + gap);
            int n = COUNT.merge(id, 1, Integer::sum);
            int every = QuietConfig.aiScreenPictureEvery;
            if (every > 0 && DeepSeek.imagesAllowed() && n % every == 0) {
                Screens.request(p); // the report waits up to 5 seconds for it
                SHOT_UNTIL.put(id, now + 100);
                continue;
            }
            send(ow, data, p, day, false);
        }
    }

    private static void send(WorldServer ow, QuietData data, EntityPlayerMP p, int day, boolean withShot) {
        UUID id = p.getUniqueID();
        WAITING.add(id);
        String name = p.getName();
        BlockPos feet = new BlockPos(p);
        boolean underground = feet.getY() < QuietConfig.caveLevel && !ow.canSeeSky(feet.up());
        List<String> images = new ArrayList<>();
        StringBuilder pics = new StringBuilder();
        if (DeepSeek.imagesAllowed()) {
            String map = WorldView.mapPicture(ow, p, underground);
            if (map != null) {
                images.add(map);
                pics.append("Picture ").append(images.size()).append(": ").append(WorldView.mapCaption(p, underground));
            }
            String shot = withShot ? Screens.take(id) : null;
            if (shot != null) {
                images.add(shot);
                pics.append("Picture ").append(images.size()).append(": what ").append(name)
                        .append("'s own screen showed a few seconds ago (first person).\n");
            }
        } else {
            Screens.take(id);
        }
        String report = report(ow, data, p, day, pics.toString(), images.isEmpty());
        DeepSeek.ask(AiInstructions.load(), report, images, r -> {
            WAITING.remove(id);
            if (!r.ok) {
                AiActions.LOG.warn("DeepSeek call for {} failed: {}", name, r.error);
                return;
            }
            JsonObject answer = DeepSeek.parseObject(r.content);
            if (answer == null) {
                AiActions.LOG.warn("DeepSeek answer for {}: {}", name, AiError.text(AiError.NOT_JSON));
                return;
            }
            AiActions.run(ow, AiActions.commands(answer), name);
        });
    }

    // ---------- the report ----------

    private static String report(WorldServer ow, QuietData data, EntityPlayerMP p, int day, String pictures, boolean textMap) {
        StringBuilder sb = new StringBuilder();
        long now = ow.getTotalWorldTime();
        BlockPos feet = new BlockPos(p);
        boolean underground = feet.getY() < QuietConfig.caveLevel && !ow.canSeeSky(feet.up());
        long tod = Math.floorMod(ow.getWorldTime(), 24000L);
        sb.append("REPORT\n");
        sb.append("Day ").append(day).append(", ").append(tod >= 13000 && tod < 23000 ? "night" : "day")
                .append(" (time ").append(tod).append(")\n");
        sb.append("Player: ").append(p.getName()).append(" at ").append(xyz(feet))
                .append(", facing ").append(p.getHorizontalFacing().getName())
                .append(underground ? ", underground" : ", on the surface")
                .append(", light ").append(ow.getLight(feet))
                .append(", health ").append((int) p.getHealth()).append("/20")
                .append(", food ").append(p.getFoodStats().getFoodLevel()).append("/20\n");
        sb.append("Holding: ").append(itemName(p.getHeldItemMainhand())).append("\n");
        sb.append("Inventory: ").append(inventory(p)).append("\n");

        List<String> others = new ArrayList<>();
        for (EntityPlayer o : ow.playerEntities) {
            if (o != p && o.getDistanceSq(p) < 48 * 48) others.add(o.getName() + " at " + xyz(new BlockPos(o)));
        }
        sb.append("Other players within 48 blocks: ").append(others.isEmpty() ? "none (alone)" : String.join("; ", others)).append("\n");

        Deque<String> chat = CHAT.get(p.getUniqueID());
        sb.append("Their recent chat (context only, never answer in chat):");
        if (chat == null || chat.isEmpty()) sb.append(" none\n");
        else {
            sb.append("\n");
            for (String line : chat) {
                int bar = line.indexOf('|');
                long t = Long.parseLong(line.substring(0, bar));
                sb.append("  ").append((now - t) / 20).append("s ago: ").append(line.substring(bar + 1)).append("\n");
            }
        }

        // Holes this player dug underground, nearest first.
        List<long[]> holes = new ArrayList<>();
        boolean pruned = false;
        Iterator<Map.Entry<Long, QuietData.TunnelRec>> it = data.tunnels.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, QuietData.TunnelRec> e = it.next();
            if (!e.getValue().owner.equals(p.getUniqueID())) continue;
            BlockPos h = BlockPos.fromLong(e.getKey());
            double d2 = h.distanceSq(feet);
            if (d2 > 48 * 48) continue;
            if (ow.isBlockLoaded(h)) {
                IBlockState cur = ow.getBlockState(h);
                if (!cur.getMaterial().isReplaceable()) { // filled or built on since
                    it.remove();
                    pruned = true;
                    continue;
                }
            }
            holes.add(new long[]{e.getKey(), (long) d2, e.getValue().stateId});
        }
        if (pruned) data.markDirty();
        holes.sort((a, b) -> Long.compare(a[1], b[1]));
        sb.append("Holes they dug (spot, original block, distance):");
        if (holes.isEmpty()) sb.append(" none\n");
        else {
            sb.append("\n");
            int n = 0;
            // the nearest few and the farthest ones, which are the ones to fill
            List<long[]> pick = new ArrayList<>();
            for (int i = 0; i < holes.size() && i < 8; i++) pick.add(holes.get(i));
            for (int i = Math.max(8, holes.size() - 16); i < holes.size(); i++) pick.add(holes.get(i));
            for (long[] h : pick) {
                BlockPos hp = BlockPos.fromLong(h[0]);
                IBlockState orig = Block.getStateById((int) h[2]);
                sb.append("  ").append(xyz(hp)).append(" ").append(stateName(orig)).append(" ")
                        .append((int) Math.sqrt(h[1])).append("m").append(seen(ow, hp)).append("\n");
                if (++n >= 24) break;
            }
            if (holes.size() > pick.size()) sb.append("  (").append(holes.size() - pick.size()).append(" more in between)\n");
        }

        Deque<long[]> placed = PLACED.get(p.getUniqueID());
        sb.append("Blocks they placed recently:");
        int shown = 0;
        if (placed != null) {
            for (long[] e : placed) {
                BlockPos bp = BlockPos.fromLong(e[0]);
                if (bp.distanceSq(feet) > 48 * 48 || !ow.isBlockLoaded(bp)) continue;
                IBlockState s = ow.getBlockState(bp);
                if (s.getBlock().isAir(s, ow, bp)) continue;
                sb.append(shown == 0 ? "\n" : "").append("  ").append(xyz(bp)).append(" ").append(stateName(s))
                        .append(" ").append((now - e[1]) / 20).append("s ago").append(seen(ow, bp)).append("\n");
                shown++;
            }
        }
        if (shown == 0) sb.append(" none\n");

        sb.append("Torches they placed:");
        shown = 0;
        for (QuietData.TorchRec r : data.torches) {
            if (r.dim != 0) continue;
            BlockPos tp = BlockPos.fromLong(r.pos);
            if (tp.distanceSq(feet) > 48 * 48 || shown >= 10) continue;
            sb.append(shown == 0 ? "\n" : "").append("  ").append(xyz(tp)).append(seen(ow, tp)).append("\n");
            shown++;
        }
        if (shown == 0) sb.append(" none\n");

        nearby(ow, feet, sb);
        Houses.describe(ow, feet, sb);

        sb.append("Signs players wrote on near here (your replies appear on them by themselves):");
        shown = 0;
        for (QuietData.SignRec r : data.signs) {
            BlockPos sp = BlockPos.fromLong(r.pos);
            if (sp.distanceSq(feet) > 48 * 48 || shown >= 8) continue;
            sb.append(shown == 0 ? "\n" : "").append("  ").append(xyz(sp)).append(" by ").append(r.authorName)
                    .append(": \"").append(r.text).append("\"")
                    .append(r.replied ? ", you answered \"" + r.reply + "\"" : r.reply != null ? ", your answer \"" + r.reply + "\" is waiting until nobody looks" : "")
                    .append("\n");
            shown++;
        }
        if (shown == 0) sb.append(" none\n");

        List<ActionLog.Entry> acts = ActionLog.recent(p.getUniqueID());
        sb.append("What they did lately (action log):");
        if (acts.isEmpty()) sb.append(" nothing logged\n");
        else {
            sb.append("\n");
            for (ActionLog.Entry e : acts) {
                sb.append("  ").append(Math.max(0, (now - e.tick) / 20)).append("s ago: ").append(e.text).append("\n");
            }
        }

        if (!pictures.isEmpty()) sb.append(pictures);
        if (textMap) sb.append(WorldView.textMap(ow, p, underground));
        sb.append("Answer with JSON: {\"commands\":[...]} (at most 3).\n");
        return sb.toString();
    }

    /** Doors, signs, chests, buttons and levers within 10 blocks. */
    private static void nearby(WorldServer ow, BlockPos c, StringBuilder sb) {
        Map<String, List<String>> found = new LinkedHashMap<>();
        found.put("Doors, trapdoors, gates", new ArrayList<>());
        found.put("Signs", new ArrayList<>());
        found.put("Chests", new ArrayList<>());
        found.put("Buttons, levers", new ArrayList<>());
        for (BlockPos q : BlockPos.getAllInBoxMutable(c.add(-10, -6, -10), c.add(10, 6, 10))) {
            if (q.getY() < 1 || q.getY() > 255 || !ow.isBlockLoaded(q)) continue;
            IBlockState s = ow.getBlockState(q);
            Block b = s.getBlock();
            if (b == Blocks.AIR || b == Blocks.STONE || b == Blocks.DIRT) continue;
            BlockPos im = q.toImmutable();
            if (b instanceof BlockDoor) {
                if (s.getValue(BlockDoor.HALF) != BlockDoor.EnumDoorHalf.LOWER) continue;
                boolean open = s.getActualState(ow, im).getValue(BlockDoor.OPEN);
                add(found, "Doors, trapdoors, gates", xyz(im) + " door " + (open ? "open" : "closed") + seen(ow, im));
            } else if (b instanceof BlockTrapDoor || b instanceof BlockFenceGate) {
                add(found, "Doors, trapdoors, gates", xyz(im) + " " + name(b) + seen(ow, im));
            } else if (b instanceof BlockButton || b instanceof BlockLever) {
                add(found, "Buttons, levers", xyz(im) + " " + name(b) + seen(ow, im));
            } else {
                TileEntity te = ow.getTileEntity(im);
                if (te instanceof TileEntitySign) {
                    StringBuilder text = new StringBuilder();
                    for (ITextComponent line : ((TileEntitySign) te).signText) {
                        if (line == null) continue;
                        String l = line.getUnformattedText().trim();
                        if (!l.isEmpty()) text.append(text.length() > 0 ? " / " : "").append(l);
                    }
                    add(found, "Signs", xyz(im) + " \"" + text + "\"" + seen(ow, im));
                } else if (te instanceof IInventory) {
                    IInventory inv = (IInventory) te;
                    int used = 0;
                    for (int i = 0; i < inv.getSizeInventory(); i++) if (!inv.getStackInSlot(i).isEmpty()) used++;
                    add(found, "Chests", xyz(im) + " " + name(b) + " (" + used + " slots used)" + seen(ow, im));
                }
            }
        }
        for (Map.Entry<String, List<String>> e : found.entrySet()) {
            sb.append(e.getKey()).append(" within 10 blocks:");
            if (e.getValue().isEmpty()) sb.append(" none\n");
            else {
                sb.append("\n");
                for (String s : e.getValue()) sb.append("  ").append(s).append("\n");
            }
        }
    }

    private static void add(Map<String, List<String>> m, String k, String v) {
        List<String> l = m.get(k);
        if (l.size() < 10) l.add(v);
    }

    private static String seen(WorldServer ow, BlockPos p) {
        return Visibility.canAnyPlayerSee(ow, p) ? " (seen)" : "";
    }

    private static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static String name(Block b) {
        ResourceLocation id = b.getRegistryName();
        return id == null ? "?" : id.toString();
    }

    private static String stateName(IBlockState s) {
        int meta = s.getBlock().getMetaFromState(s);
        return name(s.getBlock()) + (meta != 0 ? " meta " + meta : "");
    }

    private static String itemName(ItemStack s) {
        if (s.isEmpty()) return "nothing";
        ResourceLocation id = s.getItem().getRegistryName();
        return (id == null ? "?" : id.toString()) + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }

    private static String inventory(EntityPlayerMP p) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ItemStack s : p.inventory.mainInventory) add(counts, s);
        for (ItemStack s : p.inventory.armorInventory) add(counts, s);
        for (ItemStack s : p.inventory.offHandInventory) add(counts, s);
        if (counts.isEmpty()) return "empty";
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (parts.size() >= 15) break;
            parts.add(e.getKey() + " x" + e.getValue());
        }
        return String.join(", ", parts);
    }

    private static void add(Map<String, Integer> m, ItemStack s) {
        if (s.isEmpty() || s.getItem().getRegistryName() == null) return;
        m.merge(s.getItem().getRegistryName().toString(), s.getCount(), Integer::sum);
    }

    // ---------- !api ----------

    /** The !api chat command: checks DeepSeek can be reached, understands the commands and can talk. */
    /** Operators, or the owner of a single-player world. */
    public static boolean allowed(EntityPlayerMP p) {
        MinecraftServer server = p.getServer();
        return server != null && (server.getPlayerList().canSendCommands(p.getGameProfile())
                || (server.isSinglePlayer() && p.getName().equals(server.getServerOwner())));
    }

    public static void apiTest(EntityPlayerMP p) {
        MinecraftServer server = p.getServer();
        if (!allowed(p)) {
            say(p, "Only the server owner or an operator can run !api.", TextFormatting.GRAY);
            return;
        }
        if (!enabled()) {
            say(p, AiError.text(AiError.NO_KEY) + ". Put it in config/thequiet.cfg (deepseekApiKey), then restart the world.", TextFormatting.RED);
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs - lastApiTest < 15000) {
            say(p, "A test just ran. Try again in a few seconds.", TextFormatting.GRAY);
            return;
        }
        lastApiTest = nowMs;
        say(p, "Checking DeepSeek...", TextFormatting.GRAY);
        BlockPos f = new BlockPos(p);
        String x = String.valueOf(f.getX()), y = String.valueOf(f.getY()), z = String.valueOf(f.getZ());
        String user = "CONNECTION TEST. Do not act. Reply with JSON in this shape:\n"
                + "{\"say\":\"one short sentence for the chat saying the connection works\",\"commands\":[...]}\n"
                + "In commands, give one example of each of these actions near " + x + " " + y + " " + z
                + " for player " + p.getName() + ": place_block, break_block, move_block, replace_block, toggle_door, press, "
                + "play_sound, edit_sign, move_item, drop_item, wait, do_nothing. They will only be checked, not run.";
        String name = p.getName();
        DeepSeek.ask(AiInstructions.load(), user, r -> {
            EntityPlayerMP pl = server.getPlayerList().getPlayerByUsername(name);
            if (pl == null) return;
            if (!r.ok) {
                say(pl, "DeepSeek test failed: " + r.error + ".", TextFormatting.RED);
                return;
            }
            say(pl, "Reached DeepSeek (" + QuietConfig.deepseekModel + ", " + r.millis + " ms).", TextFormatting.GREEN);
            JsonObject answer = DeepSeek.parseObject(r.content);
            if (answer == null) {
                say(pl, "But " + AiError.text(AiError.NOT_JSON) + ", so it can't control the game yet.", TextFormatting.RED);
                return;
            }
            int good = 0, total = 0;
            Set<String> kinds = new HashSet<>();
            if (answer.has("commands") && answer.get("commands").isJsonArray()) {
                JsonArray arr = answer.getAsJsonArray("commands");
                for (JsonElement e : arr) {
                    if (!e.isJsonObject()) continue;
                    total++;
                    if (AiActions.understood(e.getAsJsonObject()) == null) {
                        good++;
                        String a = AiActions.str(e.getAsJsonObject(), "action");
                        if (a != null) kinds.add(a);
                    }
                }
            }
            say(pl, "Control: " + good + " of " + total + " test commands understood ("
                    + kinds.size() + " of 12 kinds). Nothing was run; type !check to run them for real.", good > 0 ? TextFormatting.GREEN : TextFormatting.RED);
            String said = AiActions.str(answer, "say");
            if (said == null || said.trim().isEmpty()) {
                say(pl, "Talk: " + AiError.text(AiError.NO_TALK) + ".", TextFormatting.RED);
            } else {
                String clean = said.trim();
                if (clean.length() > 200) clean = clean.substring(0, 200);
                say(pl, "[DeepSeek] " + clean, TextFormatting.WHITE);
            }
        });
    }

    private static void say(EntityPlayerMP p, String text, TextFormatting color) {
        TextComponentString msg = new TextComponentString(text);
        msg.getStyle().setColor(color);
        p.sendMessage(msg);
    }
}
