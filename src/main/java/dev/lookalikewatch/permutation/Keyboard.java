package dev.lookalikewatch.permutation;

import java.util.Map;

/** QWERTY neighbours (letters and digits only; same row plus the rows directly above/below). */
final class Keyboard {

    private static final Map<Character, String> QWERTY_NEIGHBOURS = Map.ofEntries(
            Map.entry('1', "2q"), Map.entry('2', "13wq"), Map.entry('3', "24ew"), Map.entry('4', "35re"),
            Map.entry('5', "46tr"), Map.entry('6', "57yt"), Map.entry('7', "68uy"), Map.entry('8', "79iu"),
            Map.entry('9', "80oi"), Map.entry('0', "9po"),
            Map.entry('q', "12wa"), Map.entry('w', "23qeas"), Map.entry('e', "34wrsd"), Map.entry('r', "45etdf"),
            Map.entry('t', "56ryfg"), Map.entry('y', "67tugh"), Map.entry('u', "78yihj"), Map.entry('i', "89uojk"),
            Map.entry('o', "90ipkl"), Map.entry('p', "0ol"),
            Map.entry('a', "qwsz"), Map.entry('s', "weadzx"), Map.entry('d', "ersfxc"), Map.entry('f', "rtdgcv"),
            Map.entry('g', "tyfhvb"), Map.entry('h', "yugjbn"), Map.entry('j', "uihknm"), Map.entry('k', "iojlm"),
            Map.entry('l', "opk"),
            Map.entry('z', "asx"), Map.entry('x', "zsdc"), Map.entry('c', "xdfv"), Map.entry('v', "cfgb"),
            Map.entry('b', "vghn"), Map.entry('n', "bhjm"), Map.entry('m', "njk"));

    private Keyboard() {
    }

    static String neighbours(char c) {
        return QWERTY_NEIGHBOURS.getOrDefault(c, "");
    }
}
