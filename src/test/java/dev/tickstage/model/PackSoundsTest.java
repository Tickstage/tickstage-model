package dev.tickstage.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class PackSoundsTest {
    @Test void stableStreamingPack(@TempDir Path dir) throws Exception {
        var pack=dir.resolve("resources.zip");
        var sounds=Files.createDirectories(dir.resolve("vanilla/arena"));
        Files.write(sounds.resolve("boss.ogg"),new byte[]{4,2});
        String sha=null;
        for (int i=0;i<2;i++) {
            try (var out=new ZipOutputStream(Files.newOutputStream(pack))) {
                out.putNextEntry(new ZipEntry("pack.mcmeta"));
                out.write(1);
            }
            var result=PackSounds.append(sounds.getParent(),pack,new Catalog(2,"",Map.of()));
            if (i>0) assertEquals(sha,result.sha1());
            sha=result.sha1();
            try (var zip=new ZipFile(pack.toFile())) {
                assertNotNull(zip.getEntry("pack.mcmeta"));
                assertNotNull(zip.getEntry("assets/arena/sounds/boss.ogg"));
                assertTrue(new String(zip.getInputStream(zip.getEntry("assets/arena/sounds.json")).readAllBytes()).contains("\"stream\":true"));
            }
        }
    }
}
