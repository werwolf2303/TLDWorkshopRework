package de.werwolf2303.tldwr;

import com.jtattoo.plaf.luna.LunaLookAndFeel;
import com.squareup.okhttp.OkHttpClient;
import de.werwolf2303.tldwr.TLDPatcher.TLDPatcher;
import de.werwolf2303.tldwr.config.WorkshopConfig;
import de.werwolf2303.tldwr.frames.MainFrame;
import de.werwolf2303.tldwr.frames.PatchFrame;
import de.werwolf2303.tldwr.utils.OSDetect;
import de.werwolf2303.tldwr.workshop.WorkshopAPI;

import javax.swing.*;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.logging.Logger;

public class Initiator {
    private static final Logger logger = PublicValues.newLogger(Initiator.class.getSimpleName());

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(new LunaLookAndFeel());
            logger.info("Set look and feel to luna");
        } catch (UnsupportedLookAndFeelException e) {
            logger.warning("Failed setting look and feel");
            throw new RuntimeException(e);
        }

        PublicValues.osType = OSDetect.getDetectedOS();
        logger.info("Detected OS: " + OSDetect.getDetectedOS());

        for(TLDWREvents event : TLDWREvents.values()) {
            Events.register(event.getName(), true);
            logger.info("Registered event " + event.getName());
        }

        PublicValues.client = new OkHttpClient();
        logger.info("Initialized http client");

        if(new TLDPatcher().needPatching()) {
            logger.info("Asking to patch TLD");
            new PatchFrame().open();
        } else logger.info("TLD is patched");

        new WorkshopAPI();
        logger.info("Initialized Workshop API");

        try {
            File workshopConfig = Paths.get(PublicValues.tldUserPath, "Mods", "config.tldwr").toFile();
            PublicValues.tldWorkshopConfigPath = workshopConfig.getAbsolutePath();
            if (!workshopConfig.exists()) {
                if (!workshopConfig.createNewFile()) {
                    throw PublicValues.exitApplication(-1, "Couldn't create config.tldwr");
                }

                WorkshopConfig config = new WorkshopConfig();
                try (FileWriter writer = new FileWriter(workshopConfig)) {
                    writer.write(PublicValues.gson.toJson(config));
                }
            }

            PublicValues.workshopConfig = PublicValues.gson.fromJson(new FileReader(workshopConfig), WorkshopConfig.class);
            logger.info("Config path: " + workshopConfig.getAbsolutePath());
        } catch (IOException e) {
            throw PublicValues.exitApplication(-1, "Couldn't create config.tldwr: " + e.getMessage());
        }

        logger.info("Opening window");
        new MainFrame().open();
    }
}
