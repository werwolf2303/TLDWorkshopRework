package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static de.werwolf2303.tldwr.database.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class InstalledModsTest {
    @TempDir
    Path folder;

    private Mod installed(InstalledMods mods, String id, String... files) throws Exception {
        for (String file : files) Files.write(folder.resolve(file), bytes(file));
        Mod mod = mod(id, bytes(id), "files/x", files);
        mods.add(mod);
        return mod;
    }

    @Test
    void remembersModsAndKeepsSharedFiles() throws Exception {
        InstalledMods mods = new InstalledMods(folder);
        Mod a = installed(mods, "a", "A.dll", "Shared.dll");
        installed(mods, "b", "B.dll", "Shared.dll");

        mods = new InstalledMods(folder);
        assertEquals(2, mods.all().size());
        mods.remove(a);
        assertFalse(Files.exists(folder.resolve("A.dll")));
        assertTrue(Files.exists(folder.resolve("Shared.dll")));
        assertEquals(1, new InstalledMods(folder).all().size());
    }

    @Test
    void updatesRemoveFilesThatAreNoLongerShipped() throws Exception {
        InstalledMods mods = new InstalledMods(folder);
        installed(mods, "a", "Old.dll");
        installed(mods, "a", "New.dll");
        assertFalse(Files.exists(folder.resolve("Old.dll")));
        assertEquals(1, mods.all().size());
    }

    @Test
    void understandsEntriesOfOlderVersions() throws Exception {
        Files.write(folder.resolve("mods.tldwr"),
                bytes("{\"Mods\":[{\"Name\":\"a\",\"Version\":\"1\",\"FileName\":\"A.dll\",\"Link\":\"x\"}]}"));
        Files.write(folder.resolve("A.dll"), bytes("x"));
        InstalledMods mods = new InstalledMods(folder);

        Mod latest = mod("a", bytes("y"), "files/a.dll", "A.dll");
        assertTrue(mods.contains(latest));
        assertFalse(mods.isOutdated(latest));
        latest.Version = "2";
        assertTrue(mods.isOutdated(latest));
        mods.remove(mods.all().get(0));
        assertFalse(Files.exists(folder.resolve("A.dll")));
    }

    @Test
    void changedFilesCountAsUpdates() throws Exception {
        InstalledMods mods = new InstalledMods(folder);
        installed(mods, "a", "A.dll");
        assertTrue(mods.isOutdated(mod("a", bytes("changed"), "files/a.dll", "A.dll")));
    }

    @Test
    void setsAsideDamagedLists() throws Exception {
        Files.write(folder.resolve("mods.tldwr"), bytes("{broken"));
        assertTrue(new InstalledMods(folder).all().isEmpty());
        assertTrue(Files.exists(folder.resolve("mods.tldwr.damaged")));
    }
}
