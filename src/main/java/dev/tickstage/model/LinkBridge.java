package dev.tickstage.model;

import java.lang.reflect.Method;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/** Optional SPI. Resolve public interfaces once, using the provider's class loader. */
final class LinkBridge implements Listener {
    private static final String API = "dev.tickstage.link.api.";
    private final ModelPlugin owner;
    private final Plugin provider;
    private final Object models;
    private final Method canRender, attach, spawn, viewers, play, elapsed, stop, scale, head, move, flash;
    private final Map<ModelApi.Mode, Object> modes = new EnumMap<>(ModelApi.Mode.class);

    static LinkBridge connect(ModelPlugin owner) {
        Plugin link = Bukkit.getPluginManager().getPlugin("TickstageLink");
        if (link == null || !link.isEnabled()) return null;
        try {
            return new LinkBridge(owner, link);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            owner.getLogger().warning("TickstageLink unavailable, using pack routing: " + e);
            return null;
        }
    }

    private LinkBridge(ModelPlugin owner, Plugin provider) throws ReflectiveOperationException {
        this.owner = owner;
        this.provider = provider;
        var loader = provider.getClass().getClassLoader();
        var api = loader.loadClass(API + "TickstageLinkApi");
        var service = Objects.requireNonNull(Bukkit.getServicesManager().load(api), "Missing TickstageLink service");
        models = api.getMethod("models").invoke(service);
        var type = api.getMethod("models").getReturnType();
        canRender = type.getMethod("canRender", Player.class, String.class);
        attach = type.getMethod("attach", Entity.class, String.class, Collection.class);
        spawn = type.getMethod("spawn", Location.class, String.class, Collection.class);
        var handle = attach.getReturnType();
        var mode = loader.loadClass(API + "PlayMode");
        for (var value : ModelApi.Mode.values()) modes.put(value, mode.getField(value.name()).get(null));
        viewers = handle.getMethod("setViewers", Collection.class);
        play = handle.getMethod("play", int.class, String.class, mode, int.class, String.class);
        Method restore;
        try {
            restore = handle.getMethod("playElapsed", int.class, String.class, mode, int.class, String.class, long.class);
        } catch (NoSuchMethodException legacy) {
            restore = null; // M2a can still mirror new plays, but cannot seek.
        }
        elapsed = restore;
        stop = handle.getMethod("stop", int.class, int.class);
        scale = handle.getMethod("setScale", float.class);
        head = handle.getMethod("trackHead", String.class, float.class, float.class);
        move = handle.getMethod("moveTo", Location.class);
        flash = handle.getMethod("flashDamage", int.class);
        var event = loader.loadClass(API + "LinkPlayerStateEvent").asSubclass(Event.class);
        var manager = Bukkit.getPluginManager();
        manager.registerEvent(event, this, EventPriority.MONITOR, (listener, change) -> owner.refreshViewers(), owner);
        manager.registerEvents(this, owner);
        owner.getLogger().info("TickstageLink hybrid viewer routing enabled");
    }

    @EventHandler public void disabled(PluginDisableEvent event) {
        if (event.getPlugin() != provider) return;
        close();
        owner.link = null;
        owner.refreshViewers();
    }

    void close() { HandlerList.unregisterAll(this); }

    private static Object call(Method method, Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(method.getName() + " failed", e.getCause() == null ? e : e.getCause());
        }
    }

    boolean canRender(Player player, String model) {
        return provider.isEnabled() && (boolean) call(canRender, models, player, model);
    }

    Mirror open(LivingEntity host, Location anchor, String model, Pose pose, long age) {
        // Set state before publishing the first viewer snapshot. Living hosts already
        // contribute their attribute scale in the Fabric renderer.
        var mirror = new Mirror((AutoCloseable) (host == null
            ? call(spawn, models, anchor, model, List.of())
            : call(attach, models, host, model, List.of())));
        try {
            if (host == null) call(scale, mirror.handle, pose.scale());
            if (pose.head() != null) mirror.track(pose.head());
            pose.replay(age, mirror::play);
            return mirror;
        } catch (RuntimeException failure) {
            mirror.close();
            throw failure;
        }
    }

    final class Mirror {
        private final AutoCloseable handle;
        private Mirror(AutoCloseable handle) { this.handle = handle; }

        void viewers(Collection<Player> players) { call(viewers, handle, players); }
        void play(int layer, String clip, ModelApi.Mode mode, int fade, String root, long offset) {
            if (offset > 0 && elapsed != null)
                call(elapsed, handle, layer, clip, modes.get(mode), fade, root, offset);
            else call(play, handle, layer, clip, modes.get(mode), fade, root);
        }
        void stop(int layer, int fade) { call(stop, handle, layer, fade); }
        void track(Pose.Head value) {
            if (value == null) call(head, handle, null, 0f, 0f);
            else call(head, handle, value.bone(), value.yawLimit(), value.pitchLimit());
        }
        void move(Location anchor) { call(move, handle, anchor); }
        void damage() { call(flash, handle, 10); }
        void close() {
            try { handle.close(); }
            catch (Exception e) { owner.getLogger().warning("Cannot close Link model: " + e); }
        }
    }
}
