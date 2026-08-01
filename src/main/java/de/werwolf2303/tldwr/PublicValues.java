package de.werwolf2303.tldwr;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.squareup.okhttp.OkHttpClient;
import de.werwolf2303.tldwr.config.WorkshopConfig;
import de.werwolf2303.tldwr.frames.Frame;
import de.werwolf2303.tldwr.frames.MainFrame;
import de.werwolf2303.tldwr.swingextensions.ModDisplayModule;
import de.werwolf2303.tldwr.utils.AutoThrow;
import de.werwolf2303.tldwr.utils.OSDetect;
import javax.swing.*;
import java.net.URL;
import java.util.logging.ConsoleHandler;
import java.util.logging.Level;
import java.util.logging.Logger;

public class PublicValues {
    public static URL tldPatcherDownloadURL = AutoThrow.create(URL.class,"https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/TLDPatcher.zip");
    public static URL tldLoaderDownloadURL = AutoThrow.create(URL.class, "https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/TLDLoader.dll");
    public static URL zeroHarmonyDownloadURL = AutoThrow.create(URL.class, "https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/0Harmony.dll");
    public static URL monoCecilDownloadURL = AutoThrow.create(URL.class, "https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/Mono.Cecil.dll");

    // Path of TheLongDrive game install
    public static String tldPath;

    // Path where the steamapps folder is
    public static String steamPath;

    // Path of TheLongDrive data folder
    public static String tldUserPath;

    // Path of TLDWorkshop data folder where the path.json is stored
    public static String tldWorkshopPath;

    // Path to TLDWorkshop's path.json configuration file
    public static String tldPatcherConfigPath;

    // Path to TLDWorkshop's path.json configuration file
    public static String tldWorkshopPathConfigPath;

    // Path of the modpack folder (inside tldUserPath)
    public static String modPackFolderPath;

    public static String tldWorkshopConfigPath;

    public static Gson gson = new GsonBuilder().setPrettyPrinting().create();
    public static OSDetect.OSType osType;
    public static Frame currentFrame;
    public static ModDisplayModule lastHighlightedMod;
    public static MainFrame mainFrame;
    public static OkHttpClient client;
    public static WorkshopConfig workshopConfig;

    private static final Logger runtimeLogger = newLogger("Runtime");

    public static Logger newLogger(String className) {
        Logger logger = Logger.getLogger(className);
        logger.setUseParentHandlers(false);
        if (logger.getHandlers().length == 0) {
            ConsoleHandler consoleHandler = new ConsoleHandler();
            consoleHandler.setFormatter(new LoggerFormatter());
            logger.addHandler(consoleHandler);
        }
        return logger;
    }

    public static void logException(String message, Throwable throwable) {
        runtimeLogger.log(Level.SEVERE, message, throwable);
    }

    public static RuntimeException exitApplication(int status, String reason) {
        JOptionPane.showMessageDialog(null, reason, "Critical error", JOptionPane.ERROR_MESSAGE);
        runtimeLogger.severe("Application exit (" + status + "): " + reason);
        System.exit(status);
        return new RuntimeException();
    }
}
