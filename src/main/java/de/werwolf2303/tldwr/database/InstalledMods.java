package de.werwolf2303.tldwr.database;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import de.werwolf2303.tldwr.utils.TextFiles;
import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The installed mods: those listed in Mods/mods.tldwr and DLLs the user put into the folder
 */
public class InstalledMods {
    private static class Store {
        List<Mod> Mods = new ArrayList<>();
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private final Path modsFolder;
    private final List<Mod> mods = new ArrayList<>();

    private final Supplier<List<Mod>> known;
    // Keyed by path, size and modification time, so unchanged files are only hashed once
    private final Map<String, String> hashes = new HashMap<>();

    public InstalledMods(Path modsFolder) throws IOException {
        this(modsFolder, Collections::emptyList);
    }

    /** @param known The mods of the database, used to recognize manually added files */
    public InstalledMods(Path modsFolder, Supplier<List<Mod>> known) throws IOException {
        this.known = known;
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
        List<Mod> all = new ArrayList<>(mods);
        all.addAll(manual());
        return all;
    }

    /** DLLs in the mods folder that the workshop didn't install */
    private List<Mod> manual() {
        Set<String> tracked = new HashSet<>();
        for (Mod mod : mods) {
            for (String file : filesOf(mod)) tracked.add(file.toLowerCase(Locale.ROOT));
        }

        List<Path> files;
        try (Stream<Path> list = Files.list(modsFolder)) {
            files = list.filter(Files::isRegularFile).filter(path -> {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                return name.endsWith(".dll") && !tracked.contains(name);
            }).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            return Collections.emptyList();
        }

        List<Mod> manual = new ArrayList<>();
        for (Path file : files) {
            String name = file.getFileName().toString();
            Mod mod = recognize(file, manual);
            if (mod == null) {
                mod = new Mod();
                mod.Name = name;
                mod.Version = mod.Author = mod.Date = mod.Changelog = mod.Category = "";
                mod.Description = "Added manually";
            }
            mod.FileName = name;
            mod.Installs = Collections.singletonList(name);
            mod.Manual = true;
            manual.add(mod);
        }
        return manual;
    }

    /** @return A copy of the database entry with exactly this content, or null */
    private Mod recognize(Path file, List<Mod> alreadyFound) {
        String hash = hash(file);
        if (hash == null) return null;
        for (Mod mod : known.get()) {
            if (!hash.equals(mod.Sha256) || mod.Path == null || !mod.Path.endsWith(".dll")) continue;
            if (mods.stream().anyMatch(m -> same(m, mod)) || alreadyFound.stream().anyMatch(m -> same(m, mod))) continue;
            return gson.fromJson(gson.toJson(mod), Mod.class);
        }
        return null;
    }

    private String hash(Path file) {
        try {
            String key = file + "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis();
            String hash = hashes.get(key);
            if (hash == null) {
                StringBuilder hex = new StringBuilder();
                for (byte b : MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))) {
                    hex.append(String.format("%02x", b & 0xff));
                }
                hashes.put(key, hash = hex.toString());
            }
            return hash;
        } catch (IOException | NoSuchAlgorithmException e) {
            return null;
        }
    }

    /** Entries written by older versions have no id, they are matched by name */
    private static boolean same(Mod a, Mod b) {
        if (a.Id != null && b.Id != null) return a.Id.equals(b.Id);
        return a.Name.equals(b.Name);
    }

    public synchronized boolean contains(Mod mod) {
        return all().stream().anyMatch(m -> same(m, mod));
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
        for (Mod old : new ArrayList<>(mods)) {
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
        if (mod.Manual) {
            Path file = modsFolder.resolve(mod.FileName);
            if (modsFolder.equals(file.getParent())) Files.deleteIfExists(file);
            return;
        }
        for (Mod installed : new ArrayList<>(mods)) {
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
