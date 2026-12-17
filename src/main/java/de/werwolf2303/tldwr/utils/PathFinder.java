package de.werwolf2303.tldwr.utils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.werwolf2303.tldwr.PublicValues;
import de.werwolf2303.tldwr.vdfParser.VDF;

import javax.swing.filechooser.FileSystemView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.logging.Logger;

public class PathFinder {
    public static Logger logger = PublicValues.newLogger(PathFinder.class.getSimpleName());

    public static String getHomeDirectory() {
        return System.getProperty("user.home");
    }

    /**
     * Returns the path of the operating system's configuration directory
     * e.g. AppData/Local under Windows, Library/Application Support under macOS, .config under Linux
     * @return {String | Null} Returns the appropriate OS config directory, or null if OS is not recognized.
     * @apiNote When null is returned, the user should be able to select the path manually
     */
    public static String getConfigDirectory() {
        switch (PublicValues.osType) {
            case Windows:
                return System.getenv().getOrDefault("LOCALAPPDATA", Paths.get(getHomeDirectory(), "AppData", "Local").toString());
            case MacOS:
                return Paths.get(getHomeDirectory(), "Library", "Application Support").toString();
            case Linux:
                return Paths.get(getHomeDirectory(), ".config").toString();
        }

        return null;
    }

    /**
     * Returns the path of the steam installation
     * @return {String | Null} Returns the appropriate steam directory, or null if OS is not recognized or macOS.
     * @apiNote When null is returned, the user should be able to select the path manually
     */
    public static String getSteamPath() {
        Map<OSDetect.OSType, ArrayList<String>> possibleSteamPaths = new HashMap<OSDetect.OSType, ArrayList<String>>() {{
            // Windows
            put(OSDetect.OSType.Windows, new ArrayList<String>() {{
                add(Paths.get("C:", "Program Files (x86)", "Steam").toString());
            }});

            // Linux
            put(OSDetect.OSType.Linux, new ArrayList<String>() {{
                //Default
                add(Paths.get(getHomeDirectory(), ".local", "share", "Steam").toString());

                // Debian/Ubuntu distro package
                add(Paths.get(getHomeDirectory(), ".steam", "debian-installation").toString());

                // Legacy
                add(Paths.get(getHomeDirectory(), ".steam", "steam").toString());
                add(Paths.get(getHomeDirectory(), ".steam", "root").toString());
                add(Paths.get(getHomeDirectory(), "Steam").toString());

                // Flatpak
                add(Paths.get(getHomeDirectory(), ".var", "app", "com.valvesoftware.Steam", ".local", "share", "Steam").toString());
                add(Paths.get(getHomeDirectory(), ".var", "app", "com.valvesoftware.Steam", ".steam", "steam").toString());

                // Snap
                add(Paths.get(getHomeDirectory(), "snap", "steam", "common", ".local", "share", "Steam").toString());
                add(Paths.get(getHomeDirectory(), "snap", "steam", "common", ".steam", "steam").toString());
            }});
        }};

        if (PublicValues.osType == OSDetect.OSType.MacOS || PublicValues.osType == OSDetect.OSType.Other) {
            return null;
        }

        logger.info("Finding steam path");

        // Used if no installation has the game, e.g. because it isn't installed yet
        String fallback = null;

        for (String steamPath : possibleSteamPaths.get(PublicValues.osType)) {
            File steam = new File(steamPath);

            logger.info("Checking: '" + steamPath + "'. Exists:" + steam.exists());
            if (steam.exists()) {
                if(Arrays.asList(Objects.requireNonNull(steam.list())).contains("steamapps")) {
                    if (findTLDInLibraries(steamPath) != null) return steamPath;
                    logger.info("The Long Drive isn't in a library of '" + steamPath + "'");
                    if (fallback == null) fallback = steamPath;
                } else logger.info("Steam path '" + steamPath + "' doesn't contain steamapps directory. Ignoring");
            }
        }

        return fallback;
    }

    /**
     * Returns the path of the tld data directory e.g. C:/Users/USER/Documents/TheLongDrive
     * Under Linux the tld directory has to be known, because the Proton prefix lives in the same library.
     * @return {String | Null} Returns the tld data directory, or null if it doesn't exist or the OS has no default.
     * @apiNote When null is returned, the user should be able to select the path manually
     */
    public static String getTLDUserPath() {
        switch (PublicValues.osType) {
            case Windows:
                // Follows a redirected Documents folder (e.g. OneDrive)
                File documents = FileSystemView.getFileSystemView().getDefaultDirectory();
                return existingDirectory(Paths.get(documents.getAbsolutePath(), "TheLongDrive"));
            case Linux:
                // <library>/steamapps/common/The Long Drive -> <library>/steamapps
                Path steamApps = Paths.get(PublicValues.tldPath).getParent().getParent();
                String userPath = existingDirectory(getProtonUserPath(steamApps));
                if (userPath != null) return userPath;
                return existingDirectory(getProtonUserPath(Paths.get(PublicValues.steamPath, "steamapps")));
        }

        return null;
    }

    private static Path getProtonUserPath(Path steamApps) {
        return steamApps.resolve(Paths.get("compatdata", "1017180", "pfx", "drive_c", "users", "steamuser", "Documents", "TheLongDrive"));
    }

    private static String existingDirectory(Path path) {
        return Files.isDirectory(path) ? path.toString() : null;
    }

    /**
     * Returns the path of the tld directory e.g. C:/Program Files (x86)/Steam/steamapps/common/The Long Drive
     * @return {String | Null} Returns the appropriate tld directory, or null if OS is not recognized.
     * @apiNote When null is returned, the user should be able to select the path manually
     */
    public static String getTLDPath() {
        if (PublicValues.osType == OSDetect.OSType.MacOS) {
            File tldPath = Paths.get(PublicValues.steamPath, "steamapps", "common", "The Long Drive").toFile();
            if (!tldPath.exists()) return null;
            return tldPath.getAbsolutePath();
        } else if (PublicValues.osType == OSDetect.OSType.Windows || PublicValues.osType == OSDetect.OSType.Linux) {
            return findTLDInLibraries(PublicValues.steamPath);
        }

        return null;
    }

    private static String findTLDInLibraries(String steamPath) {
        try {
            JsonObject root = VDF.toJsonObject(TextFiles.read(Paths.get(steamPath, "steamapps", "libraryfolders.vdf")), true);
            for (JsonElement libraryFolder : root.getAsJsonArray("libraryfolders")) {
                String path = libraryFolder.getAsJsonObject().get("path").getAsString();
                File tldPath = Paths.get(path, "steamapps", "common", "The Long Drive").toFile();

                if (tldPath.exists()) {
                    return tldPath.getAbsolutePath();
                }
            }
        } catch (IOException | RuntimeException e) {
            // RuntimeException: malformed or unexpected file contents
            logger.info("Couldn't read the libraryfolders.vdf of '" + steamPath + "': " + e.getMessage());
        }

        return null;
    }
}
