package dev.spectronomy.livinglobby;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import dev.spectronomy.livinglobby.client.Voice;
import net.minecraft.locale.Language;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * simple voice chat's plugin (it finds it by the annotation, and only when it's installed): who talks, for the speaker
 * by their name in the lobby, and the lobby's group. nothing else touches this class, so the mod runs without the voice
 * chat
 */
@ForgeVoicechatPlugin
public final class VoicePlugin implements VoicechatPlugin {
    private static @Nullable VoicechatServerApi server; // while the voice chat's server runs
    private static @Nullable Group group; // the lobby's, once someone's in it
    private static boolean ticking;

    @Override
    public String getPluginId() {
        return LivingLobby.ID;
    }

    @Override
    public void registerEvents(EventRegistration events) {
        events.registerEvent(VoicechatServerStartedEvent.class, e -> server = e.getVoicechat());
        events.registerEvent(VoicechatServerStoppedEvent.class, e -> {
            server = null;
            group = null;
        });
        if (!ticking) {
            ticking = true;
            LivingLobby.onTick(s -> { if (s.getTickCount() % 20 == 0) group(s); });
        }
        if (!Platform.isClient()) return; // the speaker is drawn on the client only
        events.registerEvent(ClientReceiveSoundEvent.EntitySound.class, e -> Voice.heard(e.getEntityId()));
        // shortcut: a group's voice comes as a static sound whose id is the speaker's; a plugin's own channel never matches a player
        events.registerEvent(ClientReceiveSoundEvent.StaticSound.class, e -> Voice.heard(e.getId()));
        events.registerEvent(ClientSoundEvent.class, e -> Voice.spoke()); // fired only for what's really sent, not an open mic
    }

    /**
     * once a second: whoever's in the lobby and in no group of their own talks in one with everyone else there
     * (lobby.voiceGroup), heard clearly wherever the camera is, and still by whoever's near (an open group). out of the
     * lobby (the start, a rest stop's end), they're out of it, and the voice chat takes it away with the last of them
     */
    private static void group(MinecraftServer mc) {
        VoicechatServerApi api = server;
        if (api == null) return;
        List<ServerPlayer> in = Config.VOICE_GROUP.get() ? Lobby.players() : List.of();
        if (in.isEmpty() && group == null) return;
        for (ServerPlayer p : mc.getPlayerList().getPlayers()) {
            VoicechatConnection c = api.getConnectionOf(p.getUUID());
            if (c == null) continue;
            Group g = c.getGroup();
            if (in.contains(p)) {
                if (g != null) continue; // ours already, or one of their own: they keep that
                if (group == null) group = api.groupBuilder().setName(Language.getInstance().getOrDefault("livinglobby.voice.group", "Lobby"))
                        .setType(Group.Type.OPEN).setHidden(true).setPersistent(false).build(); // the host's language (a server's: english)
                c.setGroup(group);
            } else if (g != null && group != null && g.getId().equals(group.getId())) c.setGroup(null);
        }
        if (in.isEmpty()) group = null;
    }

    /** for the autotest: which group this player's voice is in, "lobby" for ours, "none", or why it can't tell */
    public static String groupOf(ServerPlayer p) {
        if (server == null) return "no voice server";
        VoicechatConnection c = server.getConnectionOf(p.getUUID());
        Group g = c == null ? null : c.getGroup();
        return c == null ? "no connection" : g == null ? "none" : group != null && g.getId().equals(group.getId()) ? "lobby" : g.getName();
    }
}
