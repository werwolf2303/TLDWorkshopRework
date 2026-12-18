package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTest {
    private static final String HASH = new String(new char[64]).replace('\0', 'a');

    private static String entry(String id, String extra, String path, String install) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"category\":\"mods-of-mods\"" + extra
                + ",\"versions\":[{\"version\":\"2\",\"released\":\"2026-01-04\",\"file\":{\"path\":\"" + path
                + "\",\"sha256\":\"" + HASH + "\",\"size\":3},\"installs\":[\"" + install + "\"]}]}";
    }

    private static String index(int schema, String mods) {
        return "{\"schemaVersion\":" + schema + ",\"mods\":[" + mods + "],\"modpacks\":[]}";
    }

    @Test
    void readsMods() throws IOException {
        Database database = Database.parse(index(1, entry("a", "", "files/x.dll", "A.dll")));
        Mod mod = database.mods.get(0);
        assertEquals("04/01/2026", mod.Date);
        assertEquals("Mods Of Mods", mod.Category);
        assertEquals("A.dll", mod.FileName);
        assertEquals("", mod.PictureLink);
        assertSame(mod, database.byId("a"));
    }

    @Test
    void hidesLibrariesButFindsThem() throws IOException {
        Database database = Database.parse(index(1, entry("lib", ",\"hidden\":true", "files/x.dll", "L.dll")));
        assertTrue(database.mods.isEmpty());
        assertNotNull(database.byId("lib"));
    }

    @Test
    void leavesOutUnsafeAndBrokenEntries() throws IOException {
        String mods = entry("up", "", "../x.dll", "A.dll") + "," + entry("abs", "", "files/x.dll", "/etc/passwd")
                + "," + entry("back", "", "files/x.dll", "..\\\\A.dll") + ",{\"id\":\"empty\"},null,"
                + entry("good", "", "files/x.dll", "A.dll");
        Database database = Database.parse(index(1, mods));
        assertEquals(1, database.mods.size());
        assertEquals("good", database.mods.get(0).Id);
    }

    @Test
    void rejectsDamagedOrNewerDatabases() {
        assertThrows(IOException.class, () -> Database.parse("Retry later"));
        assertThrows(IOException.class, () -> Database.parse(""));
        assertThrows(IOException.class, () -> Database.parse(index(2, "")));
    }
}
