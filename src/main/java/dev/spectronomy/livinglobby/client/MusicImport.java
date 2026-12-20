package dev.spectronomy.livinglobby.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * music from outside into OwnMusic's folder: files the player picks (copied in), and links (youtube, soundcloud,
 * whatever yt-dlp knows), fetched by yt-dlp and made ogg vorbis by ffmpeg. those two are the player's own when they're
 * on the PATH; else, once the player says yes, they come from their GitHub releases into livinglobby/tools, each
 * checked against the sha-256 GitHub gives for it: yt-dlp's, ffmpeg-static's ffmpeg (28 MB, every system), and
 * quickjs-ng's qjs (2 MB: yt-dlp needs a javascript runtime for youtube, and finds only deno by itself). one thing at
 * a time, on a thread of its own; the music corner shows how far it is and plays what came in
 */
final class MusicImport {
    enum Stage { NONE, ASKING, TOOLS, FETCHING, CONVERTING, DONE, FAILED }

    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean WINDOWS = Util.getPlatform() == Util.OS.WINDOWS, MAC = Util.getPlatform() == Util.OS.OSX;
    private static final boolean ARM = System.getProperty("os.arch", "").matches("aarch64|arm64");
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
    private static volatile Stage stage = Stage.NONE;
    private static volatile Component detail = Component.empty(); // what came in, or what went wrong
    private static volatile float progress = -1; // 0 to 1; -1: who knows
    private static volatile List<Asset> missing = List.of(); // the tools to download, once the player says yes
    private static volatile @Nullable String waiting; // the link that waits for that yes
    private static volatile @Nullable Process process;
    private static volatile boolean cancelled;
    private static volatile @Nullable Thread worker;
    private static volatile boolean picking; // the system's file picker is up

    private record Asset(String tool, String url, long size, String sha256, boolean gz) {}

    private record Fetched(@Nullable Path file, String error) {}

    private interface Task { void run() throws Exception; }

    static Stage stage() { return stage; }

    static Component detail() { return detail; }

    static float progress() { return progress; }

    /** the tools' download the player is asked about, in bytes */
    static long size() { return missing.stream().mapToLong(Asset::size).sum(); }

    /** something on its way (the tools, a link, the file picker) */
    static boolean busy() {
        Thread w = worker;
        return picking || w != null && w.isAlive();
    }

    // ---------------------------------------------------------------- files

    /** the system's file picker; what's picked is copied in. render thread */
    static void pick() {
        if (busy() || stage == Stage.ASKING) return;
        picking = true;
        //? if <26.3 {
        String title = Component.translatable("livinglobby.music.import.pick").getString();
        run(false, () -> { // tinyfd's blocks till it's closed: on the worker
            String picked;
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.PointerBuffer filters = stack.mallocPointer(2);
                filters.put(stack.UTF8("*.mp3")).put(stack.UTF8("*.ogg")).flip();
                picked = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(title, null, filters, "MP3, OGG", true);
            } finally {
                picking = false;
            }
            if (picked != null) add(Arrays.stream(picked.split("\\|")).filter(s -> !s.isBlank()).map(Path::of).toList());
        });
        //?} else {
        /*try { // 26.x has sdl's instead of tinyfd: it doesn't block, and answers on a thread of its own
            java.nio.ByteBuffer name = MemoryUtil.memUTF8("MP3, OGG"), pattern = MemoryUtil.memUTF8("mp3;ogg");
            org.lwjgl.sdl.SDL_DialogFileFilter.Buffer filters = org.lwjgl.sdl.SDL_DialogFileFilter.malloc(1);
            filters.get(0).name(name).pattern(pattern);
            org.lwjgl.sdl.SDL_DialogFileCallback[] answer = {null};
            answer[0] = org.lwjgl.sdl.SDL_DialogFileCallback.create((data, list, filter) -> {
                List<Path> files = new ArrayList<>();
                for (int i = 0; list != 0; i++) { // a list of c strings, null at its end; null for no list at all
                    long f = MemoryUtil.memGetAddress(list + (long) i * org.lwjgl.system.Pointer.POINTER_SIZE);
                    if (f == 0) break;
                    files.add(Path.of(MemoryUtil.memUTF8(f)));
                }
                Minecraft.getInstance().execute(() -> { // what sdl was given lives till it has answered
                    answer[0].free();
                    filters.free();
                    MemoryUtil.memFree(name);
                    MemoryUtil.memFree(pattern);
                    picking = false;
                    if (!files.isEmpty()) run(false, () -> add(files));
                });
            });
            org.lwjgl.sdl.SDLDialog.SDL_ShowOpenFileDialog(answer[0], 0, 0, filters, (java.nio.ByteBuffer) null, true);
        } catch (RuntimeException | LinkageError e) {
            picking = false;
            fail(Component.literal(String.valueOf(e.getMessage())));
        }
        *///?}
    }

    /** files dropped on the lobby's window. render thread */
    static void drop(List<Path> files) {
        if (!busy() && stage != Stage.ASKING && files.stream().anyMatch(OwnMusic::music)) run(false, () -> add(files));
    }

    /** copies the files into the folder (a name that's there gets a number) and plays the first. the worker's */
    static void add(List<Path> files) throws IOException {
        Path folder = OwnMusic.folder(), first = null;
        Files.createDirectories(folder);
        for (Path f : files) {
            if (!OwnMusic.music(f) || !Files.isRegularFile(f)) continue;
            Path to = f.toAbsolutePath().getParent().equals(folder.toAbsolutePath()) ? f : free(folder, f.getFileName().toString()); // picked from the folder itself: just play it
            if (to != f) Files.copy(f, to);
            if (first == null) first = to;
        }
        if (first == null) throw new Failure(Component.translatable("livinglobby.music.import.none"));
        added(first);
    }

    // ---------------------------------------------------------------- links

    /** a link: fetched and made a track, after the tools if they're not there yet (the player's asked first) */
    static void link(String url) {
        String u = url.trim();
        if (busy() || stage == Stage.ASKING) return;
        if (!u.matches("(?i)https?://[^\\s\"'<>`]+")) { // a link, nothing else (never an option for yt-dlp, no quotes for windows to misread)
            fail(Component.translatable("livinglobby.music.import.not_link"));
            return;
        }
        run(true, () -> {
            stage = Stage.FETCHING;
            List<Asset> need = need();
            if (need.isEmpty()) fetch(u);
            else {
                missing = need;
                waiting = u;
                stage = Stage.ASKING;
            }
        });
    }

    /** the player's yes to the tools: they come down, then the link that waited */
    static void agree() {
        String u = waiting;
        if (stage != Stage.ASKING || u == null) return;
        waiting = null;
        run(true, () -> {
            download(missing);
            fetch(u);
        });
    }

    /** no to the tools, or stop what's on its way */
    static void cancel() {
        waiting = null;
        cancelled = true;
        Process p = process;
        if (p != null) {
            p.descendants().forEach(ProcessHandle::destroyForcibly); // ffmpeg, under yt-dlp
            p.destroyForcibly();
        }
        if (!busy()) stage = Stage.NONE;
    }

    /** the tool's place: ours (livinglobby/tools) first, then the PATH's. null: neither */
    private static @Nullable Path find(String name) {
        String exe = WINDOWS ? name + ".exe" : name;
        Path own = tools().resolve(exe);
        if (Files.isRegularFile(own)) return own;
        for (String dir : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            try {
                Path p = Path.of(dir.trim()).resolve(exe);
                if (Files.isRegularFile(p) && Files.isExecutable(p)) return p;
            } catch (InvalidPathException ignored) {
            }
        }
        return null;
    }

    /** absolute: the tools run in it, and are handed paths (the game's folder may be ".") */
    static Path tools() { return Minecraft.getInstance().gameDirectory.toPath().resolve("livinglobby").resolve("tools").toAbsolutePath().normalize(); }

    /** what isn't there yet, from the latest GitHub releases */
    private static List<Asset> need() throws IOException, InterruptedException {
        List<Asset> need = new ArrayList<>();
        if (find("yt-dlp") == null)
            need.add(asset("yt-dlp", "yt-dlp/yt-dlp", WINDOWS ? (ARM ? "yt-dlp_arm64.exe" : "yt-dlp.exe") : MAC ? "yt-dlp_macos" : ARM ? "yt-dlp_linux_aarch64" : "yt-dlp_linux"));
        if (find("ffmpeg") == null)
            need.add(asset("ffmpeg", "eugeneware/ffmpeg-static", "ffmpeg-" + (WINDOWS ? "win32" : MAC ? "darwin" : "linux") + (ARM ? "-arm64" : "-x64") + ".gz"));
        if (find("deno") == null && find("qjs") == null && !(WINDOWS && ARM)) // no qjs for windows on arm: yt-dlp gets what it can without
            need.add(asset("qjs", "quickjs-ng/quickjs", WINDOWS ? "qjs-windows-x86_64.exe" : MAC ? (ARM ? "qjs-darwin-arm64" : "qjs-darwin-x86_64") : ARM ? "qjs-linux-aarch64" : "qjs-linux-x86_64"));
        return need;
    }

    private static Asset asset(String tool, String repo, String name) throws IOException, InterruptedException {
        HttpResponse<String> r = HTTP.send(get("https://api.github.com/repos/" + repo + "/releases/latest").header("Accept", "application/vnd.github+json").build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException("GitHub: " + repo + " " + r.statusCode());
        for (JsonElement e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("assets")) {
            JsonObject a = e.getAsJsonObject();
            if (!a.get("name").getAsString().equals(name)) continue;
            String digest = a.has("digest") && !a.get("digest").isJsonNull() ? a.get("digest").getAsString() : "";
            if (!digest.startsWith("sha256:")) throw new IOException(name + ": GitHub gives no checksum to check it by");
            return new Asset(tool, a.get("browser_download_url").getAsString(), a.get("size").getAsLong(), digest.substring(7), name.endsWith(".gz"));
        }
        throw new Failure(Component.translatable("livinglobby.music.import.no_tool", tool));
    }

    /** the tools into livinglobby/tools, each checked against its sha-256 before it's put there */
    private static void download(List<Asset> assets) throws Exception {
        stage = Stage.TOOLS;
        progress = 0;
        long total = Math.max(1, assets.stream().mapToLong(Asset::size).sum()), done = 0;
        Files.createDirectories(tools());
        for (Asset a : assets) {
            Path part = tools().resolve(a.tool + ".part"), exe = tools().resolve(WINDOWS ? a.tool + ".exe" : a.tool);
            try {
                HttpResponse<InputStream> r = HTTP.send(get(a.url).build(), HttpResponse.BodyHandlers.ofInputStream());
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
                    if (r.statusCode() != 200) throw new IOException(a.tool + ": " + r.statusCode());
                    byte[] buf = new byte[1 << 16];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        if (cancelled) throw new InterruptedException();
                        sha.update(buf, 0, n);
                        out.write(buf, 0, n);
                        progress = (float) ((done += n) / (double) total);
                    }
                }
                if (!HexFormat.of().formatHex(sha.digest()).equalsIgnoreCase(a.sha256)) throw new IOException(a.tool + ": the download doesn't match GitHub's checksum");
                if (a.gz) try (InputStream in = new GZIPInputStream(Files.newInputStream(part))) {
                    Files.copy(in, exe, StandardCopyOption.REPLACE_EXISTING);
                }
                else Files.move(part, exe, StandardCopyOption.REPLACE_EXISTING);
                if (!exe.toFile().setExecutable(true)) LOG.warn("[livinglobby] music: couldn't make {} executable", exe);
                LOG.info("[livinglobby] music: {} downloaded from {}", a.tool, a.url);
            } finally {
                Files.deleteIfExists(part);
            }
        }
    }

    /** yt-dlp fetches the link into tools/work, made ogg vorbis; then it's moved into the folder and plays */
    private static void fetch(String url) throws Exception {
        Path ytdlp = find("yt-dlp"), ffmpeg = find("ffmpeg"), work = tools().resolve("work");
        if (ytdlp == null || ffmpeg == null) throw new IOException("yt-dlp or ffmpeg isn't there");
        clear(work);
        Fetched f = ytdlp(ytdlp, ffmpeg, work, url);
        if (f.file == null && !f.error.isEmpty() && !cancelled && ytdlp.startsWith(tools())) { // sites change, yt-dlp keeps up: ours gets its update, once
            LOG.info("[livinglobby] music: yt-dlp failed ({}), updating it and trying again", f.error);
            stage = Stage.FETCHING;
            progress = -1;
            run(List.of(ytdlp.toString(), "--update"), line -> LOG.info("[livinglobby] yt-dlp: {}", line));
            clear(work);
            f = ytdlp(ytdlp, ffmpeg, work, url);
        }
        if (cancelled) throw new InterruptedException();
        if (f.file == null || !Files.isRegularFile(f.file)) throw f.error.isEmpty() ? new Failure(Component.translatable("livinglobby.music.import.nothing")) : new Failure(Component.literal(f.error));
        Files.createDirectories(OwnMusic.folder());
        Path to = free(OwnMusic.folder(), f.file.getFileName().toString());
        Files.move(f.file, to);
        clear(work);
        added(to);
    }

    private static Fetched ytdlp(Path ytdlp, Path ffmpeg, Path work, String url) throws Exception {
        List<String> cmd = new ArrayList<>(List.of(ytdlp.toString(), "--ignore-config", "--no-playlist", "--no-simulate", "--encoding", "utf-8", "--newline", "--progress",
                "--match-filter", "!is_live", "-f", "bestaudio/best", "-x", "--audio-format", "vorbis", "--audio-quality", "5",
                "--ffmpeg-location", ffmpeg.toString(), "-P", work.toString(), "-o", "%(title).80B.%(ext)s",
                "--progress-template", "download:LL %(progress.downloaded_bytes)s %(progress.total_bytes,progress.total_bytes_estimate)s",
                "--progress-template", "postprocess:LL_PP", "--print", "after_move:LL_FILE %(filepath)s"));
        Path qjs = find("qjs");
        if (qjs != null && find("deno") == null) cmd.addAll(List.of("--js-runtimes", "quickjs:" + qjs));
        cmd.addAll(List.of("--", url));
        stage = Stage.FETCHING;
        progress = -1;
        Path[] file = {null};
        String[] error = {""};
        run(cmd, line -> {
            if (line.startsWith("LL_FILE ")) file[0] = work.resolve(line.substring(8).trim());
            else if (line.startsWith("LL_PP")) {
                stage = Stage.CONVERTING;
                progress = -1;
            } else if (line.startsWith("LL ")) {
                String[] n = line.split(" ");
                try {
                    if (n.length == 3) progress = (float) Math.min(1, Double.parseDouble(n[1]) / Double.parseDouble(n[2]));
                } catch (NumberFormatException ignored) { // NA: no size known
                }
            } else {
                LOG.info("[livinglobby] yt-dlp: {}", line);
                if (line.startsWith("ERROR: ")) error[0] = line.substring(7);
            }
        });
        return new Fetched(file[0], error[0]);
    }

    /** runs a tool to its end, its output line by line (utf-8, stderr with it); cancel stops it */
    private static void run(List<String> cmd, java.util.function.Consumer<String> lines) throws Exception {
        Process p = new ProcessBuilder(cmd).directory(tools().toFile()).redirectErrorStream(true).start();
        process = p;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) lines.accept(line);
        } finally {
            if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroyForcibly();
            process = null;
        }
    }

    // ---------------------------------------------------------------- the rest

    /** in the folder now: it plays (render thread), and the corner says so */
    private static void added(Path file) {
        Minecraft.getInstance().execute(() -> {
            if (OwnMusic.play(file)) {
                detail = Component.literal(OwnMusic.title(file));
                stage = Stage.DONE;
            } else fail(Component.translatable("livinglobby.music.import.unplayable", file.getFileName().toString()));
        });
    }

    private static void fail(Component why) {
        detail = why;
        stage = Stage.FAILED;
    }

    /** the task on the worker; what goes wrong ends it as failed, a cancel as nothing at all */
    private static void run(boolean shows, Task task) {
        cancelled = false;
        if (shows) {
            stage = Stage.FETCHING;
            progress = -1;
        }
        Thread t = new Thread(() -> {
            try {
                task.run();
            } catch (Exception e) {
                if (cancelled || e instanceof InterruptedException) stage = Stage.NONE;
                else {
                    if (!(e instanceof Failure)) LOG.warn("[livinglobby] music: import failed", e);
                    fail(e instanceof Failure f ? f.why : Component.literal(String.valueOf(e.getMessage())));
                }
            }
        }, "Living Lobby music import");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private static HttpRequest.Builder get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).header("User-Agent", "LivingLobby-music-import");
    }

    /** the name in that folder, or with a number when it's taken: "tune (2).ogg" */
    private static Path free(Path dir, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name, ext = dot > 0 ? name.substring(dot) : "";
        Path p = dir.resolve(name);
        for (int i = 2; Files.exists(p); i++) p = dir.resolve(base + " (" + i + ")" + ext);
        return p;
    }

    /** tools/work's files gone (what a fetch broke off left there); nothing outside it */
    private static void clear(Path work) throws IOException {
        Files.createDirectories(work);
        try (Stream<Path> s = Files.list(work)) {
            for (Path p : s.toList()) if (Files.isRegularFile(p)) Files.deleteIfExists(p);
        }
    }

    /** a failure to show the player as it is */
    private static final class Failure extends IOException {
        final Component why;

        Failure(Component why) {
            super(why.getString());
            this.why = why;
        }
    }

    private MusicImport() {}
}
