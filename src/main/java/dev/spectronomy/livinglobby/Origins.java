package dev.spectronomy.livinglobby;

import com.cyberday1.neoorigins.api.origin.OriginLayer;
import com.cyberday1.neoorigins.attachment.OriginAttachments;
import com.cyberday1.neoorigins.attachment.PlayerOriginData;
import com.cyberday1.neoorigins.data.LayerDataManager;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * neo origins' pick, at the first login: its screen opens over the lobby, and the start waits till everyone's made it
 * (Lobby.refused). touched only when neo origins is there (Lobby.ORIGINS)
 */
final class Origins {
    /** whoever of these still has a layer to pick, null: nobody */
    static @Nullable ServerPlayer picking(List<ServerPlayer> players) {
        for (ServerPlayer p : players) if (!picked(p)) return p;
        return null;
    }

    /**
     * neo origins' own word: it marks the pick done once the last layer's chosen, or skipped, or given (its config).
     * without that, one for every layer its screen would ask (not hidden, not off, with origins in it), as after /origin set
     */
    private static boolean picked(ServerPlayer p) {
        try {
            PlayerOriginData d = p.getData(OriginAttachments.originData());
            if (d.isHadAllOrigins()) return true;
            for (OriginLayer l : LayerDataManager.INSTANCE.getSortedLayers())
                if (l.enabled() && !l.hidden() && !l.origins().isEmpty() && !d.hasOriginForLayer(l.id())) return false;
            return true;
        } catch (RuntimeException | LinkageError e) { // another version of it: that's no reason to hold the start up
            return true;
        }
    }

    private Origins() {}
}
