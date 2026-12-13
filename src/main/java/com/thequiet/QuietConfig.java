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

    @Config.Comment("How fast \"*\" walks in the plank maze (mob speed; a zombie is 0.23, about 2 blocks a second here).")
    public static double starWalkSpeed = 0.21;

    @Config.Comment("How fast \"*\" runs during his 10-second bursts (an angry enderman is 0.45).")
    public static double starBoostSpeed = 0.45;

    @Config.Comment({"Your DeepSeek API key. Leave empty to play without the AI.",
            "When a key is set, DeepSeek runs the caves instead of the built-in refill.",
            "It stays in this server config file and is never sent to players."})
    public static String deepseekApiKey = "";

    @Config.Comment("DeepSeek model name (see DeepSeek's API docs).")
    public static String deepseekModel = "deepseek-flash";

    @Config.Comment("DeepSeek chat completions address.")
    public static String deepseekUrl = "https://api.deepseek.com/chat/completions";

    @Config.Comment("Seconds between AI reports for each player. Lower costs more.")
    @Config.RangeInt(min = 10, max = 3600)
    public static int aiSecondsPerPlayer = 45;

    @Config.Comment("First day the AI starts acting (the caves start on day 2).")
    public static int aiStartDay = 2;

    @Config.Comment("Tell each player when they join that the AI is on and what is sent to DeepSeek.")
    public static boolean aiJoinNotice = true;

    @Config.Comment({"Send DeepSeek pictures: a top-down map the server draws, and now and then a player's screen.",
            "Turn off to send text only (a small text map is sent instead). Pictures cost more per call."})
    public static boolean aiImages = true;

    @Config.Comment({"DeepSeek model used when a report has pictures. DeepSeek's vision guide (Dec 2026) says",
            "deepseek-flash takes images. Leave empty to use deepseekModel."})
    public static String deepseekVisionModel = "deepseek-flash";

    @Config.Comment({"DeepSeek model used to answer signs. A smarter model answers questions better;",
            "signs are few, so the cost stays low. If DeepSeek does not take this name, deepseekModel is used.",
            "Leave empty to use deepseekModel."})
    public static String deepseekSignModel = "deepseek-v4-pro";

    @Config.Comment("Longest answer written on a sign (a sign holds about 60 characters on 4 lines).")
    @Config.RangeInt(min = 10, max = 60)
    public static int signReplyMaxChars = 40;

    @Config.Comment({"Chance (0 to 1) that a sign that is not a question gets \"want to play a game?\" instead of an answer.",
            "Each player is asked at most once every 10 minutes. 0 turns the game off."})
    @Config.RangeDouble(min = 0, max = 1)
    public static double signGameChance = 0.2;

    @Config.Comment("How long hide and seek lasts, in seconds.")
    @Config.RangeInt(min = 20, max = 600)
    public static int hideSeekSeconds = 60;

    @Config.Comment("Ask the player's game for a picture of their screen every this many reports (0 = never).")
    @Config.RangeInt(min = 0, max = 100)
    public static int aiScreenPictureEvery = 4;

    @Config.Comment({"Client setting: let a server running The Quiet's AI ask this game for a small picture of your screen.",
            "Set false and your game always says no."})
    public static boolean sendScreenPictures = true;
}
