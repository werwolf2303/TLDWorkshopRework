package de.werwolf2303.tldwr.workshop;

import de.werwolf2303.tldwr.utils.TextFiles;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.squareup.okhttp.OkHttpClient;
import com.squareup.okhttp.Request;
import de.werwolf2303.tldwr.Events;
import de.werwolf2303.tldwr.PublicValues;
import de.werwolf2303.tldwr.TLDWREvents;
import net.lingala.zip4j.ZipFile;
import org.apache.commons.io.IOUtils;

import javax.swing.*;
import java.io.*;
import java.net.ConnectException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.channels.ConnectionPendingException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.logging.Logger;

public class WorkshopAPI {
    private static final Gson gson = new Gson();
    private static final String repositoryUrl = "https://kolbenlp.gitlab.io/WorkshopTLDMods";
    private static final String modlist = "modlist_3.json";
    private static ArrayList<Mod> modsCache;
    private static ArrayList<Object[]> imageCache;
    private static File configPath;
    private static int getStreamRetries = 0;
    private static int customRetries = 0;
    private static final Logger logger = PublicValues.newLogger(WorkshopAPI.class.getSimpleName());
    private static final String modPackRepositoryUrl = "https://gitlab.com/KolbenLP/WorkshopTLDMods";
    private static final String modPackList = "/-/raw/WorkshopDatabase8.6/Modpacks/modlist_3.json";
    private static ArrayList<Mod> modPacksCache;

    public static class Mod {
        public String Name;
        public String Version;
        public String Description;
        public String Date;
        public String Link;
        public String PictureLink;
        public String FileName;
        public String Category;
        public String Changelog;
        public String Author;
    }

    @FunctionalInterface
    public interface DownloadProgressRunnable {
        void run(double percentage);
    }

    public WorkshopAPI() {
        logger.info("Initializing Workshop API");
        modsCache = new ArrayList<>();
        imageCache = new ArrayList<>();
        modPacksCache = new ArrayList<>();
        checkIfModConfigIsPresent();
        reloadMods();
    }

    public static InputStream getImageStream(String url) throws IOException {
        if (url.isEmpty()) throw new MalformedURLException("No image available");
        for (Object[] object : imageCache) {
            if (object[0].toString().equals(url)) return new ByteArrayInputStream((byte[]) object[1]);
        }
        byte[] imageBytes = IOUtils.toByteArray(makeGetStream(url));
        imageCache.add(new Object[]{url, imageBytes});
        return new ByteArrayInputStream(imageBytes);
    }

    private void checkIfModConfigIsPresent() {
        configPath = new File(PublicValues.tldUserPath, "Mods" + File.separator + "mods.tldwr");

        if (!configPath.exists()) {
            JsonObject root = new JsonObject();
            root.add("Mods", new JsonArray());
            try {
                configSave(root);
            } catch (IOException e) {
                PublicValues.logException("Failed writing mod store", e);
                JOptionPane.showMessageDialog(null, "Failed to write to mod store");
            }
            logger.info("Wrote new config: " + configPath);
        } else {
            logger.info("Mod config exists");
        }
    }

    public static ArrayList<Mod> checkForModUpdates() throws IOException {
        ArrayList<Mod> modsWithUpdates = new ArrayList<>();
        for (Mod mod : getInstalledMods()) {
            int index = searchForInstalledMod(mod.Name);
            if (index != -1 && !mod.Version.equals(getAllMods().get(index).Version)) {
                modsWithUpdates.add(mod);
            }
        }
        logger.info("Mods with updates: " + modsWithUpdates.size());
        return modsWithUpdates;
    }

    public static void executeUpdate(Mod mod, JProgressBar progress) {
        File tmpdir = new File(System.getProperty("java.io.tmpdir"));
        boolean isZip = mod.Link.toLowerCase().endsWith(".zip");
        // Download into a name distinct from mod.FileName: for zip mods, mod.FileName is the
        // name of the FILE INSIDE the archive (e.g. "SimpleUIGaugeMod.dll"), not the archive
        // itself, so writing/deleting the temp download under mod.FileName can collide with -
        // and delete or overwrite - the file the archive just extracted.
        File tempDownload = new File(tmpdir, "download_" + mod.FileName + (isZip ? ".zip" : ""));
        try (BufferedInputStream in = new BufferedInputStream(new URL(mod.Link).openStream());
             FileOutputStream fileOutputStream = new FileOutputStream(tempDownload)) {
            URL url = new URL(mod.Link);
            URLConnection con = url.openConnection();
            progress.setMaximum(con.getContentLength());
            byte[] dataBuffer = new byte[1024];
            int bytesRead;
            double sumCount = 0.0;
            while ((bytesRead = in.read(dataBuffer, 0, 1024)) != -1) {
                fileOutputStream.write(dataBuffer, 0, bytesRead);
                sumCount += bytesRead;
                progress.setValue((int) sumCount);
            }
            fileOutputStream.close();
            addModToMyMods(mod);
            if (isZip) {
                try (ZipFile zipFile = new ZipFile(tempDownload)) {
                    zipFile.extractAll(new File(PublicValues.tldUserPath, "Mods").getAbsolutePath());
                }
            } else {
                copyFile(tempDownload,
                        new File(PublicValues.tldUserPath + File.separator + "Mods", mod.FileName));
            }
            tempDownload.delete();
            Events.triggerEvent(TLDWREvents.DOWNLOAD_FINISHED.getName());
        } catch (IOException e) {
            PublicValues.logException("Failed to download mod", e);
            JOptionPane.showMessageDialog(null, "Failed to download mod: " + mod.Name + "\n" + e);
        }
    }

    private static int searchForInstalledMod(String name) throws IOException {
        ArrayList<Mod> allMods = getAllMods();
        for (Mod mod : allMods) {
            if (mod.Name.equals(name)) return allMods.indexOf(mod);
        }
        return -1;
    }

    private static void configSave(JsonObject root) throws IOException {
        TextFiles.write(configPath.toPath(), gson.toJson(root));
    }

    private static JsonObject configLoad() throws IOException {
        String content = TextFiles.read(configPath.toPath());
        return JsonParser.parseString(content).getAsJsonObject();
    }

    public static void removeModFromMyMods(Mod mod) throws IOException {
        JsonObject root = configLoad();
        JsonArray mods = root.getAsJsonArray("Mods");

        for (int i = 0; i < mods.size(); i++) {
            JsonObject modEntry = mods.get(i).getAsJsonObject();
            if (mod.Name.equals(modEntry.get("Name").getAsString())) {
                if (!new File(PublicValues.tldUserPath + File.separator + "Mods",
                        modEntry.get("FileName").getAsString()).delete()) {
                    JOptionPane.showMessageDialog(null, "Failed to delete mod");
                }
                mods.remove(i);
                break;
            }
        }

        configSave(root);
    }

    private static void addModToMyMods(Mod mod) throws IOException {
        JsonObject root = configLoad();
        JsonArray mods = root.getAsJsonArray("Mods");
        JsonObject newMod = gson.toJsonTree(mod).getAsJsonObject();

        for (int i = 0; i < mods.size(); i++) {
            JsonObject modEntry = mods.get(i).getAsJsonObject();
            if (modEntry.get("Name").getAsString().equals(mod.Name)) {
                mods.remove(i);
                mods.add(newMod);
                configSave(root);
                return;
            }
        }

        mods.add(newMod);
        configSave(root);
    }

    private static InputStream makeGetStream(String url) throws IOException {
        if (getStreamRetries > 4) throw new ConnectionPendingException();

        OkHttpClient client = PublicValues.client;
        client.setRetryOnConnectionFailure(true);
        Request request = new Request.Builder().url(url).build();

        try {
            InputStream stream = client.newCall(request).execute().body().byteStream();
            getStreamRetries = 0;
            return stream;
        } catch (ConnectException e) {
            getStreamRetries++;
            return makeGetStream(url);
        }
    }

    public static ArrayList<Mod> getAllMods() {
        return modsCache;
    }

    private static void copyFile(File file, File to) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file.toPath()));
             OutputStream out = new BufferedOutputStream(Files.newOutputStream(to.toPath()))) {
            byte[] buffer = new byte[1024];
            int lengthRead;
            while ((lengthRead = in.read(buffer)) > 0) {
                out.write(buffer, 0, lengthRead);
                out.flush();
            }
        }
    }

    public static void download(Mod mod, DownloadProgressRunnable runnable) {
        download(mod, runnable, PublicValues.tldUserPath + File.separator + "Mods", true);
    }

    public static void download(Mod mod, DownloadProgressRunnable runnable, String downloadPath, boolean addToMyMods) {
        new Thread(() -> {
            try {
                downloadSingleThreaded(mod, runnable, downloadPath, addToMyMods);
            } catch (IOException e) {
                logger.warning("Download failed for " + mod.Name + ": " + e.getMessage());
            }
        }).start();
    }

    public static void downloadSingleThreaded(Mod mod, DownloadProgressRunnable runnable, String downloadPath, boolean addToMyMods) throws IOException {
        File tmpdir = new File(System.getProperty("java.io.tmpdir"));
        boolean isZip = mod.Link.toLowerCase().endsWith(".zip");
        // Download into a name distinct from mod.FileName: for zip mods, mod.FileName is the
        // name of the FILE INSIDE the archive (e.g. "SimpleUIGaugeMod.dll"), not the archive
        // itself, so writing/deleting the temp download under mod.FileName can collide with -
        // and delete - the file the archive just extracted into downloadPath.
        File tempDownload = new File(tmpdir, "download_" + mod.FileName + (isZip ? ".zip" : ""));
        try (BufferedInputStream in = new BufferedInputStream(new URL(mod.Link).openStream());
             FileOutputStream fileOutputStream = new FileOutputStream(tempDownload)) {
            URL url = new URL(mod.Link);
            URLConnection con = url.openConnection();
            int size = con.getContentLength();
            byte[] dataBuffer = new byte[1024];
            int bytesRead;
            double sumCount = 0.0;
            while ((bytesRead = in.read(dataBuffer, 0, 1024)) != -1) {
                fileOutputStream.write(dataBuffer, 0, bytesRead);
                sumCount += bytesRead;
                runnable.run(sumCount / size * 100.0);
            }
            fileOutputStream.close();
            if (addToMyMods) addModToMyMods(mod);
            if (isZip) {
                try (ZipFile zipFile = new ZipFile(tempDownload)) {
                    zipFile.extractAll(downloadPath);
                }
                logger.info("Unzipped " + mod.FileName + " to " + downloadPath);
            } else {
                logger.info("Copying " + mod.FileName + " to " + new File(downloadPath, mod.FileName).getAbsolutePath());
                copyFile(tempDownload, new File(downloadPath, mod.FileName));
            }
            tempDownload.delete();
            if (addToMyMods) Events.triggerEvent(TLDWREvents.DOWNLOAD_FINISHED.getName());
        } catch (IOException e) {
            PublicValues.logException("Failed to download mod: " + mod.Name, e);
            JOptionPane.showMessageDialog(null, "Failed to download mod: " + mod.Name + "\n" + e);
            throw e;
        }
    }

    public static ArrayList<Mod> getInstalledMods() throws IOException {
        ArrayList<Mod> mods = new ArrayList<>();
        JsonArray modsArray = configLoad().getAsJsonArray("Mods");
        for (int i = 0; i < modsArray.size(); i++) {
            mods.add(gson.fromJson(modsArray.get(i), Mod.class));
        }
        logger.info("Getting installed mods");
        return mods;
    }

    public static void reloadMods() throws ConnectionPendingException {
        if (customRetries > 4) throw new ConnectionPendingException();

        logger.info("Reloading mods");
        modsCache.clear();
        modPacksCache.clear();

        OkHttpClient client = PublicValues.client;
        client.setRetryOnConnectionFailure(true);

        try {
            Request request = new Request.Builder()
                    .url(repositoryUrl + "/" + modlist)
                    .build();

            JsonArray modArray = JsonParser.parseString(
                    client.newCall(request).execute().body().string()
            ).getAsJsonObject().getAsJsonArray("Mods");

            for (int i = 0; i < modArray.size(); i++) {
                modsCache.add(gson.fromJson(modArray.get(i), Mod.class));
            }

            request = request.newBuilder().url(modPackRepositoryUrl + modPackList).build();

            JsonArray packArray = JsonParser.parseString(
                    client.newCall(request).execute().body().string()
            ).getAsJsonObject().getAsJsonArray("Mods");

            for (int i = 0; i < packArray.size(); i++) {
                modPacksCache.add(gson.fromJson(packArray.get(i), Mod.class));
            }

            customRetries = 0;
        } catch (ConnectException e) {
            logger.warning("Connect exception while reloading mods. Retrying...");
            customRetries++;
            reloadMods();
        } catch (IOException e) {
            PublicValues.logException("Failed to fetch mods", e);
            JOptionPane.showMessageDialog(null, "Failed to fetch mods");
        }
    }

    public static int getAmountOfModsInCategory(String categoryName) {
        return (int) getAllMods().stream().filter(m -> m.Category.equals(categoryName)).count();
    }

    public static ArrayList<Mod> getModsInCategory(int offset, int limit, String categoryName) {
        ArrayList<Mod> filtered = new ArrayList<>();
        for (Mod mod : getAllMods()) {
            if (mod.Category.equals(categoryName)) filtered.add(mod);
        }
        if (filtered.isEmpty() || offset < 0 || limit < 1 || offset >= filtered.size()) return new ArrayList<>();
        return new ArrayList<>(filtered.subList(offset, Math.min(offset + limit, filtered.size())));
    }

    public static ArrayList<Mod> getInstalledMods(int offset, int limit) throws IOException {
        ArrayList<Mod> installedMods = getInstalledMods();
        if (installedMods.isEmpty() || offset < 0 || limit < 1 || offset >= installedMods.size()) return new ArrayList<>();
        return new ArrayList<>(installedMods.subList(offset, Math.min(offset + limit, installedMods.size())));
    }

    public static ArrayList<Mod> getMods(int offset, int limit) {
        if (modsCache.isEmpty() || offset < 0 || limit < 1 || offset >= modsCache.size()) return new ArrayList<>();
        return new ArrayList<>(modsCache.subList(offset, Math.min(offset + limit, modsCache.size())));
    }

    public static ArrayList<Mod> getAllModPacks() {
        return modPacksCache;
    }

    public static void deleteModPackFolder(File path) {
        File[] files = path.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) deleteModPackFolder(file);
            else file.delete();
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

    public static void runWithModPack(String txtPath, DownloadProgressRunnable callback) {
        new Thread(() -> {
            try {
                if (new File(PublicValues.tldUserPath, "Modpack").exists()) {
                    deleteModPackFolder(new File(PublicValues.tldUserPath, "Modpack"));
                }
                new File(PublicValues.tldUserPath, "Modpack").mkdir();

                String[] mods = TextFiles.read(Paths.get(txtPath)).split("\\R");

                int unavailableMods = 0;
                for (String mod : mods) {
                    if (mod.isEmpty()) continue;
                    boolean found = false;
                    for (Mod listedMod : getAllMods()) {
                        if (listedMod.FileName.equals(mod)) {
                            downloadSingleThreaded(listedMod, callback,
                                    new File(PublicValues.tldUserPath, "Modpack").getAbsolutePath(), false);
                            found = true;
                            break;
                        }
                    }
                    if (!found) unavailableMods++;
                }

                Events.triggerEvent(TLDWREvents.DOWNLOAD_FINISHED.getName());
                JOptionPane.showMessageDialog(null, "Modpack download finished. Not available mods: " + unavailableMods);

                new File(PublicValues.tldUserPath + File.separator + "Mods" + File.separator + "temp").mkdir();
                new File(PublicValues.tldUserPath + File.separator + "Mods" + File.separator + "temp" + File.separator + "mp.dat").createNewFile();

                switch (PublicValues.osType) {
                    case Linux:
                        Runtime.getRuntime().exec(linuxLaunchCommand("steam://rungameid/1017180"));
                        break;
                    case Windows:
                        Runtime.getRuntime().exec(new String[]{
                                new File(PublicValues.steamPath, "steam.exe").getAbsolutePath(),
                                "steam://rungameid/1017180"
                        });
                        break;
                    default:
                        JOptionPane.showMessageDialog(null, "Automatic launch isn't supported on this OS. Please start the game manually");
                }
            } catch (IOException e) {
                PublicValues.logException("Failed to start game with modpack", e);
                JOptionPane.showMessageDialog(null, "Failed to start tld with modpack: " + e.getMessage());
            }
        }, "Modpack download").start();
    }
}