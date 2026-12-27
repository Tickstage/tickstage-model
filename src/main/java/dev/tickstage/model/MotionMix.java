package dev.tickstage.model;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static dev.tickstage.model.Catalog.*;

record MotionMix(Map<String,Settings> mixes) {
    record Settings(float weight,boolean override) {}

    static void apply(Path input,Catalog catalog) throws IOException {
        for (var entry:catalog.models().entrySet()) {
            var path=input.resolve(entry.getKey()+".motion.json").normalize();
            if (!path.startsWith(input) || !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) continue;
            if (Files.size(path)>1048576) throw new IOException("Oversize motion definition");
            var definition=new Gson().fromJson(Files.readString(path),MotionMix.class);
            if (definition.mixes!=null) definition.apply(entry.getValue().clips());
        }
    }
    void apply(Map<String,Clip> clips) throws IOException {
        for (var entry:mixes.entrySet()) {
            var c=clips.get(entry.getKey());
            var mix=entry.getValue();
            if (c==null || !(mix.weight>=0 && mix.weight<=1)) throw new IOException("Invalid mix "+entry.getKey());
            float[] weights=c.weights().clone();
            for (int i=0;i<weights.length;i++) weights[i]*=mix.weight;
            clips.put(entry.getKey(),new Clip(c.ticks(),c.period(),weights,c.delay(),mix.override,c.tracks(),c.events(),c.combat()));
        }
    }
}
