package dev.spectronomy.livinglobby;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * teammates side by side in the lobby (Lobby.teams): who goes where. each team gathers where its first one along the
 * arc stands, everyone else keeps their order. pure, so the autotest checks it (selfCheck)
 */
public final class Teams {
    /** a step: whoever's at this index goes to this place */
    record Move(int who, String to) {}

    /**
     * places: everyone's place along the arc, left to right; teams: theirs, in the same order (null: none). the moves,
     * one at a time so nobody ever shares a place, through spare (a free place). none when it's right already
     */
    static List<Move> moves(List<String> places, List<@Nullable String> teams, String spare) {
        int n = places.size();
        int[] group = new int[n];
        Map<String, Integer> first = new HashMap<>();
        for (int i = 0; i < n; i++) {
            String t = teams.get(i);
            int at = i;
            group[i] = t == null ? i : first.computeIfAbsent(t, k -> at);
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i -> group[i]).thenComparingInt(i -> i));
        String[] want = new String[n], now = places.toArray(new String[0]);
        Map<String, Integer> wanting = new HashMap<>();
        for (int k = 0; k < n; k++) {
            want[order.get(k)] = places.get(k);
            wanting.put(places.get(k), order.get(k));
        }
        List<Move> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (now[i].equals(want[i])) continue;
            // round its cycle: out of the way, each one into the place just left, and it into the last
            String hole = now[i];
            out.add(new Move(i, spare));
            now[i] = spare;
            for (int j = wanting.get(hole); j != i; j = wanting.get(hole)) {
                out.add(new Move(j, hole));
                String was = now[j];
                now[j] = hole;
                hole = was;
            }
            out.add(new Move(i, want[i]));
            now[i] = want[i];
        }
        return out;
    }

    /** the autotest's: the moves never put two in one place, and end with each team together, in the right order */
    public static boolean selfCheck() {
        if (!run(List.of("a", "b", "c", "d"), new String[]{"x", null, "y", "x"}, List.of("a", "c", "d", "b"))) return false;
        if (!run(List.of("a", "b"), new String[]{null, null}, List.of("a", "b"))) return false;
        Random r = new Random(7);
        for (int round = 0; round < 200; round++) {
            int n = 1 + r.nextInt(8);
            List<String> places = new ArrayList<>();
            String[] teams = new String[n];
            for (int i = 0; i < n; i++) {
                places.add("p" + i);
                teams[i] = r.nextInt(3) == 0 ? null : "t" + r.nextInt(3);
            }
            if (!run(places, teams, null)) return false;
        }
        return true;
    }

    /** plays the moves out; end: who should be where at the end (null: each team in one run, wherever) */
    private static boolean run(List<String> places, String[] teams, @Nullable List<String> end) {
        Map<String, Integer> at = new HashMap<>();
        String[] now = places.toArray(new String[0]);
        for (int i = 0; i < now.length; i++) at.put(now[i], i);
        for (Move m : moves(places, java.util.Arrays.asList(teams), "spare")) {
            if (at.containsKey(m.to())) return false; // someone's there
            at.remove(now[m.who()]);
            at.put(m.to(), m.who());
            now[m.who()] = m.to();
        }
        if (end != null) return java.util.Arrays.asList(now).equals(end);
        String[] line = new String[places.size()];
        for (int i = 0; i < now.length; i++) {
            int k = places.indexOf(now[i]);
            if (k < 0) return false; // left on the spare
            line[k] = teams[i] == null ? "-" + i : teams[i];
        }
        List<String> seen = new ArrayList<>();
        for (int k = 0; k < line.length; k++) {
            if (k > 0 && line[k].equals(line[k - 1])) continue;
            if (seen.contains(line[k])) return false; // a team in two bits
            seen.add(line[k]);
        }
        return true;
    }

    private Teams() {}
}
