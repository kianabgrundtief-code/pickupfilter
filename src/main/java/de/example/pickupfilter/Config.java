package de.example.pickupfilter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class Config {
    static final Set<String> BLOCKED = ConcurrentHashMap.newKeySet();
    static volatile boolean enabled = true;
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("pickupfilter.txt");

    static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }
    static boolean has(Item item) { return BLOCKED.contains(id(item)); }
    static boolean blocks(Item item) { return enabled && has(item); }

    static void toggle(Item item) {
        if (!BLOCKED.remove(id(item))) BLOCKED.add(id(item));
    }

    static void load() {
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                if (line.equals("#off")) enabled = false;
                else if (!line.isBlank()) BLOCKED.add(line.trim());
            }
        } catch (IOException ex) {
            System.err.println("[pickupfilter] Laden fehlgeschlagen: " + ex);
        }
    }

    static void save() {
        List<String> lines = new ArrayList<>(BLOCKED);
        if (!enabled) lines.add("#off");
        try {
            Files.write(FILE, lines);
        } catch (IOException ex) {
            System.err.println("[pickupfilter] Speichern fehlgeschlagen: " + ex);
        }
    }
}
