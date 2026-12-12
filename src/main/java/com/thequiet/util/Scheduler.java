package com.thequiet.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Runs small jobs a few ticks later on the server thread. */
public final class Scheduler {
    private static final List<Object[]> JOBS = new ArrayList<>();

    private Scheduler() {}

    public static void later(int ticks, Runnable job) {
        JOBS.add(new Object[]{ticks, job});
    }

    public static void tick() {
        List<Runnable> ready = new ArrayList<>();
        Iterator<Object[]> it = JOBS.iterator();
        while (it.hasNext()) {
            Object[] job = it.next();
            int left = (Integer) job[0] - 1;
            if (left <= 0) {
                ready.add((Runnable) job[1]);
                it.remove();
            } else {
                job[0] = left;
            }
        }
        for (Runnable r : ready) {
            r.run();
        }
    }
}
