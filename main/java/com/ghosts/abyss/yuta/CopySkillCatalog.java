package com.ghosts.abyss.yuta;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

/** Explicit allowlist: no domains, passive identity traits or generic physical attacks. */
public final class CopySkillCatalog {
    public record Skill(int id, String name, int cost, int cooldown) {
        public String displayName() { return name.startsWith("jujutsu.") || name.startsWith("entity.") ? Component.translatable(name).getString() : name; }
    }
    private static final Map<Integer,List<Skill>> SKILLS = new HashMap<>();
    private static final Map<String,int[]> NPCS = new HashMap<>();
    private CopySkillCatalog() {}
    private static void add(int ct, int slot, String name, int cost, int cd) {
        if (slot < 3 || slot >= 20) throw new IllegalArgumentException("Invalid Copy slot");
        SKILLS.computeIfAbsent(ct, k -> new ArrayList<>()).add(new Skill(ct*100+slot,name,cost,cd));
    }
    private static void n(int ct, String... ids) { for (String id : ids) NPCS.put(id,new int[]{ct}); }
    static {
        add(1,5,"Dismantle",100,80); add(1,6,"Cleave",200,100); add(1,7,"Divine Flame",500,350);
        add(1,11,"jujutsu.technique.dismantle1",100,80); add(1,12,"jujutsu.technique.dismantle2",100,80); add(1,13,"jujutsu.technique.dismantle3",100,80);
        add(2,6,"Blue",200,100); add(2,7,"Red",500,250); add(2,15,"Hollow Purple",1000,400);
        add(3,5,"jujutsu.technique.explode",400,200); add(3,6,"jujutsu.technique.get_crushed",250,150); add(3,7,"jujutsu.technique.crumble_away",500,250); add(3,8,"jujutsu.technique.dont_move",150,100); add(3,9,"jujutsu.technique.blast_away",300,150);
        add(4,5,"jujutsu.technique.flame_fire",180,100); add(4,6,"jujutsu.technique.flame_fire2",120,100); add(4,7,"jujutsu.technique.ember_insects",150,100); add(4,8,"jujutsu.technique.flame_fire3",150,100); add(4,9,"jujutsu.technique.flame_fire4",500,250); add(4,15,"jujutsu.technique.meteor",1250,400);
        add(8,5,"jujutsu.technique.dagon1",100,80); add(8,6,"jujutsu.technique.dagon2",150,100); add(8,7,"jujutsu.technique.dagon3",150,100); add(8,9,"jujutsu.technique.dagon5",250,150);
        add(9,5,"jujutsu.technique.shoot",500,200);
        add(10,5,"jujutsu.technique.choso1",120,80); add(10,6,"jujutsu.technique.choso2",25,60); add(10,7,"jujutsu.technique.choso3",200,100); add(10,8,"jujutsu.technique.choso4",100,80); add(10,16,"jujutsu.technique.choso6",400,200);
        add(11,15,"jujutsu.technique.bird_strike",200,150);
        add(12,5,"Granite Blast",200,100); add(12,6,"Multiple Granite Blast",300,150); add(12,7,"Rapid Granite Blast",100,80); add(12,8,"Discharge Punch",80,80);
        add(13,10,"jujutsu.technique.nanami2",400,200);
        add(14,5,"jujutsu.technique.hanami1",120,100); add(14,6,"jujutsu.technique.hanami2",80,80); add(14,10,"jujutsu.technique.hanami10",500,250);
        add(15,5,"jujutsu.technique.idle_transfiguration",100,100); add(15,6,"entity.jujutsucraft.entity_mahito_hand_3",100,100); add(15,7,"jujutsu.technique.mahito7",25,60);
        add(19,7,"jujutsu.technique.top_speed",300,150); add(19,10,"jujutsu.technique.air_explode",125,100);
        add(22,5,"jujutsu.technique.jinichi5",100,80); add(22,7,"jujutsu.technique.jinichi7",500,250); add(22,8,"jujutsu.technique.jinichi8",200,100); add(22,10,"jujutsu.technique.jinichi10",800,300);
        add(23,5,"jujutsu.technique.cockroach1",100,80); add(23,6,"jujutsu.technique.cockroach2",150,100); add(23,7,"jujutsu.technique.cockroach3",250,150);
        add(24,5,"jujutsu.technique.uraume_5",50,80); add(24,6,"jujutsu.technique.uraume_6",120,100); add(24,8,"jujutsu.technique.uraume_8",250,150); add(24,9,"jujutsu.technique.uraume_9",300,150);
        add(28,15,"Jacob's Ladder",0,350);
        add(32,5,"jujutsu.technique.chojuro1",120,100); add(32,9,"jujutsu.technique.chojuro2",350,180);
        add(34,6,"jujutsu.technique.kugisaki2",100,100);
        add(36,5,"jujutsu.technique.nishimiya1",50,80); add(36,6,"jujutsu.technique.nishimiya2",120,100); add(36,10,"jujutsu.technique.nishimiya3",400,200);
        add(38,10,"jujutsu.technique.uro10",200,120);
        add(39,9,"jujutsu.technique.yorozu10",25,80); add(39,12,"jujutsu.technique.yorozu8",400,200); add(39,15,"entity.jujutsucraft.true_sphere",1500,400);
        add(40,5,"jujutsu.technique.ino1",150,100); add(40,8,"jujutsu.technique.ino4",800,300);
        add(41,5,"jujutsu.technique.kaori2",75,80); add(41,10,"jujutsu.technique.kaori1",150,100);
        add(44,10,"entity.jujutsucraft.car",200,100); add(44,11,"entity.jujutsucraft.truck",300,150); add(44,15,"entity.jujutsucraft.entity_house",600,250);
        add(46,10,"entity.jujutsucraft.entity_eye_ranta",250,150);
        add(47,5,"jujutsu.technique.crystal1",100,80); add(47,6,"jujutsu.technique.crystal2",50,80); add(47,7,"jujutsu.technique.crystal3",100,80); add(47,8,"jujutsu.technique.crystal4",400,200); add(47,9,"jujutsu.technique.crystal5",300,150); add(47,10,"jujutsu.technique.crystal6",100,80); add(47,15,"jujutsu.technique.crystal7",500,250);
        n(1,"sukuna","sukuna_fushiguro","sukuna_perfect"); n(2,"gojo_satoru","gojo_satoru_school_days"); n(3,"inumaki_toge"); n(4,"jogo"); n(8,"dagon"); n(9,"tsukumo_yuki"); n(10,"choso","eso","kechizu"); n(11,"mei_mei"); n(12,"ishigori_ryu"); n(13,"nanami_kento"); n(14,"hanami"); n(15,"mahito"); n(19,"zenin_naoya","zenin_naoya_cursed_spirit"); n(24,"uraume"); n(28,"kurusu_hana"); n(34,"nobara_kugisaki"); n(38,"uro_takako"); n(39,"yorozu"); n(40,"ino_takuma"); n(44,"reggie_star");
    }
    public static List<Skill> skills(int ct) { return SKILLS.getOrDefault(ct,List.of()); }
    public static boolean knows(ServerPlayer p, int id) {
        var list = YutaTechniqueRegistry.getList(p);
        for (int i=0;i<list.size();i++) if (list.getCompound(i).getDouble("skill")==id) return true;
        return false;
    }
    public static List<Skill> missing(ServerPlayer p, int ct) { return skills(ct).stream().filter(s -> !knows(p,s.id())).toList(); }
    public static int[] techniques(LivingEntity victim) {
        if (victim instanceof Player player) return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> new int[]{(int)v.PlayerCurseTechnique,(int)v.PlayerCurseTechnique2}).orElse(new int[0]);
        var id=ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        return id!=null && id.getNamespace().equals("jujutsucraft") ? NPCS.getOrDefault(id.getPath(),new int[0]) : new int[0];
    }
}
