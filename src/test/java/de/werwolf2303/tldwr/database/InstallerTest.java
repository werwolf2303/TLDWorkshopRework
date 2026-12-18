package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static de.werwolf2303.tldwr.database.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class InstallerTest {
    @TempDir
    Path folder;

    private void install(Mod mod, byte[] served) throws IOException {
        new Installer(path -> new ByteArrayInputStream(served)).install(mod, folder, p -> {});
    }

    @Test
    void installsSingleFiles() throws Exception {
        byte[] content = bytes("dll");
        install(mod("a", content, "files/a.dll", "A.dll"), content);
        assertArrayEquals(content, Files.readAllBytes(folder.resolve("A.dll")));
    }

    @Test
    void damagedDownloadKeepsTheOldFile() throws Exception {
        Files.write(folder.resolve("A.dll"), bytes("old"));
        Mod mod = mod("a", bytes("new"), "files/a.dll", "A.dll");
        assertThrows(IOException.class, () -> install(mod, bytes("bad")));
        assertArrayEquals(bytes("old"), Files.readAllBytes(folder.resolve("A.dll")));
    }

    @Test
    void extractsArchives() throws Exception {
        byte[] content = zip("A.dll", "Assets/a.txt");
        install(mod("a", content, "files/a.zip", "A.dll", "Assets/a.txt"), content);
        assertTrue(Files.isRegularFile(folder.resolve("Assets/a.txt")));
    }

    @Test
    void rejectsArchivesThatLeaveTheFolder() throws Exception {
        byte[] content = zip("../evil.dll");
        Mod mod = mod("a", content, "files/a.zip", "A.dll");
        assertThrows(IOException.class, () -> install(mod, content));
        assertFalse(Files.exists(folder.resolveSibling("evil.dll")));
    }

    @Test
    void rejectsArchivesWithMissingFiles() throws Exception {
        byte[] content = zip("B.dll");
        Mod mod = mod("a", content, "files/a.zip", "A.dll");
        assertThrows(IOException.class, () -> install(mod, content));
        assertFalse(Files.exists(folder.resolve("B.dll")));
    }
}
