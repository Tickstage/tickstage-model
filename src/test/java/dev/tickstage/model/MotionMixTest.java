package dev.tickstage.model;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.tickstage.model.Catalog.*;

class MotionMixTest {
    @Test void overrideAndWeightAreBakedOnce() throws Exception {
        var c=new Clip(2,2,new float[]{1,.5f},0,false,new Track[0],null,Map.of("release",1,"end",2));
        var clips=new HashMap<>(Map.of("cast",c,"walk",c));
        new MotionMix(Map.of("cast",new MotionMix.Settings(.5f,true))).apply(clips);
        assertArrayEquals(new float[]{.5f,.25f},clips.get("cast").weights());
        assertTrue(clips.get("cast").replace());
        assertEquals(c.combat(),clips.get("cast").combat());
        assertArrayEquals(new float[]{1,.5f},clips.get("walk").weights());
        assertFalse(clips.get("walk").replace());
    }
}
