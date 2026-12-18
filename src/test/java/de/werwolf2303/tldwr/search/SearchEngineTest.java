package de.werwolf2303.tldwr.search;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SearchEngineTest {
    @Test
    void findsNamesWithPunctuation() {
        Mod mod = new Mod();
        mod.Name = "M-ultiTool";
        mod.Author = "";
        mod.Category = "QOL";
        mod.Description = "";
        ArrayList<Mod> all = new ArrayList<>(Collections.singletonList(mod));
        for (String query : new String[]{"M-ultiTool", "multitool"}) {
            assertEquals(1, new SearchEngine(null).search(all, query).size(), query);
        }
    }
}
