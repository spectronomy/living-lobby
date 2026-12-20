package dev.spectronomy.livinglobby.client;

import com.mojang.logging.LogUtils;
import dev.spectronomy.livinglobby.mixin.ChatComponentAccessor;
import net.minecraft.Util;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.slf4j.Logger;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * where friends can reach the host's world: its address on each network this computer is on (the home network, and
 * a vpn like radmin, hamachi, zerotier or tailscale by its name), and the public address a tunnel mod (e4mc, world
 * host) put in the chat for copying. looking at the networks can take a moment, so it's done aside (refresh)
 */
final class Addresses {
    private static final Logger LOG = LogUtils.getLogger();
    // a domain (with a port or not), or an ip with a port: what a tunnel mod gives out
    private static final Pattern HOST = Pattern.compile("(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}(?::\\d{1,5})?|\\d{1,3}(?:\\.\\d{1,3}){3}:\\d{1,5}");
    private static final Pattern VIRTUAL = Pattern.compile("virtual|vmware|vbox|wsl|docker|default switch"); // a virtual machine's network: nobody there
    private static volatile List<Address> networks = List.of();

    record Address(Component label, String host) {}

    static void refresh() { CompletableFuture.runAsync(() -> networks = scan(), Util.backgroundExecutor()); }

    /** tunnels first, then vpns, then the home network */
    static List<Address> of(int port) {
        List<Address> out = new ArrayList<>(tunnels());
        for (Address a : networks) out.add(new Address(a.label, a.host + ":" + port));
        return out;
    }

    private static List<Address> scan() {
        List<Address> vpn = new ArrayList<>(), lan = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                String name = (n.getDisplayName() + " " + n.getName()).toLowerCase(Locale.ROOT);
                String vpnName = name.contains("radmin") ? "Radmin VPN" : name.contains("hamachi") ? "Hamachi"
                        : name.contains("zerotier") ? "ZeroTier" : name.contains("tailscale") ? "Tailscale" : null;
                if (vpnName == null && (n.isVirtual() || VIRTUAL.matcher(name).find())) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;
                    if (vpnName != null) vpn.add(new Address(Component.literal(vpnName), a.getHostAddress()));
                    else if (a.isSiteLocalAddress()) lan.add(new Address(Component.translatable("livinglobby.address.lan"), a.getHostAddress()));
                }
            }
        } catch (SocketException e) {
            LOG.warn("[livinglobby] can't list the networks: {}", e.getMessage());
        }
        vpn.addAll(lan);
        return vpn;
    }

    /** a copy-on-click address in the chat, newest first: e4mc puts its domain there once the world is open */
    private static List<Address> tunnels() {
        List<Address> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (GuiMessage m : ((ChatComponentAccessor) Minecraft.getInstance().gui.getChat()).livinglobby$messages())
            //? if <1.21.11 {
            m.content().visit((style, text) -> {
                ClickEvent c = style.getClickEvent();
                String copy = c != null && c.getAction() == ClickEvent.Action.COPY_TO_CLIPBOARD ? c.getValue() : null;
            //?} else {
            /*m.content().visit((style, text) -> {
                String copy = style.getClickEvent() instanceof ClickEvent.CopyToClipboard(String value) ? value : null;
            *///?}
                if (copy != null && HOST.matcher(copy).matches() && seen.add(copy)) {
                    String v = copy.toLowerCase(Locale.ROOT);
                    out.add(new Address(v.contains("e4mc") ? Component.literal("e4mc") : v.contains("world-host") || v.contains("worldhost")
                            ? Component.literal("World Host") : Component.translatable("livinglobby.address.online"), copy));
                }
                return Optional.empty();
            }, Style.EMPTY);
        return out;
    }
}
