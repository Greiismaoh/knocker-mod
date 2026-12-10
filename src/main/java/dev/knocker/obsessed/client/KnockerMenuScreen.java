package dev.knocker.obsessed.client;

import dev.knocker.obsessed.logic.BondManager;
import dev.knocker.obsessed.logic.Lang;
import dev.knocker.obsessed.logic.RomanceManager;
import dev.knocker.obsessed.network.ActionPacket;
import dev.knocker.obsessed.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The Whisper menu: five talk pages, "The Event" page, the bond page and the romance page. */
public class KnockerMenuScreen extends Screen {
    // NOTE: new pages go at the end, the server sends pages by number (see MenuActions)
    public enum Page { TALK1, TALK2, TALK3, TALK4, EVENT, BOND, ROMANCE, TALK5 }

    private record Entry(String label, String action) {}

    private static final int BUTTON_W = 150;
    private static final int BUTTON_H = 20;
    private static final int GAP = 4;
    private static final int MAX_ROWS = 8;

    private final Page page;
    private final int bond;
    private final boolean pacifist;
    private final int affection;
    private final int romanceState;
    private final int mood;

    public KnockerMenuScreen(Page page, int bond, boolean pacifist, int affection, int romanceState, int mood) {
        super(Component.literal("The Knocker"));
        this.page = page;
        this.bond = bond;
        this.pacifist = pacifist;
        this.affection = affection;
        this.romanceState = romanceState;
        this.mood = mood;
    }

    private static Entry nav(String label, Page p) { return new Entry(label, "nav:" + p.name()); }
    private static Entry cat(String label, String c) { return new Entry(label, "cat:" + c); }

    private List<Entry> entries() {
        List<Entry> e = new ArrayList<>();
        switch (page) {
            case TALK1 -> {
                e.add(nav("\u00a7f\u25ba", Page.TALK2));
                e.add(cat("Who are you?", "whoAreYou"));
                e.add(cat("Are you watching me?", "areYouWatching"));
                e.add(cat("Are you real?", "areYouReal"));
                e.add(cat("Why me?", "whyMe"));
                e.add(cat("How long have you been there?", "howLong"));
                e.add(cat("What do you want?", "whatDoYouWant"));
                e.add(cat("\u00a7cFind me", "findMe"));
                e.add(cat("Help", "help"));
                e.add(new Entry("\u00a76Check bond", "bond"));
                e.add(new Entry("\u00a7d\u2665 Romance", "romance:open"));
                e.add(nav("\u00a78The Event", Page.EVENT));
            }
            case TALK2 -> {
                e.add(nav("\u00a7f\u25c4", Page.TALK1));
                e.add(nav("\u00a7f\u25ba", Page.TALK3));
                e.add(cat("Go away", "goAway"));
                e.add(cat("I'm not scared of you", "notScared"));
                e.add(cat("I know you're there", "iKnow"));
                e.add(cat("I love you", "iLoveYou"));
                e.add(cat("Don't go", "dontGo"));
                e.add(cat("I'm sorry", "sorry"));
                e.add(cat("Hello", "hello"));
                e.add(cat("Goodbye", "goodbye"));
                e.add(cat("You're not real", "youreNotReal"));
                e.add(cat("Do you ever sleep?", "doYouSleep"));
                e.add(cat("Are you following me?", "areYouFollowing"));
                e.add(cat("Thank you", "thankYou"));
                e.add(cat("Yes", "yes"));
                e.add(cat("No", "no"));
                e.add(cat("I miss you", "iMissYou"));
                e.add(cat("If you like me so much, prove it", "proveIt"));
            }
            case TALK3 -> {
                e.add(nav("\u00a7f\u25c4", Page.TALK2));
                e.add(nav("\u00a7f\u25ba", Page.TALK4));
                e.add(cat("...", "silence"));
                e.add(cat("Please leave me alone", "pleaseLeave"));
                e.add(cat("I can hear you breathing", "iCanHearYou"));
                e.add(cat("Stop watching me", "stopWatching"));
                e.add(cat("Come closer", "comeCloser"));
                e.add(cat("I see you", "iSeeYou"));
                e.add(cat("I've been thinking about you", "beenThinking"));
                e.add(cat("I need to find some food.", "needFood"));
                e.add(cat("I'm going mining.", "goingMining"));
                e.add(cat("I built a house.", "builtHouse"));
            }
            case TALK4 -> {
                e.add(nav("\u00a7f\u25c4", Page.TALK3));
                e.add(nav("\u00a7f\u25ba", Page.TALK5));
                e.add(cat("I missed you", "missedYou"));
                e.add(cat("Stay with me", "stayWithMe"));
                e.add(cat("I'm not yours", "notYours"));
                e.add(cat("You scare me", "youScareMe"));
                e.add(cat("What are you?", "whatAreYou"));
                e.add(cat("Have you done this before?", "doneBefore"));
                e.add(cat("Caught you", "caughtYou"));
                e.add(cat("You're kind of pathetic", "pathetic"));
                e.add(cat("Where do you go during the day?", "whereDay"));
                e.add(cat("Tell me something true", "tellTrue"));
                e.add(cat("I need to find a village.", "findVillage"));
                e.add(cat("I'm going to find a cave.", "findCave"));
            }
            case TALK5 -> {
                e.add(nav("\u00a7f\u25c4", Page.TALK4));
                e.add(cat("Are you lonely?", "areYouLonely"));
                e.add(cat("Do you like the night?", "likeNight"));
                e.add(cat("What are you afraid of?", "afraidOf"));
                e.add(cat("Tell me a secret", "tellSecret"));
                e.add(cat("Can I trust you?", "trustYou"));
                e.add(cat("What do you think of me?", "thinkOfMe"));
                e.add(cat("Sing me something", "singSomething"));
                e.add(cat("Tell me a joke", "tellJoke"));
            }
            case EVENT -> {
                e.add(cat("Were you ever human?", "wereYouHuman"));
                e.add(cat("What did they do to you?", "whatDidTheyDo"));
                e.add(cat("Do you know why they chose you?", "whyChooseYou"));
                e.add(cat("What happened after?", "whatHappenedAfter"));
                e.add(cat("Do you remember what you looked like?", "rememberLooks"));
                e.add(cat("Do you remember your name?", "rememberName"));
                e.add(nav("\u00a7f\u25c4", Page.TALK1));
            }
            case ROMANCE -> {
                if (romanceState == 1) {
                    e.add(new Entry("\u00a7d\u2665 Start the romance", "romance:toggle"));
                } else if (romanceState == 3) {
                    e.add(new Entry("\u00a7dSay something sweet", "romance:sweet"));
                    e.add(new Entry("\u00a7dTease it", "romance:tease"));
                    e.add(new Entry("\u00a78Be cold", "romance:cold"));
                    e.add(new Entry("\u00a7dGive a gift", "romance:gift"));
                    e.add(new Entry("\u00a7dHold hands", "romance:hand"));
                    e.add(new Entry("\u00a7dHug  \u00a78(Dating+)", "romance:hug"));
                    e.add(new Entry("\u00a7dGo on a night date  \u00a78(Dating+)", "romance:date"));
                    e.add(new Entry("\u00a77Turn romance OFF", "romance:toggle"));
                    e.add(new Entry("\u00a74End it for good", "romance:breakup"));
                }
                e.add(nav("\u00a77Back", Page.TALK1));
            }
            case BOND -> {
                e.add(new Entry(pacifist
                        ? "\u00a77Combat: OFF \u00a78(threats only) - click to enable"
                        : "\u00a7cCombat: ON \u00a78- click to disable", "toggleCombat"));
                e.add(nav("\u00a77Back", Page.TALK1));
                e.add(new Entry("\u00a78Close", "close"));
            }
        }
        return e;
    }

    @Override
    protected void init() {
        List<Entry> entries = entries();
        int columns = Math.max(1, (entries.size() + MAX_ROWS - 1) / MAX_ROWS);
        int rows = (int) Math.ceil(entries.size() / (double) columns);
        int totalW = columns * BUTTON_W + (columns - 1) * GAP;
        int startX = (this.width - totalW) / 2;
        int startY = page == Page.ROMANCE ? 60 : 52;
        // keep the grid inside small windows
        if (startY + rows * (BUTTON_H + GAP) > this.height - 6) startY = Math.max(24, this.height - 6 - rows * (BUTTON_H + GAP));

        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            int col = i / rows;
            int row = i % rows;
            int x = startX + col * (BUTTON_W + GAP);
            int y = startY + row * (BUTTON_H + GAP);
            this.addRenderableWidget(Button.builder(Component.literal(Lang.t(entry.label())), b -> onPress(entry))
                    .bounds(x, y, BUTTON_W, BUTTON_H).build());
        }
    }

    private void onPress(Entry entry) {
        String a = entry.action();
        if (a.startsWith("nav:")) {
            this.minecraft.setScreen(new KnockerMenuScreen(Page.valueOf(a.substring(4)), bond, pacifist, affection, romanceState, mood));
        } else if (a.equals("close")) {
            this.onClose();
        } else {
            ModNetwork.CHANNEL.sendToServer(new ActionPacket(a));
            // Talking closes the menu (the answer arrives in chat). Bond / combat pages are
            // refreshed by the server answering with a new menu packet.
            if (a.startsWith("cat:")) this.onClose();
            // Interactions play out in the world, so close the menu; open/toggle/end refresh the page.
            if (a.startsWith("romance:") && !a.equals("romance:open") && !a.equals("romance:toggle")
                    && !a.equals("romance:breakup")) this.onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.drawCenteredString(this.font, Component.literal("\u00a78\u00a7l" + Lang.t("The Knocker")), this.width / 2, 14, 0xFFFFFF);
        switch (page) {
            case BOND -> {
                int tier = BondManager.tierOf(bond);
                String text = BondManager.color(tier) + Lang.t("Bond:") + " " + bond + "/" + BondManager.MAX_BOND
                        + "  \u2014  " + Lang.t(BondManager.TIER_LABELS[tier]);
                g.drawCenteredString(this.font, Component.literal(text), this.width / 2, 32, 0xFFFFFF);
            }
            case ROMANCE -> {
                int stage = affection >= 80 ? 2 : (affection >= 40 ? 1 : 0);
                String[] names = {"Crush", "Dating", "Devoted"};
                String[] body;
                switch (romanceState) {
                    case 0 -> body = new String[]{"\u00a77Locked.", "\u00a78It has to be Obsessed with you first (bond 400+)."};
                    case 1 -> body = new String[]{"\u00a7dIt looks at you differently now.", "\u00a78Do you want to start something with it?"};
                    case 2 -> body = new String[]{"\u00a77Its heart already belongs to someone else."};
                    case 4 -> body = new String[]{"\u00a77Romance is disabled in the server config."};
                    default -> body = new String[]{"\u00a7d\u2665 " + Lang.t("Affection:") + " " + affection + "/100  \u2014  " + Lang.t(names[stage]), "\u00a78" + Lang.t("Mood:") + " \u00a77" + Lang.t(RomanceManager.MOODS[Math.max(0, Math.min(3, mood))])};
                }
                for (int i = 0; i < body.length; i++) {
                    g.drawCenteredString(this.font, Component.literal(Lang.t(body[i])), this.width / 2, 28 + i * 12, 0xFFFFFF);
                }
            }
            case EVENT -> {
                g.drawCenteredString(this.font, Component.literal(Lang.t("\u00a77There are things it doesn't talk about easily.")), this.width / 2, 28, 0xFFFFFF);
                g.drawCenteredString(this.font, Component.literal(Lang.t("\u00a78Ask carefully.")), this.width / 2, 40, 0xFFFFFF);
            }
            default -> g.drawCenteredString(this.font, Component.literal(Lang.t("\u00a77What do you say to it?")), this.width / 2, 32, 0xFFFFFF);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
