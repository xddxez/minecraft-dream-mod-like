package com.thequiet.ai;

/**
 * Short error codes, so a failing piece can be named in chat and in the server log.
 * D = the DeepSeek connection, A = an action the mod refused or couldn't do, C = the !check test itself.
 * The README lists them all.
 */
public final class AiError {
    private AiError() {}

    // the connection
    public static final String NO_KEY = "D01";
    public static final String NO_CONNECTION = "D02";
    public static final String TIMEOUT = "D03";
    public static final String BAD_KEY = "D04";
    public static final String NO_BALANCE = "D05";
    public static final String BAD_REQUEST = "D06";
    public static final String BAD_SETTINGS = "D07";
    public static final String TOO_MANY = "D08";
    public static final String SERVER_TROUBLE = "D09";
    public static final String OTHER_HTTP = "D10";
    public static final String EMPTY_ANSWER = "D11";
    public static final String NOT_JSON = "D12";
    public static final String IMAGES_REFUSED = "D13";
    public static final String NO_TALK = "D14";

    // actions
    public static final String SPOT = "A10";
    public static final String RULES = "A20";
    public static final String WORLD = "A30";
    public static final String MALFORMED = "A40";
    public static final String UNKNOWN_ACTION = "A41";
    public static final String CRASHED = "A50";
    public static final String NO_EFFECT = "A60";

    // the !check test
    public static final String NOT_GIVEN = "C01";
    public static final String NO_TEST_AREA = "C02";

    public static String describe(String code) {
        switch (code) {
            case NO_KEY: return "no API key set";
            case NO_CONNECTION: return "could not connect to DeepSeek";
            case TIMEOUT: return "DeepSeek took too long to answer";
            case BAD_KEY: return "DeepSeek refused the API key";
            case NO_BALANCE: return "the DeepSeek account has no balance";
            case BAD_REQUEST: return "DeepSeek rejected the request";
            case BAD_SETTINGS: return "DeepSeek did not accept the settings (check the model name)";
            case TOO_MANY: return "too many requests to DeepSeek right now";
            case SERVER_TROUBLE: return "DeepSeek's servers are having trouble";
            case OTHER_HTTP: return "DeepSeek answered with an error";
            case EMPTY_ANSWER: return "DeepSeek's answer was empty or unreadable";
            case NOT_JSON: return "DeepSeek's answer was not JSON";
            case IMAGES_REFUSED: return "DeepSeek refused the pictures, sent text only";
            case NO_TALK: return "DeepSeek sent no message";
            case SPOT: return "spot not allowed";
            case RULES: return "against the mod's rules";
            case WORLD: return "the world didn't match the command";
            case MALFORMED: return "command written wrong";
            case UNKNOWN_ACTION: return "unknown action";
            case CRASHED: return "the action crashed";
            case NO_EFFECT: return "ran but nothing changed";
            case NOT_GIVEN: return "DeepSeek gave no command for it";
            case NO_TEST_AREA: return "no free space for the test area";
            default: return "unknown problem";
        }
    }

    /** "[D04] DeepSeek refused the API key" */
    public static String text(String code) {
        return "[" + code + "] " + describe(code);
    }

    /** Which code an action's skip reason (from AiActions) belongs to. */
    public static String forReason(String why) {
        if (why == null) return null;
        String w = why.toLowerCase();
        if (w.startsWith("error ")) return CRASHED;
        if (w.equals("unknown action")) return UNKNOWN_ACTION;
        if (w.contains("coordinates") || w.contains("sign text must") || w.contains("no player named")) return MALFORMED;
        if (w.contains("outside the world") || w.contains("not loaded") || w.contains("no player within")
                || w.contains("can see it") || w.contains("monument") || w.contains("test area")) return SPOT;
        if (w.contains("banned") || w.contains("can't be") || w.contains("allowed list") || w.contains("two-block")) return RULES;
        return WORLD;
    }
}
