package dev.tickstage.model;

import java.util.Map;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.tickstage.model.Catalog.*;

class ReloadPoseTest {
    private Rig rig(String bone, int distance) {
        var bones = new Bone[]{new Bone(bone, -1, new float[3], new float[3])};
        var socket = new Socket(0, new Matrix4f().get(new float[16]));
        var track = new Track(0, 0, new float[]{0,0,0, 0,distance * 16,0});
        var clip = new Clip(1, 2, new float[]{1,1}, 0, false, new Track[]{track});
        return new Rig(bones, new Part[0], Map.of("tip", socket), Map.of("walk", clip));
    }

    @Test void reloadUsesNewSamplesWithoutRestartingLoopsOrReplayingOneShots() {
        Pose pose = new Pose(rig("root", 2));
        pose.play(0, "walk", true, 4);
        pose.play(1, "walk", false, 4);
        pose.sample(5);
        assertEquals(4, pose.locator("tip").m31());
        Pose next = pose.rebind(rig("root", 3), 5);
        assertEquals(3, next.locator("tip").m31());
        next.sample(6);
        assertEquals(0, next.locator("tip").m31());
    }

    @Test void lateNativeViewerGetsOnlyCurrentLayersWithPhaseAndMask() {
        Pose pose = new Pose(rig("arm", 2));
        pose.play(0, "walk", true, 3);
        pose.play(1, "walk", false, 5);
        pose.play(4, "walk", ModelApi.Mode.HOLD, 7, 0, null);
        pose.play(5, "walk", true, 8);
        pose.stop(5, 9, 2);
        pose.play(7, "walk", ModelApi.Mode.LOOP, 9, 4, "arm");
        pose.sample(10);
        var seen = new java.util.ArrayList<String>();
        pose.replay(10, (layer, clip, mode, fade, root, offset) ->
            seen.add(layer + "/" + clip + "/" + mode + "/" + fade + "/" + root + "/" + offset));
        assertEquals(java.util.List.of("0/walk/LOOP/0/null/7", "4/walk/HOLD/0/null/3", "7/walk/LOOP/4/arm/1"), seen);
    }

    @Test void missingMaskNeverWidensToWholeRig() {
        Pose pose = new Pose(rig("wing", 2));
        pose.play(2, "walk", ModelApi.Mode.LOOP, 0, 0, "wing");
        assertEquals(2, pose.rebind(rig("wing", 2), 1).locator("tip").m31());
        assertEquals(0, pose.rebind(rig("arm", 2), 1).locator("tip").m31());
    }
}
