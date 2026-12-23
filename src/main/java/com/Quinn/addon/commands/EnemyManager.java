package com.Quinn.addon.commands;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime enemy list shared by commands and targeting modules. */
public final class EnemyManager {
    private static final Set<String> ENEMIES = ConcurrentHashMap.newKeySet();

    private EnemyManager() {}

    public static boolean add(String username) {
        if (username == null || username.isBlank()) return false;
        return ENEMIES.add(normalize(username));
    }

    public static boolean remove(String username) {
        if (username == null || username.isBlank()) return false;
        return ENEMIES.remove(normalize(username));
    }

    public static boolean isEnemy(String username) {
        return username != null && ENEMIES.contains(normalize(username));
    }

    public static Set<String> getEnemies() {
        return Collections.unmodifiableSet(ENEMIES);
    }

    private static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
