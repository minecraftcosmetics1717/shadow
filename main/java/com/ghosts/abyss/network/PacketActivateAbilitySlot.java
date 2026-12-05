package com.ghosts.abyss.network;

import com.ghosts.abyss.ability.ExactAbilitySlots;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/** The wire format is unchanged: technique ID, selection ID, press/release. */
public class PacketActivateAbilitySlot {
    private final int selectValue;
    private final int targetCT;
    private final boolean press;

    public PacketActivateAbilitySlot(int selectValue, int targetCT, boolean press) {
        this.selectValue = selectValue;
        this.targetCT = targetCT;
        this.press = press;
    }
    public PacketActivateAbilitySlot(FriendlyByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readBoolean());
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(selectValue);
        buf.writeInt(targetCT);
        buf.writeBoolean(press);
    }
    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> ExactAbilitySlots.activate(ctx.getSender(), targetCT, selectValue, press));
        ctx.setPacketHandled(true);
    }
}
