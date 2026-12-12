package dev.knocker.obsessed;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Config {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue FIRST_APPEARANCE_TICKS;
    public static final ForgeConfigSpec.BooleanValue GIVE_WHISPER;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ROMANCE;
    public static final ForgeConfigSpec.BooleanValue CHAT_REPLIES;
    public static final ForgeConfigSpec.ConfigValue<String> LANGUAGE;
    public static final ForgeConfigSpec.BooleanValue SUBTITLES;
    public static final ForgeConfigSpec.BooleanValue SUBTITLES_ALSO_IN_CHAT;
    public static final ForgeConfigSpec.BooleanValue CINEMATIC_BARS;
    public static final ForgeConfigSpec.BooleanValue SPEECH_SOUNDS;
    public static final ForgeConfigSpec.BooleanValue ENVIRONMENT_REACTIONS;
    public static final ForgeConfigSpec.DoubleValue CHATTINESS;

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
        SUBTITLES = b
                .comment("Show what the Knocker says as a gray, semi-transparent subtitle on screen instead of in the chat.")
                .define("subtitles", true);
        SUBTITLES_ALSO_IN_CHAT = b
                .comment("Also write the Knocker's lines in the chat (so you can scroll back and re-read them).")
                .define("subtitlesAlsoInChat", false);
        CINEMATIC_BARS = b
                .comment("Thin black cinematic bars at the top and bottom of the screen while it speaks.")
                .define("cinematicBars", true);
        SPEECH_SOUNDS = b
                .comment("A short sound (pitch depends on bond and mood) every time it speaks or reacts.")
                .define("speechSounds", true);
        ENVIRONMENT_REACTIONS = b
                .comment("It reacts to the world: rain, lightning, caves, falls, fire, hostile mobs, items in your hand...")
                .define("environmentReactions", true);
        CHATTINESS = b
                .comment("How often it comments on things by itself. 1.0 = normal, 0.5 = half as often, 2.0 = twice as often.")
                .defineInRange("chattiness", 1.0D, 0.2D, 4.0D);
        b.pop();
        SPEC = b.build();
    }

    private Config() {}
}
