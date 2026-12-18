package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.DownloadProgressRunnable;
import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Downloads mods, verifies them and only then puts them into the target folder
 */
public class Installer {
    public interface Source {
        InputStream open(String path) throws IOException;
    }

    private final Source source;

    public Installer(Source source) {
        this.source = source;
    }

    public void install(Mod mod, Path targetFolder, DownloadProgressRunnable progress) throws IOException {
        Files.createDirectories(targetFolder);
        Path staging = Files.createTempDirectory("tldwr");
        try {
            Path download = staging.resolve("download");
            download(mod, download, progress);

            if (mod.Path.endsWith(".zip")) {
                Path extracted = staging.resolve("extracted");
                extract(download, extracted);
                for (String file : mod.Installs) {
                    if (!Files.isRegularFile(extracted.resolve(file))) {
                        throw new IOException("The archive of " + mod.Name + " doesn't contain " + file);
                    }
                }
                for (String file : mod.Installs) move(extracted.resolve(file), targetFolder.resolve(file));
            } else {
                if (mod.Installs.size() != 1) throw new IOException("Invalid database entry: " + mod.Name);
                move(download, targetFolder.resolve(mod.Installs.get(0)));
            }
        } finally {
            delete(staging);
        }
    }

    private void download(Mod mod, Path target, DownloadProgressRunnable progress) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }

        try (InputStream in = source.open(mod.Path); OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                digest.update(buffer, 0, read);
                total += read;
                if (mod.Size > 0 && total < mod.Size) progress.run(total * 100.0 / mod.Size);
            }
        }

        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format("%02x", b & 0xff));
        if (!hex.toString().equals(mod.Sha256)) {
            throw new IOException("The download of " + mod.Name + " is damaged (checksum mismatch)");
        }
        progress.run(100);
    }

    private void extract(Path archive, Path target) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (FileHeader header : zip.getFileHeaders()) {
                String name = header.getFileName();
                if (!name.endsWith("/") && !Database.isSafePath(name)) {
                    throw new IOException("Unsafe path in archive: " + name);
                }
            }
            zip.extractAll(target.toString());
        }
    }

    private void move(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
    }

    public static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(path);
            }
        }
    }
}
