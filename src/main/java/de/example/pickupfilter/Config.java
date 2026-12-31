package de.example.pickupfilter;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Drei Profile, gespeichert pro Welt bzw. Server. */
final class Config {
    static final class Profile {
        final Set<String> items = ConcurrentHashMap.newKeySet();
        final Map<String, Integer> limits = new ConcurrentHashMap<>();
        volatile boolean whitelist;

        /** Format: PF1;b|w;id,id;id=64,id=16 */
        String export() {
            List<String> l = new ArrayList<>();
            limits.forEach((k, v) -> l.add(k + "=" + v));
            return "PF1;" + (whitelist ? "w" : "b") + ";" + String.join(",", items) + ";" + String.join(",", l);
        }

        boolean read(String text) {
            String[] p = text.trim().split(";", -1);
            if (p.length != 4 || !p[0].equals("PF1")) return false;
            items.clear();
            limits.clear();
            whitelist = p[1].equals("w");
            for (String s : p[2].split(",")) if (known(s)) items.add(s);
            for (String s : p[3].split(",")) {
                String[] kv = s.split("=");
                if (kv.length == 2 && known(kv[0]) && kv[1].matches("\\d{1,5}")) limits.put(kv[0], Integer.parseInt(kv[1]));
            }
            return true;
        }
    }

    static final String[] NAMES = {"mining", "farming", "combat"};
    private static final Profile[] PROFILES = {new Profile(), new Profile(), new Profile()};
    static volatile int active;
    static volatile boolean enabled = true;
    private static Path file;

    static Profile current() { return PROFILES[active]; }
    static String id(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

    private static boolean known(String s) {
        ResourceLocation key = ResourceLocation.tryParse(s);
        return key != null && !s.isEmpty() && BuiltInRegistries.ITEM.containsKey(key);
    }

    /** Wie viele davon man insgesamt haben darf. */
    static int cap(Item item) {
        if (!enabled) return Integer.MAX_VALUE;
        Profile p = current();
        Integer limit = p.limits.get(id(item));
        if (limit != null) return limit;
        return p.items.contains(id(item)) == p.whitelist ? Integer.MAX_VALUE : 0;
    }

    static void toggle(Item item) {
        if (!current().items.remove(id(item))) current().items.add(id(item));
    }

    static void cycleLimit(Item item) {
        int now = current().limits.getOrDefault(id(item), 0);
        int next = now == 0 ? 16 : now == 16 ? 64 : now == 64 ? 128 : now == 128 ? 256 : 0;
        if (next == 0) current().limits.remove(id(item));
        else current().limits.put(id(item), next);
    }

    static void loadForCurrentWorld() {
        Minecraft mc = Minecraft.getInstance();
        String scope = "default";
        if (mc.getSingleplayerServer() != null) {
            scope = "world-" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize().getFileName();
        } else if (mc.getCurrentServer() != null) {
            scope = "server-" + mc.getCurrentServer().ip;
        }
        Path dir = FMLPaths.CONFIGDIR.get().resolve("pickupfilter");
        file = dir.resolve(scope.replaceAll("[^\\p{L}\\p{N}._-]", "_") + ".txt");
        for (Profile p : PROFILES) p.read("PF1;b;;");
        active = 0;
        enabled = true;
        try {
            Files.createDirectories(dir);
            if (Files.exists(file)) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < 3 && i < lines.size(); i++) PROFILES[i].read(lines.get(i));
                if (lines.size() > 4) {
                    active = Math.floorMod(Integer.parseInt(lines.get(3)), 3);
                    enabled = Boolean.parseBoolean(lines.get(4));
                }
            } else {
                Path old = FMLPaths.CONFIGDIR.get().resolve("pickupfilter.txt");
                if (Files.exists(old)) {
                    for (String s : Files.readAllLines(old)) if (known(s)) PROFILES[0].items.add(s);
                }
            }
        } catch (IOException | NumberFormatException ex) {
            System.err.println("[pickupfilter] Load failed: " + ex);
        }
    }

    static void save() {
        if (file == null) return;
        try {
            Files.write(file, List.of(PROFILES[0].export(), PROFILES[1].export(), PROFILES[2].export(),
                    String.valueOf(active), String.valueOf(enabled)));
        } catch (IOException ex) {
            System.err.println("[pickupfilter] Save failed: " + ex);
        }
    }
}
