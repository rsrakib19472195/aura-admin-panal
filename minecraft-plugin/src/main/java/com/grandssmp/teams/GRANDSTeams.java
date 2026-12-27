package com.grandssmp.teams;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class GRANDSTeams extends JavaPlugin implements Listener {
    private Connection db;
    private final Map<String, TeamData> teams = new HashMap<>();
    private final Map<UUID, String> invites = new ConcurrentHashMap<>();
    private Scoreboard scoreboard;

    private static final class TeamData {
        String name, tag;
        UUID leader;
        final Set<UUID> members = new LinkedHashSet<>();
        Location home;
        int points;
        TeamData(String name, String tag, UUID leader) {
            this.name=name; this.tag=tag; this.leader=leader; members.add(leader);
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        try {
            if (!getDataFolder().exists()) getDataFolder().mkdirs();
            db = DriverManager.getConnection("jdbc:sqlite:" + new File(getDataFolder(), "teams.db"));
            try (Statement s = db.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS teams (name TEXT PRIMARY KEY, tag TEXT NOT NULL, leader TEXT NOT NULL, points INTEGER NOT NULL DEFAULT 0, home_world TEXT, home_x REAL, home_y REAL, home_z REAL, home_yaw REAL, home_pitch REAL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS members (uuid TEXT PRIMARY KEY, team_name TEXT NOT NULL)");
            }
            loadTeams();
        } catch (Exception e) {
            getLogger().severe("Could not open teams database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this); return;
        }
        getServer().getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) updateDisplay(p);
        getLogger().info("GRANDS Teams enabled. Default team size: " + getConfig().getInt("default-max-members",4));
    }

    @Override public void onDisable() {
        saveAll();
        if (db != null) try { db.close(); } catch (SQLException ignored) {}
        for (Player p : Bukkit.getOnlinePlayers()) clearDisplay(p);
    }

    private void loadTeams() throws SQLException {
        try (Statement s=db.createStatement(); ResultSet r=s.executeQuery("SELECT * FROM teams")) {
            while(r.next()) {
                UUID leader=UUID.fromString(r.getString("leader"));
                TeamData t=new TeamData(r.getString("name"),r.getString("tag"),leader);
                t.points=r.getInt("points");
                String world=r.getString("home_world");
                if(world!=null) {
                    World w=Bukkit.getWorld(world);
                    if(w!=null) t.home=new Location(w,r.getDouble("home_x"),r.getDouble("home_y"),r.getDouble("home_z"),r.getFloat("home_yaw"),r.getFloat("home_pitch"));
                }
                teams.put(t.name.toLowerCase(Locale.ROOT),t);
            }
        }
        try(Statement s=db.createStatement(); ResultSet r=s.executeQuery("SELECT uuid,team_name FROM members")) {
            while(r.next()) {
                TeamData t=teams.get(r.getString("team_name").toLowerCase(Locale.ROOT));
                if(t!=null) t.members.add(UUID.fromString(r.getString("uuid")));
            }
        }
    }

    private void saveAll() {
        if(db==null) return;
        try {
            db.setAutoCommit(false);
            try(Statement s=db.createStatement()){s.executeUpdate("DELETE FROM members");s.executeUpdate("DELETE FROM teams");}
            try(PreparedStatement p=db.prepareStatement("INSERT INTO teams(name,tag,leader,points,home_world,home_x,home_y,home_z,home_yaw,home_pitch) VALUES(?,?,?,?,?,?,?,?,?,?)");
                PreparedStatement m=db.prepareStatement("INSERT INTO members(uuid,team_name) VALUES(?,?)")) {
                for(TeamData t:teams.values()){
                    p.setString(1,t.name);p.setString(2,t.tag);p.setString(3,t.leader.toString());p.setInt(4,t.points);
                    if(t.home==null){for(int i=5;i<=10;i++)p.setNull(i, i==5?Types.VARCHAR:Types.REAL);}
                    else {p.setString(5,t.home.getWorld().getName());p.setDouble(6,t.home.getX());p.setDouble(7,t.home.getY());p.setDouble(8,t.home.getZ());p.setFloat(9,t.home.getYaw());p.setFloat(10,t.home.getPitch());}
                    p.addBatch();
                    for(UUID u:t.members){m.setString(1,u.toString());m.setString(2,t.name);m.addBatch();}
                }
                p.executeBatch();m.executeBatch();
            }
            db.commit();db.setAutoCommit(true);
        } catch(SQLException e){getLogger().severe("Database save failed: "+e.getMessage());try{db.rollback();db.setAutoCommit(true);}catch(SQLException ignored){}}
    }

    private TeamData teamOf(UUID id){for(TeamData t:teams.values())if(t.members.contains(id))return t;return null;}
    private TeamData find(String name){return teams.get(name.toLowerCase(Locale.ROOT));}
    private void msg(CommandSender s,String text){s.sendMessage(Component.text("[GRANDS] ",NamedTextColor.GREEN).append(Component.text(text,NamedTextColor.WHITE)));}
    private String clean(String s){return s.replaceAll("[^A-Za-z0-9_]", "");}
    private void updateDisplay(Player p){
        clearDisplay(p); TeamData t=teamOf(p.getUniqueId()); if(t==null)return;
        String key=("gt_"+Integer.toHexString(t.name.toLowerCase(Locale.ROOT).hashCode())).substring(0,Math.min(15,("gt_"+Integer.toHexString(t.name.hashCode())).length()));
        Team st=scoreboard.getTeam(key); if(st==null)st=scoreboard.registerNewTeam(key);
        st.prefix(Component.text("["+t.tag+"] ",NamedTextColor.GREEN)); st.addEntry(p.getName());
        p.setScoreboard(scoreboard);
    }
    private void clearDisplay(Player p){for(Team st:scoreboard.getTeams())if(st.hasEntry(p.getName()))st.removeEntry(p.getName());}
    @EventHandler public void onJoin(PlayerJoinEvent e){updateDisplay(e.getPlayer());}
    @EventHandler public void onChat(AsyncChatEvent e){
        TeamData t=teamOf(e.getPlayer().getUniqueId());
        if(t!=null)e.renderer((source,displayName,message,viewer)->Component.text("["+t.tag+"] ",NamedTextColor.GREEN).append(displayName.color(NamedTextColor.WHITE)).append(Component.text(": ",NamedTextColor.GRAY)).append(message));
    }
    @EventHandler public void onDeath(PlayerDeathEvent e){
        Player dead=e.getEntity(), killer=dead.getKiller();
        if(killer==null)return; TeamData a=teamOf(killer.getUniqueId()), b=teamOf(dead.getUniqueId());
        if(a!=null && a!=b){a.points++;saveAll();}
    }
    private boolean protectedSpawn(Location l){
        if(!getConfig().getBoolean("spawn-protection.enabled",false))return false;
        String world=getConfig().getString("spawn-world","");
        if(world==null||world.isBlank()||!l.getWorld().getName().equals(world))return false;
        Location spawn=getConfig().getLocation("spawn-location");
        if(spawn==null)return false;
        double radius=getConfig().getDouble("spawn-protection.radius",32);
        return l.distanceSquared(spawn)<=radius*radius;
    }
    private boolean bypass(Player p){return p.hasPermission("grandsteams.admin");}
    @EventHandler public void onBreak(BlockBreakEvent e){if(protectedSpawn(e.getBlock().getLocation())&&!bypass(e.getPlayer())){e.setCancelled(true);msg(e.getPlayer(),"Spawn area is protected.");}}
    @EventHandler public void onPlace(BlockPlaceEvent e){if(protectedSpawn(e.getBlock().getLocation())&&!bypass(e.getPlayer())){e.setCancelled(true);msg(e.getPlayer(),"Spawn area is protected.");}}
    @EventHandler public void onInteract(PlayerInteractEvent e){if(e.getClickedBlock()!=null&&protectedSpawn(e.getClickedBlock().getLocation())&&!bypass(e.getPlayer())){e.setCancelled(true);msg(e.getPlayer(),"Spawn area is protected.");}}
    @EventHandler public void onDamage(EntityDamageByEntityEvent e){if(e.getEntity() instanceof Player victim&&e.getDamager() instanceof Player attacker&&protectedSpawn(victim.getLocation())&&!bypass(attacker))e.setCancelled(true);}

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] a){
        if(a.length==0){msg(sender,"/team create <name> <tag>, invite, accept, kick, leave, info, disband, sethome, home, top, setspawn");return true;}
        String sub=a[0].toLowerCase(Locale.ROOT);
        if(sub.equals("setspawn")){
            if(!(sender instanceof Player p)||!p.hasPermission("grandsteams.admin")){msg(sender,"Admin only.");return true;}
            getConfig().set("spawn-world",p.getWorld().getName());getConfig().set("spawn-location",p.getLocation());getConfig().set("spawn-protection.enabled",true);saveConfig();msg(sender,"Spawn protection enabled around this location.");return true;
        }
        if(sub.equals("top")){
            msg(sender,"Team leaderboard (points):");
            teams.values().stream().sorted(Comparator.comparingInt((TeamData t)->t.points).reversed()).limit(getConfig().getInt("top-limit",10)).forEach(t->msg(sender,t.name+" ["+t.tag+"] — "+t.points+" points"));
            return true;
        }
        if(!(sender instanceof Player p)){msg(sender,"This command is for players.");return true;}
        TeamData own=teamOf(p.getUniqueId());
        switch(sub){
            case "create" -> {
                if(own!=null){msg(p,"You are already in a team.");break;}
                if(a.length<3){msg(p,"Usage: /team create <name> <tag>");break;}
                String name=a[1],tag=clean(a[2]);
                if(!name.matches("[A-Za-z0-9_]{3,16}")||tag.isBlank()||tag.length()>getConfig().getInt("tag-max-length",10)||find(name)!=null){msg(p,"Invalid or already-used team name/tag.");break;}
                TeamData t=new TeamData(name,tag,p.getUniqueId());teams.put(name.toLowerCase(Locale.ROOT),t);saveAll();updateDisplay(p);msg(p,"Team "+name+" created. Maximum members: "+getConfig().getInt("default-max-members",4));}
            case "invite" -> {
                if(own==null||!own.leader.equals(p.getUniqueId())){msg(p,"Only your team leader can invite.");break;}
                if(a.length<2){msg(p,"Usage: /team invite <player>");break;}
                Player target=Bukkit.getPlayerExact(a[1]);if(target==null){msg(p,"Player must be online.");break;}
                if(teamOf(target.getUniqueId())!=null){msg(p,"That player already has a team.");break;}
                if(own.members.size()>=getConfig().getInt("default-max-members",4)){msg(p,"Your team is full (4 including leader).");break;}
                invites.put(target.getUniqueId(),own.name);msg(p,"Invitation sent to "+target.getName());msg(target,"You were invited to "+own.name+". Use /team accept.");}
            case "accept" -> {
                String invited=invites.remove(p.getUniqueId());TeamData t=invited==null?null:find(invited);
                if(t==null){msg(p,"No pending team invitation.");break;}
                if(teamOf(p.getUniqueId())!=null||t.members.size()>=getConfig().getInt("default-max-members",4)){msg(p,"Cannot join: team full or you already belong to a team.");break;}
                t.members.add(p.getUniqueId());saveAll();updateDisplay(p);msg(p,"Joined "+t.name+".");}
            case "kick" -> {
                if(own==null||!own.leader.equals(p.getUniqueId())||a.length<2){msg(p,"Usage: /team kick <player> (leader only)");break;}
                OfflinePlayer target=Bukkit.getOfflinePlayer(a[1]);if(!own.members.contains(target.getUniqueId())||target.getUniqueId().equals(own.leader)){msg(p,"That member cannot be kicked.");break;}
                own.members.remove(target.getUniqueId());Player online=target.getPlayer();if(online!=null){clearDisplay(online);msg(online,"You were removed from "+own.name+".");}saveAll();msg(p,"Member removed.");}
            case "leave" -> {
                if(own==null){msg(p,"You are not in a team.");break;}
                if(own.leader.equals(p.getUniqueId())){msg(p,"Leader must use /team disband or transfer leadership (not available yet).");break;}
                own.members.remove(p.getUniqueId());clearDisplay(p);saveAll();msg(p,"You left "+own.name+".");}
            case "disband" -> {
                if(own==null||!own.leader.equals(p.getUniqueId())){msg(p,"Only the leader can disband.");break;}
                for(UUID id:own.members){Player online=Bukkit.getPlayer(id);if(online!=null)clearDisplay(online);}
                teams.remove(own.name.toLowerCase(Locale.ROOT));saveAll();msg(p,"Team disbanded.");}
            case "info" -> {
                if(own==null){msg(p,"You are not in a team.");break;}
                msg(p,own.name+" ["+own.tag+"] | Members: "+own.members.size()+"/"+getConfig().getInt("default-max-members",4)+" | Points: "+own.points);
                for(UUID id:own.members){OfflinePlayer op=Bukkit.getOfflinePlayer(id);msg(p,(id.equals(own.leader)?"Leader: ":"Member: ")+op.getName());}}
            case "sethome" -> {
                if(own==null||!own.leader.equals(p.getUniqueId())){msg(p,"Only the team leader can set home.");break;}
                own.home=p.getLocation().clone();saveAll();msg(p,"Team home saved.");}
            case "home" -> {
                if(own==null||own.home==null){msg(p,"Your team has no home set.");break;}
                if(!own.home.getWorld().equals(p.getWorld())){p.teleport(own.home);msg(p,"Teleported to team home.");}
                else {p.teleport(own.home);msg(p,"Teleported to team home.");}}
            default -> msg(p,"Commands: create, invite, accept, kick, leave, info, disband, sethome, home, top");
        }
        return true;
    }
}