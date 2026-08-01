package de.werwolf2303.tldwr.TLDPatcher;

import de.werwolf2303.tldwr.Initiator;
import de.werwolf2303.tldwr.PublicValues;
import de.werwolf2303.tldwr.config.PatcherConfig;
import de.werwolf2303.tldwr.config.PathConfig;
import de.werwolf2303.tldwr.config.WorkshopConfig;
import de.werwolf2303.tldwr.utils.PathFinder;
import net.lingala.zip4j.ZipFile;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import javax.swing.*;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Objects;
import java.util.logging.Logger;

public class TLDPatcher {
    private final Logger logger = PublicValues.newLogger(getClass().getSimpleName());

    public TLDPatcher() {
        PublicValues.tldWorkshopPath = Paths.get(returnConfigDirectoryOrPrompt(), "TheLongDriveWorkshop").toString();
        logger.info("TLD workshop path: " + PublicValues.tldWorkshopPath);

        File tldWorkshop = new File(PublicValues.tldWorkshopPath);
        if (!tldWorkshop.exists() && !tldWorkshop.mkdir()) {
            throw PublicValues.exitApplication(-1, "Failed to create workshop data directory");
        }

        PublicValues.tldWorkshopPathConfigPath = Paths.get(PublicValues.tldWorkshopPath, "path.json").toString();
        logger.info("TLD patcher path config path: " + PublicValues.tldWorkshopPathConfigPath);

        File tldWorkshopPathConfig = new File(PublicValues.tldWorkshopPathConfigPath);
        if(!tldWorkshopPathConfig.exists()) {
            try {
                if (!tldWorkshopPathConfig.createNewFile()) {
                    throw PublicValues.exitApplication(-1, "Failed to create workshop config");
                }
            }catch (IOException e) {
                throw PublicValues.exitApplication(-1, "Failed to create workshop config: " + e.getMessage());
            }

            switch (PublicValues.osType) {
                case MacOS:
                case Windows:
                case Linux:
                    findSteamPath();
                    findTLDPath();
                    findTLDUserPath();
                    break;
                default:
                    PublicValues.tldPath = promptUserForManualPathSelection("Unknown Operating System! Please select the The Long Drive install directory", null, "TheLongDrive.exe");
                    PublicValues.tldUserPath = promptUserForManualPathSelection("Unknown Operating System! Please select the The Long Drive inside the Documents folder", null, "settings.tldc");
                    PublicValues.steamPath = promptUserForManualPathSelection("Unknown Operating System! Please select the Steam install directory that manages The Long Drive", null, "steamapps");
            }

            try (FileWriter writer = new FileWriter(PublicValues.tldWorkshopPathConfigPath)) {
                PathConfig pathConfig = new PathConfig();
                pathConfig.tldPath = PublicValues.tldPath;
                pathConfig.tldUserPath = PublicValues.tldUserPath;
                pathConfig.steamPath = PublicValues.steamPath;

                writer.write(PublicValues.gson.toJson(pathConfig));
                logger.info("Created path.json and wrote defaults");
            } catch (IOException e) {
                JOptionPane.showMessageDialog(null, "Failed to create path.json! Game path will be lost after closing the Workshop.");
            }
        }else{
            try {
                PathConfig pathConfig = PublicValues.gson.fromJson(new FileReader(PublicValues.tldWorkshopPathConfigPath), PathConfig.class);
                PublicValues.tldPath = pathConfig.tldPath;
                PublicValues.tldUserPath = pathConfig.tldUserPath;
                PublicValues.steamPath = pathConfig.steamPath;

                logger.info("Loaded patcher path config");
                logger.info("TLDPath: " + PublicValues.tldPath);
                logger.info("TLDUserPath: " + PublicValues.tldUserPath);
                logger.info("SteamPath: " + PublicValues.steamPath);
            } catch (NullPointerException | IOException e) {
                JOptionPane.showMessageDialog(null, "Failed to read path config: " + e.getMessage());
                throw PublicValues.exitApplication(-1, "Failed to read path config");
            }
        }

        PublicValues.tldPatcherConfigPath = Paths.get(PublicValues.tldUserPath, "Mods", "patcher.tldwr").toString();
        logger.info("Patcher config path: " + PublicValues.tldPatcherConfigPath);

        File tldPatcherConfig = new File(PublicValues.tldPatcherConfigPath);
        if(!tldPatcherConfig.exists()) {
            if (!tldPatcherConfig.getParentFile().exists() && !tldPatcherConfig.getParentFile().mkdir()) {
                throw PublicValues.exitApplication(-1, "Failed to create mods folder");
            }

            try (FileWriter writer = new FileWriter(PublicValues.tldPatcherConfigPath)) {
                PatcherConfig patcherConfig = new PatcherConfig();
                patcherConfig.gameVersion = getGameVersion();

                writer.write(PublicValues.gson.toJson(patcherConfig));
            } catch (IOException e) {
                throw PublicValues.exitApplication(-1, "Failed to create patcher config: " + e.getMessage());
            }

            logger.info("Created patcher config and wrote defaults");
        }

        PublicValues.modPackFolderPath = new File(PublicValues.tldUserPath, "Modpacks").getAbsolutePath();
        logger.info("Modpack folder path: " + PublicValues.modPackFolderPath);

        File modpacksFolder = new File(PublicValues.tldUserPath, "Modpacks");
        if (!modpacksFolder.exists() && !modpacksFolder.mkdir()) {
            throw PublicValues.exitApplication(-1, "Failed to create Modpacks folder");
        }

        File modPackFolder = new File(PublicValues.tldUserPath, "Modpack");
        if (!modpacksFolder.exists() && !modPackFolder.mkdir()){
            throw PublicValues.exitApplication(-1, "Failed to create Modpack folder");
        }
    }

    private String returnConfigDirectoryOrPrompt() {
        String configurationPath = PathFinder.getConfigDirectory();
        if (configurationPath != null) return configurationPath;

        int choice = JOptionPane.showConfirmDialog(null, "Select the directory where the modloader will store its configuration. A 'TheLongDriveWorkshop' folder will be created there.", "Question", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            JFileChooser chooser = new JFileChooser(PathFinder.getHomeDirectory());
            chooser.setDialogTitle("Select Directory");
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);

            choice = chooser.showOpenDialog(null);
            if (choice == JFileChooser.APPROVE_OPTION) {
                return chooser.getSelectedFile().getAbsolutePath();
            } else if (choice == JFileChooser.ERROR_OPTION) {
                throw PublicValues.exitApplication(-1, "Unknown error during path selection");
            }
        }

        throw PublicValues.exitApplication(-1, "User chose to not select a required path (Prompt: " + "Select the directory where the modloader will store its configuration. A 'TheLongDriveWorkshop' folder will be created there." + ")");
    }

    private String getGameVersion() throws IOException {
        String output = IOUtils.toString(Files.newInputStream(Paths.get(PublicValues.tldPath, "TheLongDrive_Data", "news.txt")), Charset.defaultCharset());
        for(String s : output.split("\n")) {
            if(s.startsWith("v") && s.contains(":")) {
                return s.replace(":", "");
            }
        }
        logger.info("Detected game version: " + output);
        return "";
    }

    public void startPatching() {
        installModloader();

        try (FileWriter writer = new FileWriter(PublicValues.tldPatcherConfigPath)) {
            PatcherConfig patcherConfig = new PatcherConfig();
            patcherConfig.gameVersion = getGameVersion();

            writer.write(PublicValues.gson.toJson(patcherConfig));
        } catch (IOException e) {
            PublicValues.logException("Failed to load patcher config", e);
            JOptionPane.showMessageDialog(null, "Failed to load config");
        }
        if(PublicValues.mainFrame == null) PublicValues.currentFrame.close();
        JOptionPane.showMessageDialog(null, "Installation done");
    }

    private void cleanTLDLoaderInstall() {
        String managed = Paths.get(PublicValues.tldPath, "TheLongDrive_Data", "Managed").toString();

        File TLDLoaderBootstrap = Paths.get(managed, "TLDLoaderBootstrap.dll").toFile();
        if (!TLDLoaderBootstrap.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove TLDLoaderBootstrap.dll", "Error", JOptionPane.ERROR_MESSAGE);
        }

        File TLDLoaderDLL = Paths.get(managed, "TLDLoader.dll").toFile();
        if (!TLDLoaderDLL.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove TLDLoader.dll", "Error", JOptionPane.ERROR_MESSAGE);
        }

        File ZeroHarmonyDLL = Paths.get(managed, "0Harmony.dll").toFile();
        if (!ZeroHarmonyDLL.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove 0Harmony.dll", "Error", JOptionPane.ERROR_MESSAGE);
        }

        File MonoCecilDLL = Paths.get(managed, "Mono.Cecil.dll").toFile();
        if (!MonoCecilDLL.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove Mono.Cecil.dll", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void removeTLDModifications() {
        cleanTLDLoaderInstall();
        try {
            FileUtils.deleteDirectory(new File(PublicValues.tldUserPath, "Mods"));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Failed to delete mods directory: " + e.getMessage());
        }

        File doorstopWinhttp = Paths.get(PublicValues.tldPath, "winhttp.dll").toFile();
        if (!doorstopWinhttp.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove winhttp.dll", "Error", JOptionPane.ERROR_MESSAGE);
        }

        File doorstopIni = Paths.get(PublicValues.tldPath, "doorstop_config.ini").toFile();
        if (!doorstopIni.delete()) {
            JOptionPane.showMessageDialog(null, "Failed to remove doorstop_config.ini", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void uninstall() {
        cleanTLDLoaderInstall();
        removeTLDModifications();

        try {
            FileUtils.deleteDirectory(new File(PublicValues.tldWorkshopPath));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Failed to delete workshop data directory: " + e.getMessage());
        }
    }

    public boolean needPatching() {
        try {
            PatcherConfig patcherConfig = PublicValues.gson.fromJson(new FileReader(PublicValues.tldPatcherConfigPath), PatcherConfig.class);
            if (!patcherConfig.gameVersion.equals(getGameVersion())) {
                logger.info("Game downgrade or upgraded. Prompting for patching");
                return true;
            }

            String managed = Paths.get(PublicValues.tldPath, "TheLongDrive_Data", "Managed").toString();

            ArrayList<String> requiredFiles = new ArrayList<String>() {{
                add(Paths.get(PublicValues.tldPath, "winhttp.dll").toString());
                add(Paths.get(PublicValues.tldPath, "doorstop_config.ini").toString());
                add(Paths.get(managed, "TLDLoader.dll").toString());
                add(Paths.get(managed, "TLDLoaderBootstrap.dll").toString());
                add(Paths.get(managed, "Mono.Cecil.dll").toString());
                add(Paths.get(managed, "0Harmony.dll").toString());
            }};

            for (String file : requiredFiles) {
                if (!new File(file).exists()) {
                    logger.info("Required game file not found '" + file + "'! Prompting for patching");
                    return true;
                }
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Failed to load patcher config: " + e.getMessage());
        }
        return false;
    }

    private RuntimeException outputInstallModloaderError(String filename, Exception e) {
        JOptionPane.showMessageDialog(null, "Failed to download " + filename + ": " + e.getMessage());
        return PublicValues.exitApplication(-1, "Failed to download " + filename + ": " + e.getMessage());
    }

    private void installModloader() {
        logger.info("Start game patching");

        String managedPath = Paths.get(PublicValues.tldPath, "TheLongDrive_Data", "Managed").toString();

        try {
            Files.copy(PublicValues.tldLoaderDownloadURL.openStream(), Paths.get(managedPath, "TLDLoader.dll"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("TLDLoader.dll", e);
        }
        logger.info("Copied TLDLoader.dll into Managed");

        try {
            Files.copy(Objects.requireNonNull(Initiator.class.getResourceAsStream("/TLDLoaderBootstrap.dll")), Paths.get(managedPath, "TLDLoaderBootstrap.dll"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("TLDLoaderBootstrap.dll", e);
        }
        logger.info("Copied TLDLoaderBoostrap.dll into Managed");

        try {
            Files.copy(PublicValues.monoCecilDownloadURL.openStream(), Paths.get(managedPath, "Mono.Cecil.dll"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("Mono.Cecil.dll", e);
        }
        logger.info("Copied Mono.Cecil.dll into Managed");

        try {
            Files.copy(PublicValues.zeroHarmonyDownloadURL.openStream(), Paths.get(managedPath, "0Harmony.dll"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("0Harmony.dll", e);
        }
        logger.info("Copied 0Harmony.dll into Managed");

        File TLDPatcher = Paths.get(System.getProperty("java.io.tmpdir"), "TLDPatcher.zip").toFile();
        try {
            Files.copy(PublicValues.tldPatcherDownloadURL.openStream(), TLDPatcher.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("TLDPatcher.zip", e);
        }
        logger.info("Downloaded patcher from: " + PublicValues.tldPatcherDownloadURL.toString());

        File assetsFolder = Paths.get(PublicValues.tldUserPath, "Mods", "Assets").toFile();
        if (!assetsFolder.exists()) {
            if (!assetsFolder.mkdir()) {
                throw PublicValues.exitApplication(-1, "Failed to create Assets folder");
            }
            logger.info("Created assets directory in mod folder");

            try (ZipFile zipFile = new ZipFile(TLDPatcher)) {
                zipFile.extractAll(assetsFolder.getAbsolutePath());
            } catch (IOException e) {
                throw PublicValues.exitApplication(-1, "Failed to extract TLDPatcher.zip: " + e);
            }
            logger.info("Unzipped TLDPatcher.zip");
        }

        try {
            Files.copy(Objects.requireNonNull(Initiator.class.getResourceAsStream("/doorstop_config.ini")), Paths.get(PublicValues.tldPath, "doorstop_config.ini"), StandardCopyOption.REPLACE_EXISTING);
        }catch (IOException e) {
            throw outputInstallModloaderError("doorstop_config.ini", e);
        }
        logger.info("Copied doorstop_config.ini into TLD game files");

        try {
            Files.copy(Objects.requireNonNull(Initiator.class.getResourceAsStream("/winhttp.dll")), Paths.get(PublicValues.tldPath, "winhttp.dll"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw outputInstallModloaderError("winhttp.dll", e);
        }
        logger.info("Copied winhttp.dll into TLD game files");
    }

    private void findSteamPath() {
        String steamPath = PathFinder.getSteamPath();

        if(steamPath == null) {
            PublicValues.steamPath = promptUserForManualPathSelection("Steam not found! Please select path manually", null, "steamapps");
            return;
        }

        PublicValues.steamPath = steamPath;
        logger.info("Found steam: " + PublicValues.steamPath);
    }

    private void findTLDUserPath() {
        String tldUserPath = PathFinder.getTLDUserPath();
        if (tldUserPath == null) {
            PublicValues.tldUserPath = promptUserForManualPathSelection("TLD user directory not found! Please select path manually. Directory should contain 'Saves'", null, "Saves");
            return;
        }

        PublicValues.tldUserPath = tldUserPath;
        logger.info("Found tld user path: " + PublicValues.tldUserPath);
    }

    private void findTLDPath() {
        String tldPath = PathFinder.getTLDPath();
        if (tldPath == null) {
            PublicValues.tldPath = promptUserForManualPathSelection("TLD game directory not found! Please select path manually", null, "TheLongDrive.exe");
            return;
        }

        PublicValues.tldPath = tldPath;
        logger.info("Found tld path: " + PublicValues.tldPath);
    }

    private String promptUserForManualPathSelection(String title, JFrame parent, String searchForInside) {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle(title);
        fileChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);

        if(fileChooser.showOpenDialog(parent) == JFileChooser.CANCEL_OPTION) {
            throw PublicValues.exitApplication(-1, "User aborted directory selection");
        }

        if(!new File(fileChooser.getSelectedFile(), searchForInside).exists()) {
            return promptUserForManualPathSelection(title, parent, searchForInside);
        }

        return fileChooser.getSelectedFile().getAbsolutePath();
    }
}
