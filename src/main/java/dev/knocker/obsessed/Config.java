package dev.knocker.obsessed;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue FIRST_APPEARANCE_TICKS;
    public static final ForgeConfigSpec.BooleanValue GIVE_WHISPER;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ROMANCE;
    public static final ForgeConfigSpec.BooleanValue CHAT_REPLIES;
    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("knocker");
        FIRST_APPEARANCE_TICKS = b
                .comment("World age (in ticks) before the Knocker can appear naturally. 48000 = 2 in-game days.",
                        "Spawn eggs, the Whisper menu and /summon ignore this.")
                .defineInRange("firstAppearanceTicks", 48000, 0, Integer.MAX_VALUE);
        GIVE_WHISPER = b
                .comment("Give every player The Whisper on login (and re-give it if it is lost).")
                .define("giveWhisper", true);
        ENABLE_ROMANCE = b
                .comment("Enable the optional romance route (unlocked at bond 400+, opt-in from the Whisper menu).")
                .define("enableRomance", true);
        CHAT_REPLIES = b
                .comment("The Knocker answers in chat when you talk near it or mention its name.")
                .define("chatReplies", true);
        LANGUAGE = b
                .comment("Language of dialogue and mod messages: \"en\" or \"es\".")
                .define("language", "es", o -> o instanceof String v && (v.equals("en") || v.equals("es")));
        b.pop();
        SPEC = b.build();
    }

    private Config() {}
}
