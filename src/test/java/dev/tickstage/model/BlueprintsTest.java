package dev.tickstage.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class BlueprintsTest {
    @Test void cleanInstallWorksWithoutCompilerOrContent(@TempDir Path root) throws Exception {
        var loader = new Blueprints(root);
        var result = loader.load();
        assertTrue(result.catalog().models().isEmpty());
        assertEquals(result.catalog().sha1(), loader.load().catalog().sha1());
        try (var zip = new java.util.zip.ZipFile(result.zip().toFile())) {
            assertNotNull(zip.getEntry("pack.mcmeta"));
        }
        Files.createDirectory(root.resolve("compiled"));
        assertThrows(IOException.class, loader::load);
    }

    @Test void failedPrecompiledUpdateKeepsPublishedBytes(@TempDir Path root) throws Exception {
        Path dir = Files.createDirectory(root.resolve("compiled"));
        Path zip = Files.writeString(dir.resolve("resources.zip"), "original");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(zip)));
        Files.writeString(dir.resolve("models.json"), """
            {"version":2,"sha1":"%s","models":{"lamp":{"bones":[],"clips":{},"sockets":{},
            "parts":[{"bone":-1,"item":"tickstage_model:lamp","local":[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]}]}}}
            """.formatted(hash));
        Blueprints loader = new Blueprints(root);
        var published = loader.load();
        Files.writeString(zip, "incomplete update");
        assertThrows(IOException.class, loader::load);
        Files.delete(zip);
        Files.delete(dir.resolve("models.json"));
        Files.delete(dir);
        assertThrows(IOException.class, loader::load);
        assertEquals("original", Files.readString(published.zip()));
        assertEquals(hash + ".zip", published.zip().getFileName().toString());
    }
}
