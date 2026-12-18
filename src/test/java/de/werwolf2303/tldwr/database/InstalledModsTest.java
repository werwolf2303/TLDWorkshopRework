package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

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
    void showsManuallyAddedMods() throws Exception {
        Mod known = mod("known", bytes("known"), "files/k.dll", "Known.dll");
        Files.write(folder.resolve("Renamed.dll"), bytes("known"));
        Files.write(folder.resolve("Own.dll"), bytes("own"));
        Files.write(folder.resolve("readme.txt"), bytes("text"));
        InstalledMods mods = new InstalledMods(folder, () -> Collections.singletonList(known));
        installed(mods, "a", "A.dll");

        List<Mod> all = mods.all();
        assertEquals(Arrays.asList("a", "Own.dll", "known"),
                all.stream().map(m -> m.Name).collect(Collectors.toList()));
        assertTrue(mods.contains(known));
        assertFalse(mods.isOutdated(known));
        assertEquals("Known.dll", known.FileName);

        mods.remove(all.get(1));
        assertFalse(Files.exists(folder.resolve("Own.dll")));
        assertTrue(Files.exists(folder.resolve("Renamed.dll")));
        assertEquals(1, new InstalledMods(folder).all().stream().filter(m -> !m.Manual).count());
    }

    @Test
    void installingTakesOverAManualFile() throws Exception {
        Files.write(folder.resolve("A.dll"), bytes("old"));
        InstalledMods mods = new InstalledMods(folder);
        installed(mods, "a", "A.dll");
        assertEquals(1, mods.all().size());
        assertFalse(mods.all().get(0).Manual);
    }

    @Test
    void setsAsideDamagedLists() throws Exception {
        Files.write(folder.resolve("mods.tldwr"), bytes("{broken"));
        assertTrue(new InstalledMods(folder).all().isEmpty());
        assertTrue(Files.exists(folder.resolve("mods.tldwr.damaged")));
    }
}
