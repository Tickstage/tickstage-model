package dev.tickstage.expedition;

import dev.tickstage.link.api.*;
import dev.tickstage.model.ModelApi;
import dev.tickstage.model.ModelMotion;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class ExpeditionBoss extends JavaPlugin {
    private ModelTimeline boss, glow;
    private ModelApi.Instance rig;
    private ModelHandle weapon;
    private Husk host;
    private ItemDisplay fallback;
    private BukkitTask task;
    private final Map<ModelTimeline.Kind,Integer> counts=new EnumMap<>(ModelTimeline.Kind.class);

    @Override public void onDisable() { clear(); }
    private void clear() {
        if (task!=null) task.cancel();
        if (boss!=null) boss.close();
        if (glow!=null) glow.close();
        if (rig!=null) rig.close();
        if (weapon!=null) weapon.close();
        if (host!=null) host.remove();
        if (fallback!=null) fallback.remove();
        boss=glow=null;
        counts.clear();
    }
    private String status() {
        return boss==null?"stopped":boss.state()+" elapsed="+boss.elapsed()+" events="+counts+" rig="+rig.id();
    }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
        if (args.length==1) {
            switch (args[0]) {
                case "stop" -> clear();
                case "interrupt" -> { if (boss!=null) boss.set("hp",-1); }
                case "status" -> {}
                default -> { return false; }
            }
            sender.sendMessage(status());
            return true;
        }
        if (args.length!=4) return false;
        var at=new Location(Bukkit.getWorlds().getFirst(),Double.parseDouble(args[0]),Double.parseDouble(args[1]),
                Double.parseDouble(args[2]),Float.parseFloat(args[3]),0);
        clear();
        try { start(at); }
        catch (RuntimeException e) { clear(); throw e; }
        sender.sendMessage(status());
        return true;
    }
    private void start(Location at) {
        var world=at.getWorld();
        var api=Bukkit.getServicesManager().load(ModelApi.class);
        var models=Bukkit.getServicesManager().load(TickstageLinkApi.class).models();
        host=world.spawn(at,Husk.class,h->{
            h.setAI(false); h.setSilent(true); h.setPersistent(false); h.setInvulnerable(true);
            h.setRemoveWhenFarAway(false); h.setGravity(false);
        });
        rig=api.attach("kiln",host);
        boss=ModelMotion.start(models,"kiln",rig,world,e->{
            counts.merge(e.kind(),1,Integer::sum);
            getLogger().info(e+" "+status());
        });
        var side=at.clone().add(at.getDirection().crossProduct(new org.bukkit.util.Vector(0,1,0)).multiply(1.75));
        fallback=world.spawn(side,ItemDisplay.class,d->{
            d.setPersistent(false);
            d.setItemStack(new ItemStack(Material.DIAMOND_SWORD));
            var transform=d.getTransformation();
            transform.getTranslation().y=1.15f;
            transform.getScale().mul(1.8f);
            d.setTransformation(transform);
        });
        getLogger().info("solstice GLTF_SKIN_FALLBACK: viewers without MODEL_EXTENDED see a rigid diamond sword");
        weapon=models.attach(fallback,"solstice",world.getPlayers());
        glow=models.timeline("solstice",new ModelTimeline.Target(){
            public UUID hostId() { return fallback.getUniqueId(); }
            public boolean valid() { return weapon.valid(); }
            public void play(int slot,String clip,PlayMode mode,int fade,String mask,long elapsed) {
                weapon.playElapsed(slot,clip,mode,fade,mask,elapsed);
            }
            public void stop(int slot,int fade) { weapon.stop(slot,fade); }
            public Location socket(String name) { return weapon.socket(name); }
            public Collection<Player> viewers() { return world.getPlayers(); }
            public void event(ModelTimeline.Frame event) {}
        });
        task=new org.bukkit.scheduler.BukkitRunnable() {
            String state="";
            int ticks;
            public void run() {
                if (!rig.valid() || !weapon.valid() || ++ticks>600) { clear(); return; }
                if (ticks%10==0) weapon.setViewers(world.getPlayers());
                if (!state.equals(boss.state())) {
                    state=boss.state();
                    getLogger().info(status());
                    if (state.equals("phase2")) weapon.flashDamage(5);
                }
            }
        }.runTaskTimer(this,1,1);
    }
}
