package com.thequiet.ai;

import com.google.gson.JsonObject;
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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Signs players write on in the overworld are saved. DeepSeek writes a 1 to 25 character answer, and the
 * mod puts it on the sign only once no player is looking at it, or every player is more than 32 blocks away.
 */
public final class SignReplies {
    private static final int MAX_SIGNS = 300;
    private static final double FAR = 32.0;
    /** Words that would give it away. */
    private static final Pattern GIVEAWAY = Pattern.compile(
            "(?i)\\b(ai|a\\.i\\.|artificial|deepseek|chatbot|bot|language model|assistant|llm)\\b");

    /** Signs just placed, waiting for their text: position -> {deadline tick, author}. */
    private static final Map<Long, Object[]> PENDING = new HashMap<>();
    private static int inFlight;

    private SignReplies() {}

    public static void reset() {
        PENDING.clear();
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

    /** Once a second. */
    public static void tick(WorldServer ow, QuietData data) {
        if (!DeepSeek.hasKey()) return;
        long now = ow.getTotalWorldTime();
        if (now % 20 != 0) return;

        // 1. pick up the text of new signs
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

        // 2. ask for replies, and 3. write them when nobody is looking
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
                if (!r.asked && r.tries < 3 && inFlight < 2) ask(ow, data, r);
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
        }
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

    private static void ask(WorldServer ow, QuietData data, QuietData.SignRec r) {
        r.asked = true;
        r.tries++;
        inFlight++;
        BlockPos pos = BlockPos.fromLong(r.pos);
        String user = "SIGN\n"
                + "A player (" + r.authorName + ") wrote this on a sign at " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                + ":\n\"" + r.text + "\"\n"
                + "Write your answer for that sign. It appears on the sign when nobody is looking.\n"
                + "1 to 25 characters, precise and eerie, like \"help me\" or \"i am trapped\". Never say you are an AI.\n"
                + "Answer with JSON: {\"text\":\"...\"}";
        long key = r.pos;
        DeepSeek.ask(AiInstructions.load(), user, res -> {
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
            if (t != null) t = t.replace('\n', ' ').replace('\r', ' ').trim();
            if (t == null || t.isEmpty() || t.length() > 25 || GIVEAWAY.matcher(t).find()) {
                AiActions.LOG.info("Sign reply not used ({}): {}", a == null ? AiError.text(AiError.NOT_JSON) : "1 to 25 characters, no AI words", t);
                cur.asked = false;
                return;
            }
            cur.reply = t;
            data.markDirty();
        });
    }
}
