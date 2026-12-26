package dev.tickstage.model;

import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Keep even the mirror's signatures loadable on servers without Link. */
interface LinkBridge {
    static LinkBridge connect(ModelPlugin owner) {
        if (!Bukkit.getPluginManager().isPluginEnabled("TickstageLink")) return null;
        try {
            return TypedLinkModelAdapter.connect(owner);
        } catch (RuntimeException | LinkageError e) {
            owner.getLogger().warning("TickstageLink unavailable, using pack routing: " + e);
            return null;
        }
    }

    boolean canRender(Player player, String model);
    Mirror open(LivingEntity host, Location anchor, String model, Pose pose, long age);
    void close();

    interface Mirror {
        void viewers(Collection<Player> players);
        void play(int layer, String clip, ModelApi.Mode mode, int fade, String root, long offset);
        void stop(int layer, int fade);
        void track(Pose.Head value);
        void move(Location anchor);
        void damage();
        void close();
    }
}
