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

        Result(boolean ok, int status, String content, String error, long millis) {
            this.ok = ok;
            this.status = status;
            this.content = content;
            this.error = error;
            this.millis = millis;
        }
    }

    public static boolean hasKey() {
        return QuietConfig.deepseekApiKey != null && !QuietConfig.deepseekApiKey.trim().isEmpty();
    }

    /** Sends one request; the callback runs later on the server thread. */
    public static void ask(String system, String user, Consumer<Result> onServerThread) {
        final String key = QuietConfig.deepseekApiKey.trim();
        final String url = QuietConfig.deepseekUrl.trim();
        final String model = QuietConfig.deepseekModel.trim();
        POOL.submit(() -> {
            Result r = call(url, key, model, system, user);
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server != null) server.addScheduledTask(() -> onServerThread.accept(r));
        });
    }

    private static Result call(String url, String key, String model, String system, String user) {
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
            usr.addProperty("content", user);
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
                return new Result(false, status, null, describe(status), ms);
            }
            JsonObject resp = new JsonParser().parse(text).getAsJsonObject();
            JsonElement content = resp.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content");
            if (content == null || content.isJsonNull()) {
                return new Result(false, status, null, "DeepSeek sent an empty answer", ms);
            }
            return new Result(true, status, content.getAsString(), null, ms);
        } catch (SocketTimeoutException e) {
            return new Result(false, 0, null, "DeepSeek took too long to answer", System.currentTimeMillis() - start);
        } catch (Exception e) {
            return new Result(false, 0, null, "Could not reach DeepSeek (" + e.getClass().getSimpleName() + ")",
                    System.currentTimeMillis() - start);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String describe(int status) {
        switch (status) {
            case 400: return "DeepSeek rejected the request (400)";
            case 401: return "DeepSeek refused the API key (401)";
            case 402: return "The DeepSeek account has no balance left (402)";
            case 422: return "DeepSeek did not accept the settings, check the model name (422)";
            case 429: return "Too many requests to DeepSeek right now (429)";
            case 500: case 502: case 503: return "DeepSeek's servers are having trouble (" + status + ")";
            default: return "DeepSeek answered with an error (" + status + ")";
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
