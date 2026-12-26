package dev.tickstage.model;

import dev.tickstage.link.api.*;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

final class TypedLinkModelAdapter implements LinkBridge, Listener {
    private final ModelPlugin owner;
    private final Plugin provider;
    private final LinkModelService models;

    static LinkBridge connect(ModelPlugin owner) {
        var entry = Objects.requireNonNull(Bukkit.getServicesManager().getRegistration(TickstageLinkApi.class),
                "Missing TickstageLink service");
        var adapter = new TypedLinkModelAdapter(owner, entry.getPlugin(), entry.getProvider().models());
        Bukkit.getPluginManager().registerEvents(adapter, owner);
        owner.getLogger().info("TickstageLink hybrid viewer routing enabled");
        return adapter;
    }

    private TypedLinkModelAdapter(ModelPlugin owner, Plugin provider, LinkModelService models) {
        this.owner = owner;
        this.provider = provider;
        this.models = models;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void changed(LinkPlayerStateEvent event) { owner.refreshViewers(); }

    @EventHandler public void disabled(PluginDisableEvent event) {
        if (event.getPlugin() != provider) return;
        close();
        owner.link = null;
        owner.refreshViewers();
    }

    @Override public void close() { HandlerList.unregisterAll(this); }

    @Override public boolean canRender(Player player, String model) {
        return provider.isEnabled() && models.canRender(player, model);
    }

    @Override public Mirror open(LivingEntity host, Location anchor, String model, Pose pose, long age) {
        // Restore state before publishing viewers. Living hosts already supply their attribute scale.
        var handle = host == null ? models.spawn(anchor, model, List.of()) : models.attach(host, model, List.of());
        var mirror = new NativeMirror(handle);
        try {
            if (host == null) handle.setScale(pose.scale());
            if (pose.head() != null) mirror.track(pose.head());
            pose.replay(age, mirror::play);
            return mirror;
        } catch (RuntimeException | LinkageError failure) {
            mirror.close();
            throw failure;
        }
    }

    private final class NativeMirror implements Mirror {
        private final ModelHandle handle;
        NativeMirror(ModelHandle handle) { this.handle = handle; }

        @Override public void viewers(Collection<Player> players) { handle.setViewers(players); }
        @Override public void play(int layer, String clip, ModelApi.Mode mode, int fade, String root, long offset) {
            var playMode = switch (mode) {
                case ONCE -> PlayMode.ONCE;
                case LOOP -> PlayMode.LOOP;
                case HOLD -> PlayMode.HOLD;
            };
            if (offset > 0) handle.playElapsed(layer, clip, playMode, fade, root, offset);
            else handle.play(layer, clip, playMode, fade, root);
        }
        @Override public void stop(int layer, int fade) { handle.stop(layer, fade); }
        @Override public void track(Pose.Head value) {
            if (value == null) handle.trackHead(null, 0f, 0f);
            else handle.trackHead(value.bone(), value.yawLimit(), value.pitchLimit());
        }
        @Override public void move(Location anchor) { handle.moveTo(anchor); }
        @Override public void damage() { handle.flashDamage(10); }
        @Override public void close() {
            try { handle.close(); }
            catch (RuntimeException e) { owner.getLogger().warning("Cannot close Link model: " + e); }
        }
    }
}
