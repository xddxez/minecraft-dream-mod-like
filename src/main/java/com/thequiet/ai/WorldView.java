package com.thequiet.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

/**
 * How DeepSeek sees the world without a 3D renderer:
 * a top-down map picture drawn by the server (the main view), and a small text map as a cheap backup.
 * Underground, both show a flat slice at the player's feet instead of the surface.
 */
public final class WorldView {
    /** The map picture covers this many blocks on each side. */
    public static final int MAP_BLOCKS = 64;
    public static final int PX = 4;

    private WorldView() {}

    // ---------- the map picture ----------

    /** A PNG as a data: URL, or null if it couldn't be drawn. */
    public static String mapPicture(WorldServer ow, EntityPlayer p, boolean underground) {
        try {
            BlockPos feet = new BlockPos(p);
            int x0 = feet.getX() - MAP_BLOCKS / 2, z0 = feet.getZ() - MAP_BLOCKS / 2;
            int size = MAP_BLOCKS * PX;
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            int[] lastHeight = new int[MAP_BLOCKS];
            for (int dz = 0; dz < MAP_BLOCKS; dz++) {
                for (int dx = 0; dx < MAP_BLOCKS; dx++) {
                    int x = x0 + dx, z = z0 + dz;
                    BlockPos col = new BlockPos(x, feet.getY(), z);
                    int rgb;
                    if (!ow.isBlockLoaded(col)) {
                        rgb = 0x000000;
                    } else if (underground) {
                        rgb = sliceColor(ow, col);
                    } else {
                        BlockPos top = top(ow, x, z);
                        IBlockState s = ow.getBlockState(top);
                        rgb = color(ow, s, top);
                        int h = top.getY();
                        if (dz > 0) {
                            if (h > lastHeight[dx]) rgb = shade(rgb, 1.0);
                            else if (h < lastHeight[dx]) rgb = shade(rgb, 0.7);
                            else rgb = shade(rgb, 0.86);
                        }
                        lastHeight[dx] = h;
                        int mark = marker(s.getBlock());
                        if (mark >= 0) {
                            fill(img, dx * PX, dz * PX, PX, PX, rgb);
                            fill(img, dx * PX + 1, dz * PX + 1, PX - 2, PX - 2, mark);
                            continue;
                        }
                    }
                    fill(img, dx * PX, dz * PX, PX, PX, rgb);
                }
            }
            // players: red is the one this report is about, blue are the others
            for (EntityPlayer o : ow.playerEntities) {
                if (o.isSpectator()) continue;
                double px = (o.posX - x0) * PX, pz = (o.posZ - z0) * PX;
                if (px < 0 || pz < 0 || px >= size || pz >= size) continue;
                int c = o == p ? 0xFF2020 : 0x2060FF;
                fill(img, (int) px - 3, (int) pz - 3, 7, 7, 0xFFFFFF);
                fill(img, (int) px - 2, (int) pz - 2, 5, 5, c);
                double yaw = Math.toRadians(o.rotationYaw);
                double fx = -Math.sin(yaw), fz = Math.cos(yaw);
                for (int i = 4; i < 14; i++) {
                    int lx = (int) (px + fx * i), lz = (int) (pz + fz * i);
                    if (lx >= 0 && lz >= 0 && lx < size && lz < size) img.setRGB(lx, lz, c);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Throwable t) {
            AiActions.LOG.warn("Could not draw the map picture ({})", t.getClass().getSimpleName());
            return null;
        }
    }

    public static String mapCaption(EntityPlayer p, boolean underground) {
        BlockPos feet = new BlockPos(p);
        int x0 = feet.getX() - MAP_BLOCKS / 2, z0 = feet.getZ() - MAP_BLOCKS / 2;
        return "Map picture: " + (underground ? "a flat slice at the player's feet (Y " + feet.getY()
                + "): light colours are open floor, dark colours are rock and walls" : "top-down view of the surface")
                + ". North is up, " + PX + " pixels per block, " + MAP_BLOCKS + "x" + MAP_BLOCKS + " blocks. "
                + "The top-left corner is block x " + x0 + ", z " + z0 + ", so a pixel at (px, py) is block x "
                + x0 + "+px/" + PX + ", z " + z0 + "+py/" + PX + ". Red square with a line = " + p.getName()
                + " and where they face; blue = other players. Small dots: yellow torch, brown door, orange chest, white sign.\n";
    }

    private static BlockPos top(WorldServer ow, int x, int z) {
        BlockPos h = ow.getPrecipitationHeight(new BlockPos(x, 0, z));
        BlockPos q = h.down();
        while (q.getY() > 0 && ow.isAirBlock(q)) q = q.down();
        return q;
    }

    private static int sliceColor(WorldServer ow, BlockPos feet) {
        IBlockState at = ow.getBlockState(feet), head = ow.getBlockState(feet.up());
        int mark = marker(at.getBlock());
        if (mark < 0) mark = marker(head.getBlock());
        if (mark >= 0) return mark;
        boolean open = !at.getMaterial().blocksMovement() && !head.getMaterial().blocksMovement();
        if (open) {
            if (at.getMaterial().isLiquid()) return color(ow, at, feet);
            BlockPos below = feet.down();
            IBlockState floor = ow.getBlockState(below);
            if (floor.getMaterial() == Material.AIR) return 0x202040; // a drop
            return shade(lighten(color(ow, floor, below)), 1.0);
        }
        return shade(color(ow, at, feet), 0.35);
    }

    private static int color(WorldServer ow, IBlockState s, BlockPos pos) {
        MapColor mc = s.getMapColor(ow, pos);
        return mc == null ? 0 : mc.colorValue;
    }

    private static int marker(Block b) {
        if (b instanceof BlockTorch) return 0xFFE040;
        if (b instanceof BlockDoor || b instanceof BlockTrapDoor || b instanceof BlockFenceGate) return 0x8B5A2B;
        if (b instanceof BlockChest) return 0xFF9000;
        if (b == Blocks.STANDING_SIGN || b == Blocks.WALL_SIGN) return 0xFFFFFF;
        return -1;
    }

    private static int shade(int rgb, double f) {
        int r = (int) (((rgb >> 16) & 255) * f), g = (int) (((rgb >> 8) & 255) * f), b = (int) ((rgb & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    private static int lighten(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return ((r + 255) / 2 << 16) | ((g + 255) / 2 << 8) | (b + 255) / 2;
    }

    private static void fill(BufferedImage img, int x, int y, int w, int h, int rgb) {
        for (int i = Math.max(0, x); i < Math.min(img.getWidth(), x + w); i++) {
            for (int j = Math.max(0, y); j < Math.min(img.getHeight(), y + h); j++) img.setRGB(i, j, rgb);
        }
    }

    // ---------- the text map ----------

    /** A 21x21 text grid around the player, north up. */
    public static String textMap(WorldServer ow, EntityPlayer p, boolean underground) {
        BlockPos feet = new BlockPos(p);
        int r = 10;
        StringBuilder sb = new StringBuilder();
        sb.append("Text map (").append(underground ? "slice at the player's feet" : "surface, top blocks")
                .append("), north up, each character one block. Top-left is x ").append(feet.getX() - r)
                .append(", z ").append(feet.getZ() - r).append(".\n");
        sb.append("Key: @ player, P other player, # rock/wall, . open floor, _ drop, , grass/dirt, ~ water, ! lava, ")
                .append("^ tree, W wood/planks, G glass, D door, T torch, C chest, S sign, ? not loaded\n");
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                int x = feet.getX() + dx, z = feet.getZ() + dz;
                char ch = '?';
                BlockPos col = new BlockPos(x, feet.getY(), z);
                if (ow.isBlockLoaded(col)) {
                    ch = underground ? sliceChar(ow, col) : surfaceChar(ow.getBlockState(top(ow, x, z)));
                }
                for (EntityPlayer o : ow.playerEntities) {
                    if (o.isSpectator()) continue;
                    if ((int) Math.floor(o.posX) == x && (int) Math.floor(o.posZ) == z) ch = o == p ? '@' : 'P';
                }
                sb.append(ch);
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private static char sliceChar(WorldServer ow, BlockPos feet) {
        IBlockState at = ow.getBlockState(feet), head = ow.getBlockState(feet.up());
        char special = special(at.getBlock());
        if (special == ' ') special = special(head.getBlock());
        if (special != ' ') return special;
        if (at.getBlock() instanceof BlockLiquid) return at.getMaterial() == Material.LAVA ? '!' : '~';
        if (!at.getMaterial().blocksMovement() && !head.getMaterial().blocksMovement()) {
            return ow.getBlockState(feet.down()).getMaterial() == Material.AIR ? '_' : '.';
        }
        Block b = at.getBlock();
        if (b instanceof BlockLog || b instanceof BlockPlanks) return 'W';
        if (b == Blocks.GLASS || b == Blocks.GLASS_PANE || b == Blocks.STAINED_GLASS || b == Blocks.STAINED_GLASS_PANE) return 'G';
        return '#';
    }

    private static char surfaceChar(IBlockState s) {
        Block b = s.getBlock();
        char special = special(b);
        if (special != ' ') return special;
        if (b instanceof BlockLiquid) return s.getMaterial() == Material.LAVA ? '!' : '~';
        if (b instanceof BlockLeaves) return '^';
        if (b instanceof BlockLog || b instanceof BlockPlanks) return 'W';
        if (b == Blocks.GLASS || b == Blocks.GLASS_PANE || b == Blocks.STAINED_GLASS || b == Blocks.STAINED_GLASS_PANE) return 'G';
        if (b == Blocks.GRASS || b == Blocks.DIRT || b == Blocks.TALLGRASS || b == Blocks.SAND) return ',';
        return '#';
    }

    private static char special(Block b) {
        if (b instanceof BlockTorch) return 'T';
        if (b instanceof BlockDoor || b instanceof BlockTrapDoor || b instanceof BlockFenceGate) return 'D';
        if (b instanceof BlockChest) return 'C';
        if (b == Blocks.STANDING_SIGN || b == Blocks.WALL_SIGN) return 'S';
        return ' ';
    }
}
