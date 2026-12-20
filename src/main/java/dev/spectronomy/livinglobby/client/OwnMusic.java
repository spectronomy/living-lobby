package dev.spectronomy.livinglobby.client;

import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.livinglobby.LivingLobby;
import dev.spectronomy.livinglobby.Sounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

/**
 * the player's own music: the .ogg (vorbis) and .mp3 files in livinglobby/music, in the game's folder, play in the
 * lobby alongside the game's (MusicImport puts them there from a file or a link). each player hears their own; with
 * none there, the lobby's music is what it always was. mixin/SoundManagerMixin hands them out as the lobby's music
 * event, mixin/SoundBufferLibraryMixin reads them off the disk. a track is livinglobby:own/<its file's name in hex>,
 * so any name works and nothing else can be asked for
 */
public final class OwnMusic {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String OWN = "own/";
    private static final Map<Path, Checked> CHECKED = new HashMap<>();
    private static volatile List<Path> tracks = List.of();
    private static @Nullable WeighedSoundEvents localEvent, originalEvent, mixedEvent;
    private static long next = Long.MIN_VALUE; // when the folder may be read again
    private static volatile @Nullable Path wanted; // one just imported, played next whatever the draw
    private static long wantedUntil;
    private static boolean skipToOriginal;

    private record Checked(long changed, boolean ok) {}

    public static Path folder() { return Minecraft.getInstance().gameDirectory.toPath().resolve("livinglobby").resolve("music"); }

    /** Include the original event, so resource packs keep their songs and weights. Rebuild on folder or pack changes. */
    public static synchronized @Nullable WeighedSoundEvents event(ResourceLocation id, @Nullable WeighedSoundEvents original) {
        if (!id.equals(Sounds.MUSIC) || scan().isEmpty()) return original;
        if (skipToOriginal && original != null && original.getWeight() > 0) return original;
        Path w = wanted;
        if (w != null && tracks.contains(w)) return events(List.of(w));
        if (original == null) return localEvent;
        if (mixedEvent == null || original != originalEvent) {
            mixedEvent = events(List.of());
            mixedEvent.addSound(original);
            mixedEvent.addSound(localEvent);
            originalEvent = original;
        }
        return mixedEvent;
    }

    /** the files that play, read again at most once a second */
    static synchronized List<Path> scan() {
        long now = Util.getMillis();
        if (now < next) return tracks;
        next = now + 1000;
        List<Path> found;
        try (Stream<Path> s = Files.list(folder())) {
            found = s.filter(p -> music(p) && Files.isRegularFile(p)).sorted().filter(OwnMusic::playable).toList();
        } catch (IOException | UncheckedIOException e) {
            found = List.of(); // no folder yet: no music of their own
        }
        if (found.equals(tracks)) return tracks;
        originalEvent = mixedEvent = null;
        localEvent = found.isEmpty() ? null : events(found);
        return tracks = found;
    }

    private static WeighedSoundEvents events(List<Path> files) {
        //? if <26.4 {
        WeighedSoundEvents w = new WeighedSoundEvents(Sounds.MUSIC, null);
        //?} else
        /*WeighedSoundEvents w = new WeighedSoundEvents(null);*/
        for (Path f : files) {
            var id = LivingLobby.id(OWN + HexFormat.of().formatHex(f.getFileName().toString().getBytes(StandardCharsets.UTF_8)));
            //? if <1.21
            /*w.addSound(new Sound(id.toString(),*/
            //? if >=1.21
            w.addSound(new Sound(id,
                    ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16));
        }
        return w;
    }

    /** what the lobby plays by its name: .ogg or .mp3 */
    static boolean music(Path p) { return music(p.getFileName().toString()); }

    private static boolean music(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.length() > 4 && (n.endsWith(".ogg") || n.endsWith(".mp3"));
    }

    private static LoopingAudioStream.AudioStreamProvider decoder(Path p) {
        return p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3") ? Mp3Stream::new : JOrbisAudioStream::new;
    }

    /** an ogg that isn't vorbis (opus, say) or an mp3 that isn't mpeg-1 wouldn't play: read once, again when the file changes */
    private static boolean playable(Path p) {
        long changed;
        try {
            changed = Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return false;
        }
        Checked c = CHECKED.get(p);
        if (c == null || c.changed != changed) {
            boolean ok;
            try (InputStream in = Files.newInputStream(p); AudioStream s = decoder(p).create(in)) {
                ok = s.getFormat().getSampleRate() > 0;
            } catch (Exception e) {
                ok = false;
                LOG.warn("[livinglobby] music: {} doesn't play (ogg vorbis and mpeg-1 mp3 do), left out ({})", p.getFileName(), e.getMessage());
            }
            CHECKED.put(p, c = new Checked(changed, ok));
        }
        return c.ok;
    }

    /** while the lobby shows: music that turns up in the folder takes over at once, and the game's comes back when it's all gone */
    static void follow() {
        Path w = wanted;
        if (w != null && (Util.getMillis() > wantedUntil || w.getFileName().toString().equals(fileName(CueCamera.track())))) wanted = null;
        List<Path> was = tracks;
        List<Path> now = scan();
        if (now == was) return;
        if (was.isEmpty() && !now.isEmpty()) play(now.get(0));
        else {
            String playing = fileName(CueCamera.track());
            if (playing != null && now.stream().noneMatch(f -> f.getFileName().toString().equals(playing))) nextTrack();
        }
    }

    /** A manual skip ends the import preview, even if its first frame has just started. */
    static boolean nextTrack() {
        wanted = null;
        skipToOriginal = scan().size() == 1 && name(CueCamera.track()) != null;
        try {
            return CueCamera.nextTrack();
        } finally {
            skipToOriginal = false;
        }
    }

    /** this one of the player's tracks at once (one just imported); false: it doesn't play. render thread */
    static boolean play(Path file) {
        synchronized (OwnMusic.class) {
            next = Long.MIN_VALUE; // the folder again, now
            if (!scan().contains(file)) return false;
        }
        wanted = file;
        wantedUntil = Util.getMillis() + 3000;
        CueCamera.nextTrack();
        return true;
    }

    /** a file's name without its .ogg or .mp3 */
    static String title(Path file) { return title(file.getFileName().toString()); }

    private static String title(String n) {
        return music(n) ? n.substring(0, n.length() - 4) : n;
    }

    /** the file a sound of ours stands for, as the sound engine asks for it (livinglobby:sounds/own/<hex>.ogg); only one that plays */
    public static @Nullable Path file(ResourceLocation path) {
        String p = path.getPath();
        if (!path.getNamespace().equals(LivingLobby.ID) || !p.startsWith("sounds/" + OWN) || !p.endsWith(".ogg")) return null;
        String name = decode(p.substring(("sounds/" + OWN).length(), p.length() - 4));
        for (Path t : tracks) if (t.getFileName().toString().equals(name)) return t;
        return null;
    }

    /** the file read as the game reads its own music, on the io threads */
    public static AudioStream stream(Path file, boolean looping) {
        try {
            InputStream in = Files.newInputStream(file);
            try {
                return looping ? new LoopingAudioStream(decoder(file), in) : decoder(file).create(in);
            } catch (IOException e) {
                in.close();
                throw e;
            }
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

    /** what the music corner calls a track of ours: its file's name, without the .ogg or .mp3. null for any other */
    static @Nullable String name(@Nullable ResourceLocation track) {
        String n = fileName(track);
        return n == null ? null : title(n);
    }

    private static @Nullable String fileName(@Nullable ResourceLocation track) {
        if (track == null || !track.getNamespace().equals(LivingLobby.ID) || !track.getPath().startsWith(OWN)) return null;
        return decode(track.getPath().substring(OWN.length()));
    }

    private static @Nullable String decode(String hex) {
        try {
            return new String(HexFormat.of().parseHex(hex), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private OwnMusic() {}
}
