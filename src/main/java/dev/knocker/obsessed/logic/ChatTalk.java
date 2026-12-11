package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Conversacion por chat: lo que escribes cerca del Knocker (o diciendo su nombre) se compara con
 * palabras clave y responde con las mismas frases del menu (mismo vinculo, recuerdos y gestos).
 */
public final class ChatTalk {
    private static final double HEAR_RANGE = 12.0D;
    private static final long COOLDOWN = 40L;
    private static final Map<UUID, Long> LAST = new HashMap<>();

    /** palabra clave (sin acentos, minusculas) -> categoria del menu. El orden importa: la primera que coincide gana. */
    private static final Map<String, String> KEYWORDS = new LinkedHashMap<>();

    static {
        // las negaciones van primero para que no las atrape la frase positiva ("no eres real" vs "eres real")
        k("no eres real", "youreNotReal"); k("no te tengo miedo", "notScared"); k("no me asustas", "notScared");
        k("no soy tuyo", "notYours"); k("no soy tuya", "notYours"); k("no te vayas", "dontGo");
        // despedidas / saludos
        k("adios", "goodbye"); k("bye", "goodbye"); k("me voy", "goodbye"); k("hasta luego", "goodbye");
        k("hola", "hello"); k("hello", "hello"); k("buenas", "hello"); k("hey", "hello"); k("que onda", "hello");
        // amor
        k("te quiero", "iLoveYou"); k("te amo", "iLoveYou"); k("i love you", "iLoveYou");
        k("te extrano", "missedYou"); k("te echo de menos", "missedYou"); k("miss you", "missedYou");
        k("quedate", "stayWithMe"); k("no te vayas", "dontGo"); k("dont go", "dontGo");
        // quien es
        k("quien eres", "whoAreYou"); k("who are you", "whoAreYou");
        k("que eres", "whatAreYou"); k("what are you", "whatAreYou");
        k("eres real", "areYouReal"); k("are you real", "areYouReal");
        k("no eres real", "youreNotReal");
        k("eras humano", "wereYouHuman");
        k("que quieres", "whatDoYouWant"); k("what do you want", "whatDoYouWant");
        k("por que yo", "whyMe"); k("why me", "whyMe");
        k("duermes", "doYouSleep");
        // vigilar / seguir
        k("me sigues", "areYouFollowing"); k("me estas siguiendo", "areYouFollowing"); k("following me", "areYouFollowing");
        k("me vigilas", "areYouWatching"); k("me estas viendo", "areYouWatching"); k("watching me", "areYouWatching");
        k("deja de mirarme", "stopWatching"); k("deja de vigilarme", "stopWatching");
        k("te veo", "iSeeYou"); k("i see you", "iSeeYou");
        k("te escucho", "iCanHearYou"); k("te oigo", "iCanHearYou");
        k("acercate", "comeCloser"); k("come closer", "comeCloser");
        // miedo / rechazo
        k("tengo miedo", "youScareMe"); k("me das miedo", "youScareMe"); k("scared", "youScareMe");
        k("no te tengo miedo", "notScared"); k("no me asustas", "notScared");
        k("no soy tuyo", "notYours"); k("no soy tuya", "notYours");
        k("vete", "goAway"); k("largate", "goAway"); k("go away", "goAway"); k("dejame en paz", "pleaseLeave");
        // cortesia
        k("perdon", "sorry"); k("lo siento", "sorry"); k("sorry", "sorry");
        k("gracias", "thankYou"); k("thank", "thankYou");
        k("cuanto tiempo", "howLong"); k("how long", "howLong");
        // charla
        k("estas solo", "areYouLonely"); k("lonely", "areYouLonely");
        k("cuentame un secreto", "tellSecret"); k("un secreto", "tellSecret"); k("secret", "tellSecret");
        k("chiste", "tellJoke"); k("joke", "tellJoke");
        k("canta", "singSomething"); k("cantame", "singSomething");
        k("confias en mi", "trustYou"); k("de que tienes miedo", "afraidOf");
        k("la noche", "likeNight"); k("night", "likeNight");
        k("piensas en mi", "thinkOfMe");
        k("tengo hambre", "needFood"); k("hungry", "needFood");
        k("voy a minar", "goingMining"); k("construi una casa", "builtHouse"); k("hice una casa", "builtHouse");
    }

    /** Respuestas cuando no entiende nada en concreto. */
    private static final String[] FALLBACK = {"silence", "beenThinking", "whatDoYouWant", "iSeeYou", "iKnow", "ambient"};

    private ChatTalk() {}

    private static void k(String word, String category) {
        KEYWORDS.put(word, category);
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Llamado desde el evento de chat (hilo del servidor). */
    public static void onChat(ServerPlayer player, String raw) {
        if (raw == null || raw.isBlank() || raw.startsWith(".") || raw.startsWith("/")) return;
        KnockerEntity k = KnockerEntity.findAny(player.server);
        if (k == null || !k.isAlive() || k.level() != player.level()) return;
        String text = normalize(raw);
        boolean named = text.contains("knocker");
        if (!named && (k.isDayHidden() || k.distanceTo(player) > HEAR_RANGE)) return;
        if (named && k.distanceTo(player) > 64.0D) return;

        long now = player.level().getGameTime();
        Long last = LAST.get(player.getUUID());
        if (last != null && now - last < COOLDOWN) return;
        LAST.put(player.getUUID(), now);

        String category = pick(text, player.getRandom());
        int delay = 20 + player.getRandom().nextInt(25); // como si lo pensara un momento
        Scheduler.later(delay, () -> {
            if (player.hasDisconnected() || !k.isAlive()) return;
            MenuActions.handleCategory(player, category);
        });
    }

    private static String pick(String text, RandomSource rnd) {
        String padded = " " + text + " ";
        for (Map.Entry<String, String> e : KEYWORDS.entrySet()) {
            if (padded.contains(" " + e.getKey()) && Dialogue.has(e.getValue())) return e.getValue();
        }
        if (text.equals("si") || text.equals("yes")) return "yes";
        if (text.equals("no")) return "no";
        for (int i = 0; i < 6; i++) {
            String c = FALLBACK[rnd.nextInt(FALLBACK.length)];
            if (Dialogue.has(c)) return c;
        }
        return "silence";
    }
}
