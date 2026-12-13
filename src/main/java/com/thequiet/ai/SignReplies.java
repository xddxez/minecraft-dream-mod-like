package com.thequiet.ai;

import com.google.gson.JsonObject;
import com.thequiet.QuietConfig;
import com.thequiet.util.Visibility;
import com.thequiet.world.QuietData;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Signs players write on in the overworld are saved. From day 2 (aiStartDay) DeepSeek writes an answer, and the
 * mod puts it on the sign only once no player is looking at it, or every player is more than 32 blocks away.
 * A question is always answered first. Now and then a sign that is not a question gets "want to play a game?";
 * the player's next sign saying yes starts hide and seek ("here i come"), and no just carries on talking.
 */
public final class SignReplies {
    private static final int MAX_SIGNS = 300;
    private static final double FAR = 32.0;
    /** How long an offer to play stays open, and the least time between two offers to one player: 10 minutes. */
    private static final long OFFER_TICKS = 20L * 60 * 10;
    /** Words that would give it away. */
    private static final Pattern GIVEAWAY = Pattern.compile(
            "(?i)\\b(ai|a\\.i\\.|artificial|deepseek|chatbot|bot|language model|assistant|llm)\\b");
    private static final Pattern QUESTION = Pattern.compile(
            "(?i)(\\?|^\\s*(who|what|whats|what's|where|wheres|when|why|how|hows|which|whose|are|is|isnt|do|does|did|"
                    + "dont|can|cant|could|will|would|wont|should|shall|am|have|has|may|r u|ru|u)\\b)");
    private static final Pattern YES = Pattern.compile(
            "(?i)^\\s*(yes+|yeah+|yea|ya+|yep|yup|ye|y|sure|ok+|okay|k|fine|alright|aight|lets? (play|go)|let's (play|go)|"
                    + "i will|we will|i do|we do|i'?m in|we'?re in|bet|why not|of course|absolutely|definitely)\\b");
    private static final Pattern NO = Pattern.compile(
            "(?i)^\\s*(no+|nope|nah+|n|never|no thanks|not now|i'?m good|we'?re good|maybe later|later|pass|i don'?t|we don'?t|don'?t)\\b");

    /** Signs just placed, waiting for their text: position -> {deadline tick, author, name}. */
    private static final Map<Long, Object[]> PENDING = new HashMap<>();
    /** Players with an open offer to play: player -> tick the offer runs out. */
    private static final Map<UUID, Long> OFFERS = new HashMap<>();
    /** When each player was last offered a game (tick). */
    private static final Map<UUID, Long> LAST_OFFER = new HashMap<>();
    private static final Random RAND = new Random();
    private static int inFlight;

    private SignReplies() {}

    public static void reset() {
        PENDING.clear();
        OFFERS.clear();
        LAST_OFFER.clear();
        inFlight = 0;
    }

    /** A player put a sign down; its text arrives when they close the editing screen. */
    public static void onPlace(EntityPlayer p, BlockPos pos, long now) {
        if (!DeepSeek.hasKey() || p.dimension != 0) return;
        PENDING.put(pos.toLong(), new Object[]{now + 20L * 120, p.getUniqueID(), p.getName()});
    }

    public static boolean isSign(IBlockState s) {
        return s.getBlock() == Blocks.STANDING_SIGN || s.getBlock() == Blocks.WALL_SIGN;
    }

    public static String text(TileEntitySign sign) {
        StringBuilder sb = new StringBuilder();
        for (ITextComponent line : sign.signText) {
            if (line == null) continue;
            String l = line.getUnformattedText().trim();
            if (!l.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(l);
        }
        return sb.toString();
    }

    static boolean isQuestion(String t) {
        return QUESTION.matcher(t).find();
    }

    /** Once a second. */
    public static void tick(WorldServer ow, QuietData data) {
        if (!DeepSeek.hasKey()) return;
        long now = ow.getTotalWorldTime();
        if (now % 20 != 0) return;

        // 1. pick up the text of new signs (also on day 1, so they are answered once day 2 comes)
        Iterator<Map.Entry<Long, Object[]>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Object[]> e = it.next();
            BlockPos pos = BlockPos.fromLong(e.getKey());
            Object[] v = e.getValue();
            if (now > (Long) v[0] || !ow.isBlockLoaded(pos)) {
                it.remove();
                continue;
            }
            TileEntity te = ow.getTileEntity(pos);
            if (!(te instanceof TileEntitySign)) {
                it.remove();
                continue;
            }
            String t = text((TileEntitySign) te);
            if (t.isEmpty()) continue;
            it.remove();
            data.signs.removeIf(r -> r.pos == e.getKey());
            QuietData.SignRec r = new QuietData.SignRec();
            r.pos = e.getKey();
            r.author = (UUID) v[1];
            r.authorName = (String) v[2];
            r.text = t;
            r.writtenAt = now;
            data.signs.add(r);
            while (data.signs.size() > MAX_SIGNS) data.signs.remove(0);
            data.markDirty();
        }

        // The signs only talk from day 2.
        if (QuietData.day(ow) < QuietConfig.aiStartDay) return;
        OFFERS.values().removeIf(until -> until < now);

        // 2. ask for replies, and 3. write them when nobody is looking
        List<QuietData.SignRec> startGames = new ArrayList<>();
        Iterator<QuietData.SignRec> si = data.signs.iterator();
        while (si.hasNext()) {
            QuietData.SignRec r = si.next();
            if (r.replied) continue;
            BlockPos pos = BlockPos.fromLong(r.pos);
            if (!ow.isBlockLoaded(pos)) continue;
            TileEntity te = ow.getTileEntity(pos);
            if (!(te instanceof TileEntitySign) || !text((TileEntitySign) te).equals(r.text)) {
                si.remove(); // broken, or someone else changed it
                data.markDirty();
                continue;
            }
            if (r.reply == null) {
                if (!r.asked && r.tries < 3 && inFlight < 2) decide(ow, data, r, now);
                continue;
            }
            if (!safeToWrite(ow, pos)) continue; // someone is looking: wait
            if (AiActions.inMonumentArea(ow, pos)) {
                r.replied = true;
                continue;
            }
            TileEntitySign sign = (TileEntitySign) te;
            String[] lines = AiActions.wrap(r.reply);
            for (int i = 0; i < 4; i++) sign.signText[i] = new TextComponentString(i < lines.length ? lines[i] : "");
            sign.markDirty();
            IBlockState s = ow.getBlockState(pos);
            ow.notifyBlockUpdate(pos, s, s, 3);
            r.replied = true;
            data.markDirty();
            AiActions.LOG.info("AI answered the sign at {} {} {} ({}): \"{}\" -> \"{}\"",
                    pos.getX(), pos.getY(), pos.getZ(), r.authorName, r.text, r.reply);
            if (r.game == 1 && r.author != null) {
                OFFERS.put(r.author, now + OFFER_TICKS);
            } else if (r.game == 2) {
                startGames.add(r);
            }
        }
        for (QuietData.SignRec r : startGames) HideAndSeek.start(ow, r.author, BlockPos.fromLong(r.pos));
    }

    /** No player is looking at it, or every player is more than 32 blocks away. */
    static boolean safeToWrite(WorldServer ow, BlockPos pos) {
        boolean allFar = true;
        boolean seen = false;
        for (EntityPlayer p : ow.playerEntities) {
            if (p.isSpectator()) continue;
            if (p.getDistanceSq(pos) <= FAR * FAR) allFar = false;
            if (Visibility.canSee(ow, p, pos)) seen = true;
        }
        return allFar || !seen;
    }

    /** The game offer and the answer to it are decided here; everything else goes to DeepSeek. */
    private static void decide(WorldServer ow, QuietData data, QuietData.SignRec r, long now) {
        UUID who = r.author;
        boolean offerOpen = who != null && OFFERS.containsKey(who);
        boolean question = isQuestion(r.text);
        String note = null;

        if (offerOpen) {
            if (YES.matcher(r.text).find() && !question && !HideAndSeek.running()) {
                OFFERS.remove(who);
                setReply(data, r, "here i come", 2);
                return;
            }
            if (NO.matcher(r.text).find()) {
                OFFERS.remove(who);
                note = "You asked them to play a game and they said no. That is fine: let it go and keep talking with them.";
            }
            // anything else: answer it, and the offer stays open
        } else if (who != null && !question && !HideAndSeek.running() && QuietConfig.signGameChance > 0
                && now - LAST_OFFER.getOrDefault(who, -OFFER_TICKS) >= OFFER_TICKS
                && RAND.nextDouble() < QuietConfig.signGameChance) {
            LAST_OFFER.put(who, now);
            boolean friends = ow.playerEntities.size() > 1;
            setReply(data, r, friends && RAND.nextBoolean() ? "you and your friends want to play a game?" : "want to play a game?", 1);
            return;
        }
        ask(ow, data, r, question, note);
    }

    private static void setReply(QuietData data, QuietData.SignRec r, String text, int game) {
        r.asked = true;
        r.tries++;
        r.reply = text;
        r.game = game;
        data.markDirty();
    }

    /** This player's earlier signs and the answers they got, oldest first (at most 6). */
    private static List<QuietData.SignRec> history(QuietData data, QuietData.SignRec r) {
        List<QuietData.SignRec> out = new ArrayList<>();
        if (r.author == null) return out;
        for (QuietData.SignRec s : data.signs) {
            if (s != r && r.author.equals(s.author) && s.replied && s.reply != null) out.add(s);
        }
        while (out.size() > 6) out.remove(0);
        return out;
    }

    private static void ask(WorldServer ow, QuietData data, QuietData.SignRec r, boolean question, String note) {
        r.asked = true;
        r.tries++;
        inFlight++;
        int max = Math.max(10, Math.min(60, QuietConfig.signReplyMaxChars));
        BlockPos pos = BlockPos.fromLong(r.pos);
        long tod = ow.getWorldTime() % 24000L;
        int online = ow.playerEntities.size();

        StringBuilder u = new StringBuilder();
        u.append("SIGN\n");
        u.append("Day ").append(QuietData.day(ow)).append(", ").append(tod >= 13000 && tod < 23000 ? "night" : "daytime")
                .append(". ").append(online <= 1 ? "They are alone in the world." : (online - 1) + " other player(s) are in the world.")
                .append("\n");
        List<QuietData.SignRec> past = history(data, r);
        if (!past.isEmpty()) {
            u.append("Your conversation with ").append(r.authorName).append(" on signs so far (oldest first):\n");
            for (QuietData.SignRec s : past) {
                u.append("  ").append(r.authorName).append(": \"").append(s.text).append("\"\n");
                u.append("  you: \"").append(s.reply).append("\"\n");
            }
        }
        if (r.author != null) {
            List<ActionLog.Entry> log = ActionLog.recent(r.author);
            if (!log.isEmpty()) {
                u.append("What ").append(r.authorName).append(" did lately (oldest first):\n");
                int from = Math.max(0, log.size() - 8);
                for (int i = from; i < log.size(); i++) u.append("  ").append(log.get(i).kind).append(": ").append(log.get(i).text).append("\n");
            }
        }
        u.append("Now ").append(r.authorName).append(" wrote this on a sign at ")
                .append(pos.getX()).append(" ").append(pos.getY()).append(" ").append(pos.getZ())
                .append(":\n\"").append(r.text).append("\"\n");
        if (note != null) u.append(note).append("\n");
        if (question) {
            u.append("This is a QUESTION. Your first job is to ANSWER IT: give a real, direct, sensible answer to exactly what "
                    + "they asked, using what you know about them and this world. Answer in your own voice, still quiet and eerie, "
                    + "but the answer comes first. Never dodge it, never answer a question with a question.\n");
        } else {
            u.append("Reply to what they wrote, in your own voice: quiet, eerie, and making sense with the conversation so far.\n");
        }
        u.append("Your answer appears on their sign when nobody is looking. 1 to ").append(max)
                .append(" characters, lowercase, no quotes. Never say you are an AI or a bot.")
                .append(" This is a sign answer, not a command, so the 25-character limit for commands does not apply.\n")
                .append("Answer with JSON: {\"text\":\"...\"}");

        long key = r.pos;
        DeepSeek.askWithModel(QuietConfig.deepseekSignModel, AiInstructions.load(), u.toString(), res -> {
            inFlight = Math.max(0, inFlight - 1);
            QuietData.SignRec cur = null;
            for (QuietData.SignRec s : data.signs) if (s.pos == key) cur = s;
            if (cur == null) return;
            if (!res.ok) {
                AiActions.LOG.warn("Sign reply failed: {}", res.error);
                cur.asked = false;
                return;
            }
            JsonObject a = DeepSeek.parseObject(res.content);
            String t = a == null ? null : AiActions.str(a, "text");
            if (t != null) t = t.replace('\n', ' ').replace('\r', ' ').replace("\"", "").trim();
            if (t == null || t.isEmpty() || t.length() > max || GIVEAWAY.matcher(t).find()) {
                AiActions.LOG.info("Sign reply not used ({}): {}", a == null ? AiError.text(AiError.NOT_JSON)
                        : "1 to " + max + " characters, no AI words", t);
                cur.asked = false;
                return;
            }
            cur.reply = t;
            data.markDirty();
        });
    }
}
