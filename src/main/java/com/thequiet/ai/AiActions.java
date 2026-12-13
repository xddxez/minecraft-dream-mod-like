package com.thequiet.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thequiet.logic.Afterlife;
import com.thequiet.util.Scheduler;
import com.thequiet.util.Visibility;
import com.thequiet.world.QuietData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The fixed list of things DeepSeek may do, and the checks the mod runs before doing any of them.
 * Anything not on the list, or that fails a check, is skipped and written to the server log.
 */
public final class AiActions {
    static final Logger LOG = LogManager.getLogger("thequiet-ai");
    public static final int MAX_COMMANDS = 3;
    private static final double RANGE = 48.0;

    private static final Set<String> ACTIONS = new HashSet<>(Arrays.asList(
            "place_block", "break_block", "move_block", "replace_block", "toggle_door", "press", "play_sound",
            "edit_sign", "move_item", "drop_item", "wait", "do_nothing"));

    private static final Set<String> BANNED_BLOCKS = new HashSet<>(Arrays.asList(
            "minecraft:bedrock", "minecraft:command_block", "minecraft:chain_command_block",
            "minecraft:repeating_command_block", "minecraft:tnt", "minecraft:lava", "minecraft:flowing_lava",
            "minecraft:fire", "minecraft:portal", "minecraft:end_portal", "minecraft:end_portal_frame",
            "minecraft:end_gateway", "minecraft:barrier", "minecraft:structure_block", "minecraft:structure_void",
            "minecraft:mob_spawner"));

    private static final Set<String> BANNED_ITEMS = new HashSet<>(Arrays.asList(
            "minecraft:bedrock", "minecraft:command_block", "minecraft:chain_command_block",
            "minecraft:repeating_command_block", "minecraft:command_block_minecart", "minecraft:tnt",
            "minecraft:tnt_minecart", "minecraft:lava_bucket", "minecraft:flint_and_steel", "minecraft:fire_charge",
            "minecraft:spawn_egg", "minecraft:barrier", "minecraft:structure_block", "minecraft:end_crystal",
            "minecraft:mob_spawner", "minecraft:end_portal_frame"));

    private static final Set<String> DOOR_SOUNDS = new HashSet<>(Arrays.asList(
            "minecraft:block.wooden_door.open", "minecraft:block.wooden_door.close",
            "minecraft:block.iron_door.open", "minecraft:block.iron_door.close",
            "minecraft:block.wooden_trapdoor.open", "minecraft:block.wooden_trapdoor.close",
            "minecraft:block.fence_gate.open", "minecraft:block.fence_gate.close"));
    private static final Set<String> STEP_SOUNDS = new HashSet<>(Arrays.asList(
            "minecraft:block.stone.step", "minecraft:block.wood.step", "minecraft:block.gravel.step",
            "minecraft:block.grass.step"));
    private static final Set<String> OTHER_SOUNDS = new HashSet<>(Arrays.asList(
            "minecraft:block.chest.open", "minecraft:block.chest.close",
            "minecraft:block.stone.break", "minecraft:block.wood.break"));

    /** While !check runs: the only area actions may touch, and the view rules are skipped inside it. */
    static AxisAlignedBB testArea;

    private AiActions() {}

    // ---------- parsing ----------

    /** Takes the commands out of an answer; at most 3, unknown actions dropped. */
    public static List<JsonObject> commands(JsonObject answer) {
        List<JsonObject> out = new ArrayList<>();
        if (answer == null || !answer.has("commands") || !answer.get("commands").isJsonArray()) return out;
        JsonArray arr = answer.getAsJsonArray("commands");
        for (JsonElement e : arr) {
            if (out.size() >= MAX_COMMANDS) break;
            if (e.isJsonObject() && understood(e.getAsJsonObject()) == null) out.add(e.getAsJsonObject());
        }
        return out;
    }

    /** Checks a command's shape without running it. Returns null if fine, or why not. */
    public static String understood(JsonObject c) {
        String a = str(c, "action");
        if (a == null || !ACTIONS.contains(a)) return "unknown action";
        try {
            switch (a) {
                case "place_block":
                case "replace_block":
                    pos(c);
                    if (block(c) == null) return "unknown or banned block";
                    return null;
                case "break_block":
                case "toggle_door":
                case "press":
                case "edit_sign":
                    pos(c);
                    if (a.equals("edit_sign")) {
                        String t = str(c, "text");
                        if (t == null || t.trim().isEmpty() || t.length() > 25) return "sign text must be 1 to 25 characters";
                    }
                    return null;
                case "move_block":
                    arr(c, "from");
                    arr(c, "to");
                    return null;
                case "play_sound":
                    pos(c);
                    String s = str(c, "sound");
                    if (s == null || !(DOOR_SOUNDS.contains(s) || STEP_SOUNDS.contains(s) || OTHER_SOUNDS.contains(s))) {
                        return "sound not on the allowed list";
                    }
                    if (str(c, "player") == null) return "no player named";
                    return null;
                case "move_item":
                    arr(c, "from_chest");
                    arr(c, "to_chest");
                    return null;
                case "drop_item":
                    pos(c);
                    if (item(c) == null) return "unknown or banned item";
                    return null;
                default:
                    return null; // wait, do_nothing
            }
        } catch (Exception e) {
            return "missing or bad coordinates";
        }
    }

    // ---------- running ----------

    /** Runs a reply's commands in order; "wait" pushes the ones after it back. */
    public static void run(WorldServer ow, List<JsonObject> cmds, String forPlayer) {
        int delay = 0;
        for (JsonObject c : cmds) {
            String a = str(c, "action");
            if ("wait".equals(a)) {
                int s = c.has("seconds") ? c.get("seconds").getAsInt() : 0;
                delay += Math.max(1, Math.min(60, s)) * 20;
                continue;
            }
            if ("do_nothing".equals(a)) continue;
            if (delay == 0) {
                runOne(ow, c, forPlayer);
            } else {
                Scheduler.later(delay, () -> runOne(ow, c, forPlayer));
            }
        }
    }

    private static void runOne(WorldServer ow, JsonObject c, String forPlayer) {
        String a = str(c, "action");
        String why;
        try {
            why = execute(ow, c, a);
        } catch (Exception e) {
            why = "error " + e.getClass().getSimpleName();
        }
        if (why == null) {
            LOG.info("AI ({}): {}", forPlayer, c);
        } else {
            LOG.info("AI ({}) skipped {}: {} {}", forPlayer, c, "[" + AiError.forReason(why) + "]", why);
        }
    }

    /** Returns null when done, or the reason it was skipped. */
    static String execute(WorldServer ow, JsonObject c, String a) {
        switch (a) {
            case "place_block":
            case "replace_block": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                IBlockState want = block(c);
                if (want == null) return "unknown or banned block";
                IBlockState cur = ow.getBlockState(p);
                if (a.equals("place_block") && !cur.getMaterial().isReplaceable()) return "spot is not empty";
                if (a.equals("replace_block") && banned(cur)) return "that block can't be replaced";
                if (!ow.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(p)).isEmpty()) return "a player is there";
                ow.setBlockState(p, want, 3);
                QuietData data = QuietData.get(ow);
                data.tunnels.remove(p.toLong());
                data.addRefilled(p.toLong()); // nothing to farm here either
                data.markDirty();
                return null;
            }
            case "break_block": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                IBlockState cur = ow.getBlockState(p);
                if (cur.getBlock().isAir(cur, ow, p)) return "already air";
                if (banned(cur) || cur.getBlockHardness(ow, p) < 0) return "that block can't be broken";
                boolean drop = c.has("drop") && c.get("drop").getAsBoolean();
                ow.destroyBlock(p, drop);
                return null;
            }
            case "move_block": {
                BlockPos from = arr(c, "from"), to = arr(c, "to");
                String bad = spotCheck(ow, from);
                if (bad == null) bad = spotCheck(ow, to);
                if (bad != null) return bad;
                IBlockState s = ow.getBlockState(from);
                Block b = s.getBlock();
                if (b.isAir(s, ow, from) || banned(s) || s.getBlockHardness(ow, from) < 0) return "that block can't be moved";
                if (b instanceof BlockDoor || b instanceof BlockBed || b instanceof BlockDoublePlant) return "two-block blocks can't be moved";
                if (!ow.getBlockState(to).getMaterial().isReplaceable()) return "target is not empty";
                if (!ow.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(to)).isEmpty()) return "a player is there";
                TileEntity te = ow.getTileEntity(from);
                NBTTagCompound tag = te == null ? null : te.writeToNBT(new NBTTagCompound());
                if (te != null) ow.removeTileEntity(from); // so a chest doesn't spill
                ow.setBlockState(from, Blocks.AIR.getDefaultState(), 3);
                ow.setBlockState(to, s, 3);
                if (tag != null) {
                    TileEntity nte = ow.getTileEntity(to);
                    if (nte != null) {
                        tag.setInteger("x", to.getX());
                        tag.setInteger("y", to.getY());
                        tag.setInteger("z", to.getZ());
                        nte.readFromNBT(tag);
                        nte.markDirty();
                        ow.notifyBlockUpdate(to, s, s, 3);
                    }
                }
                return null;
            }
            case "toggle_door": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                Block b = ow.getBlockState(p).getBlock();
                if (!(b instanceof BlockDoor || b instanceof BlockTrapDoor || b instanceof BlockFenceGate)) return "no door there";
                int times = c.has("times") ? Math.max(1, Math.min(8, c.get("times").getAsInt())) : 1;
                for (int i = 0; i < times; i++) {
                    if (i == 0) toggle(ow, p);
                    else Scheduler.later(i * 8, () -> {
                        if (!Visibility.canAnyPlayerSee(ow, p)) toggle(ow, p);
                    });
                }
                return null;
            }
            case "press": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                IBlockState s = ow.getBlockState(p);
                if (!(s.getBlock() instanceof BlockButton || s.getBlock() instanceof BlockLever)) return "no button or lever there";
                activate(ow, p, s);
                return null;
            }
            case "play_sound": {
                BlockPos p = pos(c);
                String id = str(c, "sound");
                EntityPlayerMP target = ow.getMinecraftServer().getPlayerList().getPlayerByUsername(str(c, "player"));
                if (target == null || target.dimension != 0) return "player not here";
                if (target.getDistanceSq(p) > RANGE * RANGE) return "too far from the player";
                if (!ow.isBlockLoaded(p)) return "not loaded";
                if (DOOR_SOUNDS.contains(id) && !doorNear(ow, p)) return "no door within 5 blocks";
                if (STEP_SOUNDS.contains(id) && !alone(ow, target)) return "the player is not alone";
                SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
                if (sound == null) return "unknown sound";
                target.connection.sendPacket(new SPacketSoundEffect(sound, SoundCategory.BLOCKS,
                        p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1.0F, 1.0F));
                return null;
            }
            case "edit_sign": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                TileEntity te = ow.getTileEntity(p);
                if (!(te instanceof TileEntitySign)) return "no sign there";
                String text = str(c, "text").trim();
                if (text.isEmpty() || text.length() > 25) return "sign text must be 1 to 25 characters";
                TileEntitySign sign = (TileEntitySign) te;
                String[] lines = wrap(text);
                for (int i = 0; i < 4; i++) sign.signText[i] = new TextComponentString(i < lines.length ? lines[i] : "");
                sign.markDirty();
                IBlockState s = ow.getBlockState(p);
                ow.notifyBlockUpdate(p, s, s, 3);
                return null;
            }
            case "move_item": {
                BlockPos from = arr(c, "from_chest"), to = arr(c, "to_chest");
                String bad = spotCheck(ow, from);
                if (bad == null) bad = spotCheck(ow, to);
                if (bad != null) return bad;
                TileEntity a1 = ow.getTileEntity(from), b1 = ow.getTileEntity(to);
                if (!(a1 instanceof IInventory) || !(b1 instanceof IInventory)) return "no chest there";
                IInventory src = (IInventory) a1, dst = (IInventory) b1;
                int slot = c.has("slot") ? c.get("slot").getAsInt() : 0;
                if (slot < 0 || slot >= src.getSizeInventory()) return "no such slot";
                ItemStack stack = src.getStackInSlot(slot);
                if (stack.isEmpty()) return "slot is empty";
                for (int i = 0; i < dst.getSizeInventory(); i++) {
                    if (dst.getStackInSlot(i).isEmpty()) {
                        dst.setInventorySlotContents(i, stack.copy());
                        src.setInventorySlotContents(slot, ItemStack.EMPTY);
                        src.markDirty();
                        dst.markDirty();
                        return null;
                    }
                }
                return "target chest is full";
            }
            case "drop_item": {
                BlockPos p = pos(c);
                String bad = spotCheck(ow, p);
                if (bad != null) return bad;
                Item item = item(c);
                if (item == null) return "unknown or banned item";
                EntityItem e = new EntityItem(ow, p.getX() + 0.5, p.getY() + 0.2, p.getZ() + 0.5, new ItemStack(item));
                e.motionX = e.motionY = e.motionZ = 0;
                ow.spawnEntity(e);
                return null;
            }
            default:
                return "unknown action";
        }
    }

    // ---------- checks ----------

    /** Within 48 blocks of a player, out of everyone's view, loaded, and not in the monument. */
    static String spotCheck(WorldServer ow, BlockPos p) {
        if (testArea != null) {
            return testArea.contains(new net.minecraft.util.math.Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5))
                    ? null : "outside the test area";
        }
        if (p.getY() < 1 || p.getY() > 255) return "outside the world";
        if (!ow.isBlockLoaded(p)) return "not loaded";
        boolean near = false;
        for (EntityPlayer pl : ow.playerEntities) {
            if (!pl.isSpectator() && pl.getDistanceSq(p) <= RANGE * RANGE) near = true;
        }
        if (!near) return "no player within 48 blocks";
        if (Visibility.canAnyPlayerSee(ow, p)) return "a player can see it";
        if (inMonument(ow, p)) return "inside the monument";
        return null;
    }

    public static boolean inMonumentArea(WorldServer ow, BlockPos p) {
        return inMonument(ow, p);
    }

    private static boolean inMonument(WorldServer ow, BlockPos p) {
        QuietData data = QuietData.get(ow);
        if (!data.monumentPlaced) return false;
        int x0 = data.monumentX - Afterlife.SIZE / 2 - 1, z0 = data.monumentZ - Afterlife.SIZE / 2 - 1;
        return p.getX() >= x0 && p.getX() <= x0 + Afterlife.SIZE + 1
                && p.getZ() >= z0 && p.getZ() <= z0 + Afterlife.SIZE + 1
                && p.getY() >= data.monumentY - 1 && p.getY() <= data.monumentY + Afterlife.HEIGHT;
    }

    private static boolean banned(IBlockState s) {
        ResourceLocation id = s.getBlock().getRegistryName();
        return id == null || BANNED_BLOCKS.contains(id.toString());
    }

    private static boolean doorNear(WorldServer ow, BlockPos p) {
        for (BlockPos q : BlockPos.getAllInBoxMutable(p.add(-5, -5, -5), p.add(5, 5, 5))) {
            if (!ow.isBlockLoaded(q)) continue;
            Block b = ow.getBlockState(q).getBlock();
            if (b instanceof BlockDoor || b instanceof BlockTrapDoor || b instanceof BlockFenceGate) return true;
        }
        return false;
    }

    private static boolean alone(WorldServer ow, EntityPlayer p) {
        if (testArea != null) return true;
        for (EntityPlayer o : ow.playerEntities) {
            if (o != p && !o.isSpectator() && o.getDistanceSq(p) < 32 * 32) return false;
        }
        return true;
    }

    // ---------- helpers ----------

    private static void toggle(WorldServer ow, BlockPos p) {
        IBlockState s = ow.getBlockState(p);
        Block b = s.getBlock();
        if (b instanceof BlockDoor) {
            boolean open = s.getActualState(ow, p).getValue(BlockDoor.OPEN);
            ((BlockDoor) b).toggleDoor(ow, p, !open);
        } else if (b instanceof BlockTrapDoor || b instanceof BlockFenceGate) {
            activate(ow, p, s);
        }
    }

    private static void activate(WorldServer ow, BlockPos p, IBlockState s) {
        EntityPlayer fake = FakePlayerFactory.getMinecraft(ow);
        s.getBlock().onBlockActivated(ow, p, s, fake, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.5F, 0.5F);
    }

    static String[] wrap(String text) {
        List<String> lines = new ArrayList<>();
        String rest = text;
        while (!rest.isEmpty() && lines.size() < 4) {
            if (rest.length() <= 15) {
                lines.add(rest);
                break;
            }
            int cut = rest.lastIndexOf(' ', 15);
            if (cut <= 0) cut = 15;
            lines.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        return lines.toArray(new String[0]);
    }

    static String str(JsonObject c, String k) {
        return c.has(k) && c.get(k).isJsonPrimitive() ? c.get(k).getAsString() : null;
    }

    static BlockPos pos(JsonObject c) {
        return new BlockPos(c.get("x").getAsInt(), c.get("y").getAsInt(), c.get("z").getAsInt());
    }

    static BlockPos arr(JsonObject c, String k) {
        JsonArray a = c.getAsJsonArray(k);
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    @SuppressWarnings("deprecation")
    static IBlockState block(JsonObject c) {
        String id = str(c, "block");
        if (id == null) return null;
        ResourceLocation rl = new ResourceLocation(id);
        if (BANNED_BLOCKS.contains(rl.toString()) || !ForgeRegistries.BLOCKS.containsKey(rl)) return null;
        Block b = ForgeRegistries.BLOCKS.getValue(rl);
        if (b == null) return null;
        int meta = c.has("meta") ? Math.max(0, Math.min(15, c.get("meta").getAsInt())) : 0;
        return b.getStateFromMeta(meta);
    }

    static Item item(JsonObject c) {
        String id = str(c, "item");
        if (id == null) return null;
        ResourceLocation rl = new ResourceLocation(id);
        if (BANNED_ITEMS.contains(rl.toString()) || !ForgeRegistries.ITEMS.containsKey(rl)) return null;
        Item it = ForgeRegistries.ITEMS.getValue(rl);
        return it == Items.AIR ? null : it;
    }
}
