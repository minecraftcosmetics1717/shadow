package com.ghosts.abyss.network;

import com.ghosts.abyss.KeybindConfig;
import com.ghosts.abyss.ability.ExactAbilitySlots;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Keep the existing packet and NBT slot layout; store server-resolved registry identity alongside it. */
public class PacketSaveKeybinds {
    private final KeybindConfig.Ability[] slots;
    public PacketSaveKeybinds(KeybindConfig.Ability[] slots) { this.slots = slots; }
    public static PacketSaveKeybinds decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > 8) throw new IllegalArgumentException("Invalid ability slot count");
        KeybindConfig.Ability[] slots = new KeybindConfig.Ability[count];
        for (int i = 0; i < count; ++i) {
            int ct = buf.readInt();
            int sel = buf.readInt();
            String name = buf.readUtf();
            slots[i] = (ct >= -1 && sel >= 0) ? new KeybindConfig.Ability(ct, sel, name) : KeybindConfig.Ability.UNBOUND;
        }
        return new PacketSaveKeybinds(slots);
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(slots.length);
        for (KeybindConfig.Ability a : slots) {
            buf.writeInt(a.ct());
            buf.writeInt(a.selectValue());
            buf.writeUtf(a.displayName());
        }
    }
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        ServerPlayer player = context.getSender();
        if (player != null) context.enqueueWork(() -> {
            ListTag old = player.getPersistentData().getList("jujutsuslop_keybinds", Tag.TAG_COMPOUND);
            ListTag list = new ListTag();
            for (int i = 0; i < Math.min(8, slots.length); i++) {
                var a = slots[i];
                CompoundTag tag = new CompoundTag();
                tag.putInt("ct", a.ct());
                tag.putInt("select", a.selectValue());
                tag.putString("name", a.displayName());
                if ((a.ct() == 5 && a.selectValue() >= 100) || (a.ct() == 18 && a.selectValue() >= 1000)) {
                    // Closing/reopening the GUI must not silently retarget existing bindings.
                    CompoundTag prev = i < old.size() ? old.getCompound(i) : new CompoundTag();
                    String identity = prev.getInt("ct") == a.ct() && prev.getInt("select") == a.selectValue()
                            && prev.getString("name").equals(a.displayName()) ? prev.getString("abyss_binding_identity") : "";
                    if (identity.isEmpty()) identity = ExactAbilitySlots.identityForName(player, a.ct(), a.displayName());
                    tag.putString("abyss_binding_identity", identity == null ? "unresolved" : identity);
                }
                list.add(tag);
            }
            player.getPersistentData().put("jujutsuslop_keybinds", list);
        });
        context.setPacketHandled(true);
    }
}
