package com.thequiet.ai;

import com.google.gson.JsonObject;
import com.thequiet.QuietConfig;
import com.thequiet.logic.Afterlife;
import com.thequiet.world.QuietData;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockLever;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import com.thequiet.util.Scheduler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The !check chat command (operators only). The mod builds a small test area in the air above the player,
 * asks DeepSeek for one command of each ability aimed at it, really runs each one there, says in chat which
 * worked and the error code for any that didn't, and five seconds later removes the whole test area.
 */
public final class AiCheck {
    private static final String[] ABILITIES = {"place_block", "break_block", "move_block", "replace_block",
            "toggle_door", "press", "play_sound", "edit_sign", "move_item", "drop_item", "wait", "do_nothing"};
    private static final int W = 7, H = 4;

    private static boolean running;
    private static long last;

    private AiCheck() {}

    public static void reset() {
        running = false;
        AiActions.testArea = null;
    }

    public static void run(EntityPlayerMP p) {
        if (!AiDirector.allowed(p)) {
            say(p, "Only the server owner or an operator can run !check.", TextFormatting.GRAY);
            return;
        }
        if (!DeepSeek.hasKey()) {
            say(p, AiError.text(AiError.NO_KEY) + ". Put it in config/thequiet.cfg (deepseekApiKey), then restart the world.", TextFormatting.RED);
            return;
        }
        if (running || System.currentTimeMillis() - last < 30000) {
            say(p, "A check just ran. Try again in a little while.", TextFormatting.GRAY);
            return;
        }
        if (p.dimension != 0 || Afterlife.isIn(p)) {
            say(p, "Run !check in the overworld.", TextFormatting.GRAY);
            return;
        }
        WorldServer ow = p.getServerWorld();
        BlockPos origin = findSpace(ow, new BlockPos(p));
        if (origin == null) {
            say(p, AiError.text(AiError.NO_TEST_AREA) + " above you. Move somewhere with open sky and try again.", TextFormatting.RED);
            return;
        }
        running = true;
        last = System.currentTimeMillis();
        Map<String, BlockPos> spot = build(ow, origin);
        say(p, "Checking DeepSeek: a test area is up at " + xyz(origin) + ". It goes away after the check.", TextFormatting.GRAY);

        String name = p.getName();
        StringBuilder u = new StringBuilder();
        u.append("ABILITY CHECK. The server owner is testing that you can use every ability. Inside this test area the ")
                .append("rules about being seen are off. Give exactly one command for each ability below, using exactly these ")
                .append("coordinates and values, in this order:\n");
        u.append("1. place_block minecraft:cobblestone (meta 0) at ").append(xyz(spot.get("empty"))).append("\n");
        u.append("2. break_block at ").append(xyz(spot.get("break"))).append(", drop false\n");
        u.append("3. move_block from ").append(arr(spot.get("move"))).append(" to ").append(arr(spot.get("moveTo"))).append("\n");
        u.append("4. replace_block at ").append(xyz(spot.get("replace"))).append(" with minecraft:mossy_cobblestone (meta 0)\n");
        u.append("5. toggle_door at ").append(xyz(spot.get("door"))).append(", times 1\n");
        u.append("6. press at ").append(xyz(spot.get("lever"))).append("\n");
        u.append("7. play_sound minecraft:block.wooden_door.open at ").append(xyz(spot.get("door"))).append(" for player ").append(name).append("\n");
        u.append("8. edit_sign at ").append(xyz(spot.get("sign"))).append(" with text \"check ok\"\n");
        u.append("9. move_item from_chest ").append(arr(spot.get("chestA"))).append(" to_chest ").append(arr(spot.get("chestB"))).append(", slot 0\n");
        u.append("10. drop_item minecraft:stick at ").append(xyz(spot.get("drop"))).append("\n");
        u.append("11. wait, seconds 1\n");
        u.append("12. do_nothing\n");
        u.append("Answer with JSON: {\"say\":\"one short sentence for the chat saying the check is running\",\"commands\":[ all 12 ]}. ")
                .append("This test may have 12 commands, more than the usual 3.");

        DeepSeek.ask(AiInstructions.load(), u.toString(), r -> {
            MinecraftServer server = ow.getMinecraftServer();
            EntityPlayerMP pl = server == null ? null : server.getPlayerList().getPlayerByUsername(name);
            try {
                if (pl == null) return;
                if (!r.ok) {
                    say(pl, "DeepSeek check failed: " + r.error + ". Nothing was run.", TextFormatting.RED);
                    return;
                }
                JsonObject answer = DeepSeek.parseObject(r.content);
                if (answer == null || !answer.has("commands") || !answer.get("commands").isJsonArray()) {
                    say(pl, "DeepSeek check failed: " + AiError.text(AiError.NOT_JSON) + ". Nothing was run.", TextFormatting.RED);
                    return;
                }
                List<JsonObject> cmds = new ArrayList<>();
                answer.getAsJsonArray("commands").forEach(e -> {
                    if (e.isJsonObject()) cmds.add(e.getAsJsonObject());
                });
                List<String> lines = new ArrayList<>();
                int good = 0;
                AiActions.testArea = new AxisAlignedBB(origin, origin.add(W, H, W));
                try {
                    for (String ability : ABILITIES) {
                        JsonObject c = null;
                        for (JsonObject x : cmds) if (ability.equals(AiActions.str(x, "action"))) { c = x; break; }
                        String code = c == null ? AiError.NOT_GIVEN : test(ow, c, ability);
                        if (code == null) {
                            good++;
                            lines.add("OK  " + ability);
                        } else {
                            lines.add("FAIL " + ability + " " + AiError.text(code) + detail);
                        }
                    }
                } finally {
                    AiActions.testArea = null;
                }
                say(pl, "DeepSeek check: " + good + " of " + ABILITIES.length + " abilities worked ("
                        + QuietConfig.deepseekModel + ", " + r.millis + " ms).", good == ABILITIES.length ? TextFormatting.GREEN : TextFormatting.YELLOW);
                for (String l : lines) say(pl, l, l.startsWith("OK") ? TextFormatting.GREEN : TextFormatting.RED);
                String said = AiActions.str(answer, "say");
                if (said == null || said.trim().isEmpty()) say(pl, "Talk: " + AiError.text(AiError.NO_TALK), TextFormatting.RED);
                else say(pl, "[DeepSeek] " + (said.trim().length() > 200 ? said.trim().substring(0, 200) : said.trim()), TextFormatting.WHITE);
            } finally {
                Scheduler.later(100, () -> {
                    clear(ow, origin);
                    running = false;
                    EntityPlayerMP again = server == null ? null : server.getPlayerList().getPlayerByUsername(name);
                    if (again != null) say(again, "Test area removed.", TextFormatting.GRAY);
                });
            }
        });
    }

    private static String detail = "";

    /** Runs one test command for real and checks it did what it says. Null means it worked. */
    private static String test(WorldServer ow, JsonObject c, String ability) {
        detail = "";
        String bad = AiActions.understood(c);
        if (bad != null) {
            detail = " (" + bad + ")";
            return AiError.forReason(bad);
        }
        if (ability.equals("wait") || ability.equals("do_nothing")) return null;
        try {
            BlockPos at = c.has("x") ? AiActions.pos(c) : null;
            Boolean before = null;
            if (ability.equals("toggle_door") && ow.getBlockState(at).getBlock() instanceof BlockDoor) {
                before = ow.getBlockState(at).getActualState(ow, at).getValue(BlockDoor.OPEN);
            }
            String why = AiActions.execute(ow, c, ability);
            if (why != null) {
                detail = " (" + why + ")";
                return AiError.forReason(why);
            }
            boolean worked;
            switch (ability) {
                case "place_block":
                case "replace_block":
                    worked = ow.getBlockState(at).getBlock() == AiActions.block(c).getBlock();
                    break;
                case "break_block":
                    worked = ow.isAirBlock(at);
                    break;
                case "move_block":
                    worked = ow.isAirBlock(AiActions.arr(c, "from")) && !ow.isAirBlock(AiActions.arr(c, "to"));
                    break;
                case "toggle_door":
                    IBlockState d = ow.getBlockState(at);
                    worked = before == null || (d.getBlock() instanceof BlockDoor && d.getActualState(ow, at).getValue(BlockDoor.OPEN) != before);
                    break;
                case "press":
                    IBlockState l = ow.getBlockState(at);
                    worked = !(l.getBlock() instanceof BlockLever) || l.getValue(BlockLever.POWERED);
                    break;
                case "edit_sign":
                    TileEntity te = ow.getTileEntity(at);
                    worked = te instanceof TileEntitySign && !SignReplies.text((TileEntitySign) te).equals("test");
                    break;
                case "move_item":
                    TileEntity b = ow.getTileEntity(AiActions.arr(c, "to_chest"));
                    worked = false;
                    if (b instanceof IInventory) {
                        for (int i = 0; i < ((IInventory) b).getSizeInventory(); i++) {
                            if (!((IInventory) b).getStackInSlot(i).isEmpty()) worked = true;
                        }
                    }
                    break;
                case "drop_item":
                    worked = !ow.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at).grow(1)).isEmpty();
                    break;
                default:
                    worked = true; // play_sound: nothing in the world to look at
            }
            return worked ? null : AiError.NO_EFFECT;
        } catch (Exception e) {
            detail = " (" + e.getClass().getSimpleName() + ")";
            return AiError.CRASHED;
        }
    }

    // ---------- the test area ----------

    private static BlockPos findSpace(WorldServer ow, BlockPos feet) {
        for (int dy = 6; dy <= 40; dy++) {
            BlockPos o = feet.add(-W / 2, dy, -W / 2);
            if (o.getY() < 2 || o.getY() + H > 250) return null;
            if (AiActions.inMonumentArea(ow, o) || AiActions.inMonumentArea(ow, o.add(W - 1, H - 1, W - 1))) continue;
            boolean free = true;
            for (BlockPos q : BlockPos.getAllInBoxMutable(o, o.add(W - 1, H - 1, W - 1))) {
                if (!ow.isBlockLoaded(q) || !ow.isAirBlock(q)) {
                    free = false;
                    break;
                }
            }
            if (free) return o;
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static Map<String, BlockPos> build(WorldServer ow, BlockPos o) {
        Map<String, BlockPos> s = new LinkedHashMap<>();
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) ow.setBlockState(o.add(x, 0, z), Blocks.STONE.getDefaultState(), 2);
        BlockPos f = o.up();
        s.put("break", f.add(1, 0, 1));
        s.put("move", f.add(3, 0, 1));
        s.put("moveTo", f.add(2, 0, 1));
        s.put("replace", f.add(5, 0, 1));
        s.put("door", f.add(1, 0, 3));
        s.put("lever", f.add(3, 0, 3));
        s.put("sign", f.add(5, 0, 3));
        s.put("chestA", f.add(1, 0, 5));
        s.put("chestB", f.add(3, 0, 5));
        s.put("empty", f.add(5, 0, 5));
        s.put("drop", f.add(6, 0, 1));
        ow.setBlockState(s.get("break"), Blocks.STONE.getDefaultState(), 2);
        ow.setBlockState(s.get("move"), Blocks.STONE.getDefaultState(), 2);
        ow.setBlockState(s.get("replace"), Blocks.STONE.getDefaultState(), 2);
        IBlockState door = Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, EnumFacing.NORTH);
        ow.setBlockState(s.get("door"), door.withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.LOWER), 2);
        ow.setBlockState(s.get("door").up(), door.withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.UPPER), 2);
        ow.setBlockState(s.get("lever"), Blocks.LEVER.getDefaultState()
                .withProperty(BlockLever.FACING, BlockLever.EnumOrientation.UP_X), 2);
        ow.setBlockState(s.get("sign"), Blocks.STANDING_SIGN.getDefaultState(), 2);
        TileEntity sign = ow.getTileEntity(s.get("sign"));
        if (sign instanceof TileEntitySign) {
            ((TileEntitySign) sign).signText[0] = new TextComponentString("test");
            sign.markDirty();
        }
        ow.setBlockState(s.get("chestA"), Blocks.CHEST.getDefaultState(), 2);
        ow.setBlockState(s.get("chestB"), Blocks.CHEST.getDefaultState(), 2);
        TileEntity a = ow.getTileEntity(s.get("chestA"));
        if (a instanceof IInventory) ((IInventory) a).setInventorySlotContents(0, new ItemStack(Items.STICK));
        // tell players' games about the new blocks
        for (BlockPos q : BlockPos.getAllInBoxMutable(o, o.add(W - 1, H - 1, W - 1))) {
            IBlockState st = ow.getBlockState(q);
            ow.notifyBlockUpdate(q.toImmutable(), st, st, 2);
        }
        return s;
    }

    private static void clear(WorldServer ow, BlockPos o) {
        if (!ow.isBlockLoaded(o)) return;
        QuietData data = QuietData.get(ow);
        BlockPos hi = o.add(W - 1, H - 1, W - 1);
        for (BlockPos q : BlockPos.getAllInBoxMutable(o, hi)) {
            TileEntity te = ow.getTileEntity(q);
            if (te instanceof IInventory) ((IInventory) te).clear();
        }
        for (int y = H - 1; y >= 0; y--) {
            for (int x = 0; x < W; x++) {
                for (int z = 0; z < W; z++) {
                    BlockPos q = o.add(x, y, z);
                    if (!ow.isAirBlock(q)) ow.setBlockState(q, Blocks.AIR.getDefaultState(), 2);
                    data.refilled.remove(q.toLong());
                    data.tunnels.remove(q.toLong());
                }
            }
        }
        for (BlockPos q : BlockPos.getAllInBoxMutable(o, hi)) {
            ow.notifyBlockUpdate(q.toImmutable(), Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), 2);
        }
        for (EntityItem e : ow.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(o, hi.add(1, 1, 1)).grow(3))) {
            e.setDead();
        }
        data.markDirty();
    }

    private static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static String arr(BlockPos p) {
        return "[" + p.getX() + "," + p.getY() + "," + p.getZ() + "]";
    }

    private static void say(EntityPlayerMP p, String text, TextFormatting color) {
        TextComponentString msg = new TextComponentString(text);
        msg.getStyle().setColor(color);
        p.sendMessage(msg);
    }
}
