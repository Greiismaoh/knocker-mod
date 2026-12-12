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
    public static final ForgeConfigSpec.IntValue MIN_GAP_SECONDS;
    public static final ForgeConfigSpec.DoubleValue SUBTITLE_SCALE;
    public static final ForgeConfigSpec.IntValue SUBTITLE_LIFT;
    public static final ForgeConfigSpec.BooleanValue SPEECH_SOUNDS;
    public static final ForgeConfigSpec.BooleanValue ENVIRONMENT_REACTIONS;
    public static final ForgeConfigSpec.DoubleValue CHATTINESS;
    public static final ForgeConfigSpec.BooleanValue SLEEP_MECHANICS;
    public static final ForgeConfigSpec.BooleanValue JEALOUSY;
    public static final ForgeConfigSpec.BooleanValue SHADOW_GUARDIAN;
    public static final ForgeConfigSpec.IntValue SHADOW_COOLDOWN_SECONDS;
    public static final ForgeConfigSpec.BooleanValue MEMORIES;
    public static final ForgeConfigSpec.BooleanValue NIGHT_WATCH;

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
        SUBTITLE_SCALE = b
                .comment("Size of the on-screen subtitles. 1.0 = normal Minecraft text, 0.8 = a bit smaller.")
                .defineInRange("subtitleScale", 0.8D, 0.5D, 1.5D);
        SUBTITLE_LIFT = b
                .comment("How many GUI pixels above the bottom of the screen the subtitles sit (lower = closer to the hotbar).")
                .defineInRange("subtitleLift", 62, 20, 200);
        SPEECH_SOUNDS = b
                .comment("A short sound (pitch depends on bond and mood) every time it speaks or reacts.")
                .define("speechSounds", true);
        ENVIRONMENT_REACTIONS = b
                .comment("It reacts to the world: rain, lightning, caves, falls, fire, hostile mobs, items in your hand...")
                .define("environmentReactions", true);
        CHATTINESS = b
                .comment("How often it comments on things by itself. 1.0 = normal, 0.5 = half as often, 2.0 = twice as often.")
                .defineInRange("chattiness", 1.0D, 0.2D, 4.0D);
        MIN_GAP_SECONDS = b
                .comment("Minimum seconds of silence between two ordinary comments (a little random, shorter when it is close to you,",
                        "longer for a Stranger). Danger, death and personal moments (sleep, jealousy...) ignore the long gap.")
                .defineInRange("minGapSeconds", 45, 5, 600);
        SLEEP_MECHANICS = b
                .comment("A bed next to yours, villager beds and far-away beds change how it reacts when you sleep and wake up.")
                .define("sleepMechanics", true);
        JEALOUSY = b
                .comment("Trading with villagers, sleeping in their beds and petting animals in front of it stirs its emotions.")
                .define("jealousy", true);
        SHADOW_GUARDIAN = b
                .comment("In the dark, or when something comes at you from behind, it can step out of the shadows, hit or shove the mob and vanish.")
                .define("shadowGuardian", true);
        SHADOW_COOLDOWN_SECONDS = b
                .comment("Base cooldown of the shadow guardian (shorter when it is more bonded to you).")
                .defineInRange("shadowCooldownSeconds", 45, 10, 600);
        MEMORIES = b
                .comment("It can pick up some of the things you drop (flowers, food, discs...) as keepsakes, mention them and sometimes give them back.")
                .define("memories", true);
        NIGHT_WATCH = b
                .comment("Night stalking extras: watching through windows, hiding from rain, getting closer when you are AFK, copying your sneak, faint sounds and particles.")
                .define("nightWatch", true);
        b.pop();
        SPEC = b.build();
    }

    private Config() {}
}
