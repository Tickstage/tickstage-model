package dev.tickstage.model;

import com.google.gson.Gson;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

final class PackSounds {
    private PackSounds() {}

    static Catalog append(Path folder,Path pack,Catalog catalog) throws IOException {
        if (!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)) return catalog;
        Map<String,Map<String,Path>> groups=new TreeMap<>();
        long total=0;
        try (var files=Files.walk(folder,2)) {
            for (Path file:(Iterable<Path>)files::iterator) {
                if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || !file.toString().endsWith(".ogg")) continue;
                String name=file.getFileName().toString().replaceFirst("[.]ogg$","");
                String namespace=file.getParent().getFileName().toString();
                if (folder.relativize(file).getNameCount()!=2 || !name.matches("[a-z0-9_][a-z0-9_.-]{0,95}")
                        || !namespace.matches("[a-z0-9_][a-z0-9_.-]{0,95}") || namespace.equals("minecraft")
                        || (total+=Files.size(file))>256L<<20) throw new IOException("Invalid sound path or size "+file);
                groups.computeIfAbsent(namespace,k->new TreeMap<>()).put(name,file);
            }
        }
        if (groups.isEmpty()) return catalog;
        Path temp=pack.resolveSibling("with-sounds.zip");
        MessageDigest hash;
        try { hash=MessageDigest.getInstance("SHA-1"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
        try (var out=new ZipOutputStream(new DigestOutputStream(Files.newOutputStream(temp),hash));
             var in=new ZipInputStream(Files.newInputStream(pack))) {
            for (ZipEntry e;(e=in.getNextEntry())!=null;) {
                entry(out,e.getName());
                in.transferTo(out);
            }
            for (var group:groups.entrySet()) {
                String prefix="assets/"+group.getKey()+"/";
                var events=new TreeMap<String,Object>();
                for (var sound:group.getValue().entrySet()) {
                    String id=sound.getKey();
                    entry(out,prefix+"sounds/"+id+".ogg");
                    try (var data=Files.newInputStream(sound.getValue(),LinkOption.NOFOLLOW_LINKS)) { data.transferTo(out); }
                    var source=new TreeMap<String,Object>();
                    source.put("name",group.getKey()+":"+id);
                    source.put("stream",true);
                    events.put(id,Map.of("sounds",List.of(source)));
                }
                entry(out,prefix+"sounds.json");
                out.write(new Gson().toJson(events).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        Files.move(temp,pack,StandardCopyOption.REPLACE_EXISTING);
        return new Catalog(catalog.version(),HexFormat.of().formatHex(hash.digest()),catalog.models());
    }

    private static void entry(ZipOutputStream out,String name) throws IOException {
        var e=new ZipEntry(name);
        e.setTime(0);
        out.putNextEntry(e);
    }
}
