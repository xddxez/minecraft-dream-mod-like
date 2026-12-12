package com.thequiet;

import net.minecraftforge.common.config.Config;

@Config(modid = TheQuiet.MODID)
public class QuietConfig {

    @Config.Comment("ID of the plank dimension. Change it only if another mod uses the same ID.")
    @Config.RequiresMcRestart
    public static int dimensionId = 4291;

    @Config.Comment("Blocks broken at or below this Y level count as cave tunnels (caves start around Y=56).")
    public static int caveLevel = 56;

    @Config.Comment("Tunnel blocks within this many blocks of your last broken block stay open.")
    public static int safeDistance = 30;

    @Config.Comment("How small the safe distance gets once the squeeze starts.")
    public static int minSqueezeDistance = 3;

    @Config.Comment("Ticks between each 1-block shrink of the safe distance during the squeeze (20 ticks = 1 second).")
    public static int squeezeShrinkTicks = 30;

    @Config.Comment("How long a torch lasts before it can vanish, in seconds.")
    public static int torchLifetimeSeconds = 300;

    @Config.Comment("Remove every animal, monster and villager from the world.")
    public static boolean emptyWorld = true;

    @Config.Comment("How fast the giant runs at the end of the red light game, in blocks per tick (a sprinting player is about 0.28).")
    public static double giantSpeed = 0.42;

    @Config.Comment("Ticks after the giant finishes turning before moving counts (red light).")
    public static int redLightGraceTicks = 5;

    @Config.Comment("How fast \"*\" walks in the plank maze (mob speed; a zombie is 0.23, about 2 blocks a second here).")
    public static double starWalkSpeed = 0.21;

    @Config.Comment("How fast \"*\" runs during his 10-second bursts (an angry enderman is 0.45).")
    public static double starBoostSpeed = 0.45;
}
