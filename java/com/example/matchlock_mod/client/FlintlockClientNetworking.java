package com.example.matchlock_mod.client;

import com.example.matchlock_mod.network.FlintlockNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

public final class FlintlockClientNetworking {
    private FlintlockClientNetworking() {
    }

    public static void registerS2CPackets() {
        ClientPlayNetworking.registerGlobalReceiver(FlintlockNetworking.S2C_RECOIL, (client, handler, buf, responseSender) -> {
            float pitchKick = buf.readFloat();
            float yawKick = buf.readFloat();
            client.execute(() -> {
                if (client.player != null) {
                    client.player.setPitch(client.player.getPitch() - pitchKick);
                    client.player.setYaw(client.player.getYaw() + yawKick);
                }
            });
        });
    }

    public static void sendShootPacket() {
        ClientPlayNetworking.send(FlintlockNetworking.C2S_SHOOT, PacketByteBufs.empty());
    }

    public static void sendReloadPacket() {
        ClientPlayNetworking.send(FlintlockNetworking.C2S_RELOAD, PacketByteBufs.empty());
    }

    public static void sendInspectPacket() {
        ClientPlayNetworking.send(FlintlockNetworking.C2S_INSPECT, PacketByteBufs.empty());
    }
}
