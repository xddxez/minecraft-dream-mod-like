package com.thequiet.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thequiet.QuietConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Talks to DeepSeek's chat completions API on a background thread. The key never leaves this class. */
public final class DeepSeek {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "TheQuiet-DeepSeek");
        t.setDaemon(true);
        return t;
    });

    private DeepSeek() {}

    public static final class Result {
        public final boolean ok;
        public final int status;
        public final String content;
        public final String error;
        public final long millis;
        /** Error code from AiError when it failed (or D13 when the pictures were dropped), else null. */
        public final String code;
        /** True if the pictures were sent and accepted. */
        public final boolean sawImages;

        Result(boolean ok, int status, String content, String code, long millis) {
            this(ok, status, content, code, millis, false);
        }

        Result(boolean ok, int status, String content, String code, long millis, boolean sawImages) {
            this.ok = ok;
            this.status = status;
            this.content = content;
            this.code = code;
            this.error = code == null ? null : AiError.text(code);
            this.millis = millis;
            this.sawImages = sawImages;
        }
    }

    /** After DeepSeek refuses pictures, send text only until this time (ms). */
    private static volatile long imagesPausedUntil;

    public static boolean imagesAllowed() {
        return QuietConfig.aiImages && System.currentTimeMillis() >= imagesPausedUntil;
    }

    public static boolean hasKey() {
        return QuietConfig.deepseekApiKey != null && !QuietConfig.deepseekApiKey.trim().isEmpty();
    }

    /** Sends one request; the callback runs later on the server thread. */
    public static void ask(String system, String user, Consumer<Result> onServerThread) {
        ask(system, user, Collections.<String>emptyList(), onServerThread);
    }

    /**
     * Sends one request with pictures (data: URLs, PNG or JPEG). The callback runs later on the server thread.
     * If DeepSeek refuses the pictures, it is asked again with text only and pictures pause for 10 minutes.
     */
    public static void ask(String system, String user, List<String> images, Consumer<Result> onServerThread) {
        final MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (!hasKey()) {
            if (server != null) server.addScheduledTask(() -> onServerThread.accept(new Result(false, 0, null, AiError.NO_KEY, 0)));
            return;
        }
        final String key = QuietConfig.deepseekApiKey.trim();
        final String url = QuietConfig.deepseekUrl.trim();
        final String textModel = QuietConfig.deepseekModel.trim();
        final String visionModel = QuietConfig.deepseekVisionModel.trim().isEmpty() ? textModel : QuietConfig.deepseekVisionModel.trim();
        final List<String> pics = images == null ? Collections.<String>emptyList() : new ArrayList<>(images);
        POOL.submit(() -> {
            Result r;
            if (pics.isEmpty()) {
                r = call(url, key, textModel, system, user, pics);
            } else {
                r = call(url, key, visionModel, system, user, pics);
                if (!r.ok && (r.status == 400 || r.status == 413 || r.status == 422)) {
                    imagesPausedUntil = System.currentTimeMillis() + 10 * 60 * 1000L;
                    AiActions.LOG.warn("DeepSeek {}: sending text only for 10 minutes", AiError.text(AiError.IMAGES_REFUSED));
                    Result t = call(url, key, textModel, system, user, Collections.<String>emptyList());
                    r = t.ok ? new Result(true, t.status, t.content, AiError.IMAGES_REFUSED, t.millis) : t;
                } else if (r.ok) {
                    r = new Result(true, r.status, r.content, null, r.millis, true);
                }
            }
            final Result fin = r;
            if (server != null) server.addScheduledTask(() -> onServerThread.accept(fin));
        });
    }

    /**
     * Text only, with another model (the sign model). If DeepSeek does not accept that model name,
     * it is asked again with deepseekModel.
     */
    public static void askWithModel(String model, String system, String user, Consumer<Result> onServerThread) {
        final String textModel = QuietConfig.deepseekModel.trim();
        final String first = model == null ? "" : model.trim();
        if (first.isEmpty() || first.equals(textModel) || !hasKey()) {
            ask(system, user, onServerThread);
            return;
        }
        final MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        final String key = QuietConfig.deepseekApiKey.trim();
        final String url = QuietConfig.deepseekUrl.trim();
        POOL.submit(() -> {
            Result r = call(url, key, first, system, user, Collections.<String>emptyList());
            if (!r.ok && (r.status == 400 || r.status == 404 || r.status == 422)) {
                AiActions.LOG.warn("DeepSeek did not take the model \"{}\" ({}); using {}", first, r.error, textModel);
                r = call(url, key, textModel, system, user, Collections.<String>emptyList());
            }
            final Result fin = r;
            if (server != null) server.addScheduledTask(() -> onServerThread.accept(fin));
        });
    }

    private static Result call(String url, String key, String model, String system, String user, List<String> images) {
        long start = System.currentTimeMillis();
        HttpURLConnection con = null;
        try {
            JsonObject body = new JsonObject();
            body.addProperty("model", model);
            JsonArray messages = new JsonArray();
            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", system);
            messages.add(sys);
            JsonObject usr = new JsonObject();
            usr.addProperty("role", "user");
            if (images.isEmpty()) {
                usr.addProperty("content", user);
            } else {
                JsonArray parts = new JsonArray();
                JsonObject text = new JsonObject();
                text.addProperty("type", "text");
                text.addProperty("text", user);
                parts.add(text);
                for (String img : images) {
                    JsonObject part = new JsonObject();
                    part.addProperty("type", "image_url");
                    JsonObject u = new JsonObject();
                    u.addProperty("url", img);
                    part.add("image_url", u);
                    parts.add(part);
                }
                usr.add("content", parts);
            }
            messages.add(usr);
            body.add("messages", messages);
            JsonObject thinking = new JsonObject();
            thinking.addProperty("type", "disabled"); // fast answers, cheaper
            body.add("thinking", thinking);
            JsonObject format = new JsonObject();
            format.addProperty("type", "json_object");
            body.add("response_format", format);
            body.addProperty("max_tokens", 1000);
            body.addProperty("stream", false);
            byte[] out = body.toString().getBytes(StandardCharsets.UTF_8);

            con = (HttpURLConnection) new URL(url).openConnection();
            con.setRequestMethod("POST");
            con.setConnectTimeout(10000);
            con.setReadTimeout(60000);
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("Accept", "application/json");
            con.setRequestProperty("Authorization", "Bearer " + key);
            try (OutputStream os = con.getOutputStream()) {
                os.write(out);
            }
            int status = con.getResponseCode();
            InputStream in = status >= 400 ? con.getErrorStream() : con.getInputStream();
            String text = in == null ? "" : readAll(in);
            long ms = System.currentTimeMillis() - start;
            if (status != 200) {
                AiActions.LOG.warn("DeepSeek HTTP {}: {}", status, AiError.text(codeFor(status)));
                return new Result(false, status, null, codeFor(status), ms);
            }
            JsonElement content;
            try {
                JsonObject resp = new JsonParser().parse(text).getAsJsonObject();
                content = resp.getAsJsonArray("choices").get(0).getAsJsonObject()
                        .getAsJsonObject("message").get("content");
            } catch (Exception bad) {
                return new Result(false, status, null, AiError.EMPTY_ANSWER, ms);
            }
            if (content == null || content.isJsonNull() || content.getAsString().trim().isEmpty()) {
                return new Result(false, status, null, AiError.EMPTY_ANSWER, ms);
            }
            return new Result(true, status, content.getAsString(), null, ms);
        } catch (SocketTimeoutException e) {
            return new Result(false, 0, null, AiError.TIMEOUT, System.currentTimeMillis() - start);
        } catch (Exception e) {
            AiActions.LOG.warn("DeepSeek {} ({})", AiError.text(AiError.NO_CONNECTION), e.getClass().getSimpleName());
            return new Result(false, 0, null, AiError.NO_CONNECTION, System.currentTimeMillis() - start);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String codeFor(int status) {
        switch (status) {
            case 400: case 413: return AiError.BAD_REQUEST;
            case 401: case 403: return AiError.BAD_KEY;
            case 402: return AiError.NO_BALANCE;
            case 422: return AiError.BAD_SETTINGS;
            case 429: return AiError.TOO_MANY;
            default: return status >= 500 ? AiError.SERVER_TROUBLE : AiError.OTHER_HTTP;
        }
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = is.read(b)) > 0) buf.write(b, 0, n);
            return new String(buf.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Pulls the JSON object out of an answer, even if it came wrapped in text. */
    public static JsonObject parseObject(String content) {
        if (content == null) return null;
        String s = content.trim();
        int a = s.indexOf('{'), b = s.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try {
            JsonElement e = new JsonParser().parse(s.substring(a, b + 1));
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception ex) {
            return null;
        }
    }
}
