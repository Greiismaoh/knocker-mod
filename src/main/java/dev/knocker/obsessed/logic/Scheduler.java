package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Tiny server-tick scheduler (replacement for system.runTimeout). */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class Scheduler {
    private static final class Task {
        final long at;
        final Runnable run;

        Task(long at, Runnable run) {
            this.at = at;
            this.run = run;
        }
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static long now = 0;

    private Scheduler() {}

    public static synchronized void later(int ticks, Runnable run) {
        TASKS.add(new Task(now + Math.max(1, ticks), run));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        List<Runnable> due = new ArrayList<>();
        synchronized (Scheduler.class) {
            now++;
            Iterator<Task> it = TASKS.iterator();
            while (it.hasNext()) {
                Task t = it.next();
                if (t.at <= now) {
                    due.add(t.run);
                    it.remove();
                }
            }
        }
        for (Runnable r : due) {
            try {
                r.run();
            } catch (Exception ignored) {
                // a scheduled task must never crash the server tick
            }
        }
    }
}
