package de.werwolf2303.tldwr.workshop;

import com.squareup.okhttp.ResponseBody;
import de.werwolf2303.tldwr.Events;
import de.werwolf2303.tldwr.PublicValues;
import de.werwolf2303.tldwr.TLDWREvents;
import de.werwolf2303.tldwr.database.Database;
import de.werwolf2303.tldwr.database.InstalledMods;
import de.werwolf2303.tldwr.database.Installer;
import de.werwolf2303.tldwr.http.Http;
import de.werwolf2303.tldwr.utils.TextFiles;

import javax.swing.*;
import java.io.*;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class WorkshopAPI {
    public static final String DATABASE_URL = "https://tld.werwolf2303.de/";

    private static final Logger logger = PublicValues.newLogger(WorkshopAPI.class.getSimpleName());
    private static final Map<String, byte[]> imageCache = new ConcurrentHashMap<>();
    // Replaced as a whole, so readers never see a half loaded database
    private static volatile Database database = Database.empty();
    private static InstalledMods installed;

    public static class Mod {
        public String Id;
        public String Name;
        public String Version;
        public String Description;
        public String Date;
        public String PictureLink;
        public String FileName;
        public String Category;
        public String Changelog;
        public String Author;
        public String Path;
        public String Sha256;
        public long Size;
        public List<String> Installs;
        public List<String> Dependencies;
        public List<String> ModIds;
        /** A file the user added, never saved to mods.tldwr */
        public transient boolean Manual;
    }

    @FunctionalInterface
    public interface DownloadProgressRunnable {
        void run(double percentage);
    }

    public WorkshopAPI() {
        logger.info("Initializing Workshop API");
        try {
            installed = new InstalledMods(Paths.get(PublicValues.tldUserPath, "Mods"), () -> database.mods);
        } catch (IOException e) {
            throw PublicValues.exitApplication(-1, "Couldn't read the installed mods: " + e.getMessage());
        }
        reloadMods();
    }

    public static void reloadMods() {
        logger.info("Reloading mods");
        try (ResponseBody body = Http.get(DATABASE_URL + "index.json")) {
            database = Database.parse(body.string());
        } catch (IOException e) {
            PublicValues.logException("Failed to fetch mods", e);
            showMessage("Failed to fetch mods\n" + e.getMessage());
        }
    }

    public static InputStream getImageStream(String path) throws IOException {
        if (path == null || path.isEmpty()) throw new MalformedURLException("No image available");
        byte[] image = imageCache.get(path);
        if (image == null) {
            // Pictures are named by their checksum, so the copy on disk never gets outdated
            File cached = new File(new File(PublicValues.tldWorkshopPath, "cache"), path);
            if (cached.isFile()) {
                image = Files.readAllBytes(cached.toPath());
            } else {
                try (ResponseBody body = Http.get(DATABASE_URL + path)) {
                    image = body.bytes();
                }
                Files.createDirectories(cached.getParentFile().toPath());
                Path temp = Files.createTempFile(cached.getParentFile().toPath(), "picture", ".tmp");
                Files.write(temp, image);
                Files.move(temp, cached.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            imageCache.put(path, image);
        }
        return new ByteArrayInputStream(image);
    }

    public static ArrayList<Mod> getAllMods() {
        return new ArrayList<>(database.mods);
    }

    public static ArrayList<Mod> getAllModPacks() {
        return new ArrayList<>(database.modPacks);
    }

    public static ArrayList<Mod> getMods(int offset, int limit) {
        return page(database.mods, offset, limit);
    }

    public static ArrayList<Mod> getModsInCategory(int offset, int limit, String category) {
        return page(inCategory(category), offset, limit);
    }

    public static int getAmountOfModsInCategory(String category) {
        return inCategory(category).size();
    }

    private static List<Mod> inCategory(String category) {
        return database.mods.stream().filter(m -> m.Category.equals(category)).collect(Collectors.toList());
    }

    private static ArrayList<Mod> page(List<Mod> mods, int offset, int limit) {
        if (offset < 0 || limit < 1 || offset >= mods.size()) return new ArrayList<>();
        return new ArrayList<>(mods.subList(offset, Math.min(offset + limit, mods.size())));
    }

    public static ArrayList<Mod> getInstalledMods() {
        return new ArrayList<>(installed.all());
    }

    public static ArrayList<Mod> getInstalledMods(int offset, int limit) {
        return page(installed.all(), offset, limit);
    }

    public static boolean isInstalled(Mod mod) {
        return installed.contains(mod);
    }

    /** @return The latest versions of all installed mods that are outdated */
    public static ArrayList<Mod> checkForModUpdates() {
        ArrayList<Mod> updates = new ArrayList<>();
        for (Mod mod : database.mods) {
            if (installed.isOutdated(mod)) updates.add(mod);
        }
        logger.info("Mods with updates: " + updates.size());
        return updates;
    }

    public static void removeModFromMyMods(Mod mod) throws IOException {
        installed.remove(mod);
    }

    /** Installs a mod and everything it needs */
    private static synchronized void install(Mod mod, Path folder, DownloadProgressRunnable progress,
                                             boolean addToMyMods, Set<String> done) throws IOException {
        if (!done.add(mod.Id)) return;
        for (String id : mod.Dependencies) {
            Mod dependency = database.byId(id);
            if (dependency == null) throw new IOException(mod.Name + " needs a mod that is missing: " + id);
            install(dependency, folder, p -> {}, addToMyMods, done);
        }

        new Installer(path -> Http.getFile(DATABASE_URL + path).byteStream()).install(mod, folder, progress);
        if (addToMyMods) installed.add(mod);
        logger.info("Installed " + mod.Name + " into " + folder);
    }

    private static void installAsMyMod(Mod mod, DownloadProgressRunnable progress, Runnable onFailure) {
        try {
            install(mod, Paths.get(PublicValues.tldUserPath, "Mods"), progress, true, new HashSet<>());
            SwingUtilities.invokeLater(() -> Events.triggerEvent(TLDWREvents.DOWNLOAD_FINISHED.getName()));
        } catch (IOException e) {
            PublicValues.logException("Failed to download mod: " + mod.Name, e);
            SwingUtilities.invokeLater(onFailure);
            showMessage("Failed to download mod: " + mod.Name + "\n" + e.getMessage());
        }
    }

    public static void download(Mod mod, DownloadProgressRunnable progress) {
        download(mod, progress, () -> {});
    }

    public static void download(Mod mod, DownloadProgressRunnable progress, Runnable onFailure) {
        new Thread(() -> installAsMyMod(mod, progress, onFailure), "Mod download").start();
    }

    /** Has to be called from a background thread */
    public static void executeUpdate(Mod mod, JProgressBar progress) {
        SwingUtilities.invokeLater(() -> progress.setMaximum(100));
        installAsMyMod(mod, p -> SwingUtilities.invokeLater(() -> progress.setValue((int) p)), () -> {});
    }

    /** Writes the modpack as a list of file names into the Modpacks folder */
    public static Path saveModPack(Mod pack) throws IOException {
        StringBuilder list = new StringBuilder();
        for (String id : pack.ModIds) {
            Mod mod = database.byId(id);
            if (mod != null) list.append(mod.FileName).append('\n');
        }
        Path file = Paths.get(PublicValues.tldUserPath, "Modpacks", pack.FileName);
        Files.createDirectories(file.getParent());
        TextFiles.write(file, list.toString());
        return file;
    }

    private static Mod findByFileName(String name) {
        for (Mod mod : database.mods) {
            for (String file : mod.Installs) {
                if (file.equalsIgnoreCase(name)) return mod;
            }
        }
        return null;
    }

    public static void runWithModPack(String txtPath, DownloadProgressRunnable callback) {
        new Thread(() -> {
            try {
                Path modPack = Paths.get(PublicValues.tldUserPath, "Modpack");
                // Only replaces the current modpack once every mod was downloaded
                Path staging = Paths.get(PublicValues.tldUserPath, "Modpack.new");
                Installer.delete(staging);
                Files.createDirectories(staging);

                Set<String> done = new HashSet<>();
                int unavailable = 0;
                for (String line : TextFiles.read(Paths.get(txtPath)).split("\\R")) {
                    String name = line.trim();
                    if (name.isEmpty()) continue;
                    Mod mod = findByFileName(name);
                    if (mod == null) unavailable++;
                    else install(mod, staging, callback, false, done);
                }

                Installer.delete(modPack);
                Files.move(staging, modPack);

                SwingUtilities.invokeLater(() -> Events.triggerEvent(TLDWREvents.DOWNLOAD_FINISHED.getName()));
                showMessage("Modpack download finished. Not available mods: " + unavailable);

                Path temp = Paths.get(PublicValues.tldUserPath, "Mods", "temp");
                Files.createDirectories(temp);
                new File(temp.toFile(), "mp.dat").createNewFile();

                startGame();
            } catch (IOException e) {
                PublicValues.logException("Failed to start game with modpack", e);
                showMessage("Failed to start tld with modpack: " + e.getMessage());
            }
        }, "Modpack download").start();
    }

    private static void startGame() throws IOException {
        String url = "steam://rungameid/1017180";
        switch (PublicValues.osType) {
            case Linux:
                Runtime.getRuntime().exec(linuxLaunchCommand(url));
                break;
            case Windows:
                Runtime.getRuntime().exec(new String[]{new File(PublicValues.steamPath, "steam.exe").getAbsolutePath(), url});
                break;
            default:
                showMessage("Automatic launch isn't supported on this OS. Please start the game manually");
        }
    }

    // Flatpak and Snap installs have to be started through their sandbox
    private static String[] linuxLaunchCommand(String url) {
        if (PublicValues.steamPath.contains("/.var/app/com.valvesoftware.Steam/")) {
            return new String[]{"flatpak", "run", "com.valvesoftware.Steam", url};
        }
        if (PublicValues.steamPath.contains("/snap/steam/")) {
            return new String[]{"snap", "run", "steam", url};
        }
        return new String[]{new File(PublicValues.steamPath, "steam.sh").getAbsolutePath(), url};
    }

    private static void showMessage(String message) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, message));
    }
}
