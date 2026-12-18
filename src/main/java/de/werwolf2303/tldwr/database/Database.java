package de.werwolf2303.tldwr.database;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;

import java.io.IOException;
import java.util.*;

/**
 * Parses the index.json of the mod database
 */
public class Database {
    public static final int SCHEMA_VERSION = 1;

    private static class Index {
        int schemaVersion;
        List<Entry> mods;
        List<Entry> modpacks;
    }

    private static class Entry {
        String id, name, author, description, picture, category;
        boolean hidden;
        List<Version> versions;
    }

    private static class Version {
        String version, released, changelog;
        FileInfo file;
        List<String> installs, dependencies, mods;
    }

    private static class FileInfo {
        String path, sha256;
        long size;
    }

    /** Mods shown in the workshop */
    public final List<Mod> mods;
    public final List<Mod> modPacks;
    private final Map<String, Mod> byId = new HashMap<>();

    private Database(List<Mod> mods, List<Mod> modPacks, List<Mod> hidden) {
        for (Mod mod : mods) byId.put(mod.Id, mod);
        for (Mod mod : hidden) byId.put(mod.Id, mod);
        this.mods = Collections.unmodifiableList(mods);
        this.modPacks = Collections.unmodifiableList(modPacks);
    }

    public static Database empty() {
        return new Database(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    /** Also finds libraries that aren't shown in the workshop */
    public Mod byId(String id) {
        return byId.get(id);
    }

    public static Database parse(String json) throws IOException {
        Index index;
        try {
            index = new Gson().fromJson(json, Index.class);
        } catch (JsonParseException e) {
            throw new IOException("The mod database is damaged", e);
        }
        if (index == null || index.mods == null || index.modpacks == null) {
            throw new IOException("The mod database is damaged");
        }
        if (index.schemaVersion != SCHEMA_VERSION) {
            throw new IOException("The mod database has a newer format. Please update TLDWorkshopRework");
        }

        List<Mod> mods = new ArrayList<>();
        List<Mod> hidden = new ArrayList<>();
        for (Entry entry : index.mods) {
            Mod mod = toMod(entry);
            if (mod != null) (entry.hidden ? hidden : mods).add(mod);
        }
        List<Mod> packs = new ArrayList<>();
        for (Entry entry : index.modpacks) {
            Mod pack = toMod(entry);
            if (pack != null) packs.add(pack);
        }
        return new Database(mods, packs, hidden);
    }

    // Broken entries are left out instead of breaking the whole workshop
    private static Mod toMod(Entry entry) {
        if (entry == null || isEmpty(entry.id) || isEmpty(entry.name)
                || entry.versions == null || entry.versions.isEmpty()) return null;
        Version latest = entry.versions.get(0);
        if (latest == null || latest.file == null || latest.file.path == null || latest.file.sha256 == null
                || !latest.file.sha256.matches("[0-9a-f]{64}") || !isSafePath(latest.file.path)) return null;
        List<String> installs = orEmpty(latest.installs);
        if (!installs.stream().allMatch(Database::isSafePath)) return null;

        Mod mod = new Mod();
        mod.Id = entry.id;
        mod.Name = entry.name;
        mod.Author = orEmpty(entry.author);
        mod.Description = orEmpty(entry.description);
        mod.Category = categoryName(entry.category);
        mod.PictureLink = entry.picture != null && isSafePath(entry.picture) ? entry.picture : "";
        mod.Version = orEmpty(latest.version);
        mod.Date = displayDate(latest.released);
        mod.Changelog = orEmpty(latest.changelog);
        mod.Path = latest.file.path;
        mod.Sha256 = latest.file.sha256;
        mod.Size = latest.file.size;
        mod.Installs = new ArrayList<>(installs);
        mod.Dependencies = new ArrayList<>(orEmpty(latest.dependencies));
        mod.ModIds = new ArrayList<>(orEmpty(latest.mods));
        mod.FileName = mainFile(installs, entry.id + ".txt");
        return mod;
    }

    /** The file a mod is referred to by, e.g. in modpack lists */
    static String mainFile(List<String> installs, String fallback) {
        for (String file : installs) {
            if (file.toLowerCase(Locale.ROOT).endsWith(".dll")) return file;
        }
        return installs.isEmpty() ? fallback : installs.get(0);
    }

    /** Relative path that can't leave the folder it is resolved against */
    static boolean isSafePath(String path) {
        if (isEmpty(path) || path.startsWith("/") || path.contains("\\") || path.contains(":")) return false;
        for (String part : path.split("/")) {
            if (part.equals("..")) return false;
        }
        return true;
    }

    static String categoryName(String slug) {
        if (isEmpty(slug)) return "Other";
        if (slug.equals("qol") || slug.equals("npc") || slug.equals("gui")) return slug.toUpperCase(Locale.ROOT);
        StringBuilder name = new StringBuilder();
        for (String word : slug.split("-")) {
            if (word.isEmpty()) continue;
            if (name.length() > 0) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    /** yyyy-mm-dd to dd/mm/yyyy */
    static String displayDate(String iso) {
        if (iso == null || !iso.matches("\\d{4}-\\d{2}-\\d{2}")) return "";
        return iso.substring(8) + "/" + iso.substring(5, 7) + "/" + iso.substring(0, 4);
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static List<String> orEmpty(List<String> list) {
        return list == null ? Collections.emptyList() : list;
    }
}
