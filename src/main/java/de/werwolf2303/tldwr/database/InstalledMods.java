package de.werwolf2303.tldwr.database;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import de.werwolf2303.tldwr.utils.TextFiles;
import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/**
 * The list of installed mods (Mods/mods.tldwr)
 */
public class InstalledMods {
    private static class Store {
        List<Mod> Mods = new ArrayList<>();
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private final Path modsFolder;
    private final List<Mod> mods = new ArrayList<>();

    public InstalledMods(Path modsFolder) throws IOException {
        this.modsFolder = modsFolder;
        this.file = modsFolder.resolve("mods.tldwr");
        load();
        if (!Files.exists(file)) save();
    }

    private void load() throws IOException {
        if (!Files.exists(file)) return;
        try {
            Store store = gson.fromJson(TextFiles.read(file), Store.class);
            if (store == null || store.Mods == null) return;
            for (Mod mod : store.Mods) {
                if (mod != null && mod.Name != null) mods.add(mod);
            }
        } catch (JsonParseException e) {
            // Keep the damaged file for inspection and start with an empty list
            Files.move(file, file.resolveSibling("mods.tldwr.damaged"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized List<Mod> all() {
        return new ArrayList<>(mods);
    }

    /** Entries written by older versions have no id, they are matched by name */
    private static boolean same(Mod a, Mod b) {
        if (a.Id != null && b.Id != null) return a.Id.equals(b.Id);
        return a.Name.equals(b.Name);
    }

    public synchronized boolean contains(Mod mod) {
        return mods.stream().anyMatch(m -> same(m, mod));
    }

    public synchronized boolean isOutdated(Mod latest) {
        for (Mod mod : mods) {
            if (!same(mod, latest)) continue;
            if (mod.Sha256 != null) return !mod.Sha256.equals(latest.Sha256);
            return !Objects.equals(mod.Version, latest.Version);
        }
        return false;
    }

    public synchronized void add(Mod mod) throws IOException {
        for (Mod old : all()) {
            if (same(old, mod)) {
                // An update may no longer ship all files of the old version
                mods.remove(old);
                deleteFiles(old, mod.Installs);
            }
        }
        mods.add(mod);
        save();
    }

    public synchronized void remove(Mod mod) throws IOException {
        for (Mod installed : all()) {
            if (same(installed, mod)) {
                mods.remove(installed);
                deleteFiles(installed, Collections.emptyList());
            }
        }
        save();
    }

    // Files shared with other installed mods stay
    private void deleteFiles(Mod mod, List<String> keep) throws IOException {
        Set<String> used = new HashSet<>(keep);
        for (Mod other : mods) used.addAll(filesOf(other));
        for (String name : filesOf(mod)) {
            if (!used.contains(name) && Database.isSafePath(name)) Files.deleteIfExists(modsFolder.resolve(name));
        }
    }

    private static List<String> filesOf(Mod mod) {
        if (mod.Installs != null) return mod.Installs;
        return mod.FileName == null ? Collections.emptyList() : Collections.singletonList(mod.FileName);
    }

    private void save() throws IOException {
        Store store = new Store();
        store.Mods = mods;
        Path temp = file.resolveSibling("mods.tldwr.tmp");
        Files.createDirectories(modsFolder);
        TextFiles.write(temp, gson.toJson(store));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
