package de.werwolf2303.tldwr.database;

import de.werwolf2303.tldwr.workshop.WorkshopAPI.Mod;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class Fixtures {
    static Mod mod(String id, byte[] content, String path, String... installs) throws Exception {
        Mod mod = new Mod();
        mod.Id = id;
        mod.Name = id;
        mod.Version = "1";
        mod.Path = path;
        mod.Size = content.length;
        StringBuilder hex = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(content)) hex.append(String.format("%02x", b & 0xff));
        mod.Sha256 = hex.toString();
        mod.Installs = new ArrayList<>(Arrays.asList(installs));
        mod.FileName = installs[0];
        return mod;
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static byte[] zip(String... names) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(bytes(name));
            }
        }
        return out.toByteArray();
    }
}
