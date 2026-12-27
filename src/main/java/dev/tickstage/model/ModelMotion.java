package dev.tickstage.model;

import dev.tickstage.link.api.*;
import java.util.Collection;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.joml.Vector3f;

/** Optional Link integration. The display instance owns routing for both audiences. */
public final class ModelMotion {
    private ModelMotion() {}

    public static ModelTimeline start(LinkModelService service, String model, ModelApi.Instance rig,
                                      World world, Consumer<ModelTimeline.Frame> events) {
        return service.timeline(model,new ModelTimeline.Target() {
            public java.util.UUID hostId() { return rig instanceof DisplayInstance display ? display.hostId() : null; }
            public boolean valid() { return rig.valid(); }
            public void play(int slot,String clip,PlayMode mode,int fade,String mask,long elapsed) {
                if (!rig.play(slot,clip,ModelApi.Mode.valueOf(mode.name()),fade,mask))
                    throw new IllegalArgumentException("Missing fallback animation "+model+"/"+clip);
            }
            public void stop(int slot,int fade) { rig.stop(slot,fade); }
            public Location socket(String name) {
                if (name==null) return null;
                var matrix=rig.locator(name);
                if (matrix==null) return null;
                var v=matrix.getTranslation(new Vector3f());
                return new Location(world,v.x,v.y,v.z);
            }
            public Collection<Player> viewers() { return world.getPlayers(); }
            public void event(ModelTimeline.Frame frame) { events.accept(frame); }
        });
    }
}
