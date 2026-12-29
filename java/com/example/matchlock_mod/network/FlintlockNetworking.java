package com.example.matchlock_mod.network;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public class FlintlockNetworking {
    public static final Identifier C2S_SHOOT = new Identifier(MatchlockMod.MOD_ID, "pistol_shoot");
    public static final Identifier C2S_RELOAD = new Identifier(MatchlockMod.MOD_ID, "pistol_reload");
    public static final Identifier C2S_INSPECT = new Identifier(MatchlockMod.MOD_ID, "pistol_inspect");
    public static final Identifier S2C_RECOIL = new Identifier(MatchlockMod.MOD_ID, "pistol_recoil");

    public static void registerC2SPackets() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_SHOOT, (server, player, handler, buf, responseSender) ->
            server.execute(() -> {
                if (MatchlockMod.isHoldingMusket(player)) {
                    return;
                }
                ItemStack mainHand = player.getMainHandStack();
                if (mainHand.getItem() instanceof RepeatingFlintlockPistolItem pistol) {
                    pistol.handleShootInput(player.getServerWorld(), player);
                }
            })
        );

        ServerPlayNetworking.registerGlobalReceiver(C2S_RELOAD, (server, player, handler, buf, responseSender) ->
            server.execute(() -> {
                if (MatchlockMod.isHoldingMusket(player)) {
                    return;
                }
                ItemStack mainHand = player.getMainHandStack();
                if (mainHand.getItem() instanceof RepeatingFlintlockPistolItem pistol) {
                    pistol.handleReloadInput(player.getServerWorld(), player);
                }
            })
        );

        ServerPlayNetworking.registerGlobalReceiver(C2S_INSPECT, (server, player, handler, buf, responseSender) ->
            server.execute(() -> {
                if (MatchlockMod.isHoldingMusket(player)) {
                    return;
                }
                ItemStack mainHand = player.getMainHandStack();
                if (mainHand.getItem() instanceof RepeatingFlintlockPistolItem pistol) {
                    pistol.handleInspectInput(player.getServerWorld(), player);
                }
            })
        );
    }

    public static void sendRecoilPacket(ServerPlayerEntity player, float pitchKick, float yawKick) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeFloat(pitchKick);
        buf.writeFloat(yawKick);
        ServerPlayNetworking.send(player, S2C_RECOIL, buf);
    }
}
