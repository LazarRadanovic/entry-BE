package com.entry.billing.trial;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Normalized building address, so different spellings of one entrance match:
 * Cyrillic or Latin, with or without č/ć/š/ž/đ, "ul." / "ulica", "bul." / "bulevar", "12 A" / "12a",
 * and a missing entrance number counting as entrance 1. Result: {@code city|street|number|entrance}.
 */
public final class AddressKey {

    private static final Map<Character, String> CYRILLIC = Map.ofEntries(
            Map.entry('а', "a"), Map.entry('б', "b"), Map.entry('в', "v"), Map.entry('г', "g"),
            Map.entry('д', "d"), Map.entry('ђ', "dj"), Map.entry('е', "e"), Map.entry('ж', "z"),
            Map.entry('з', "z"), Map.entry('и', "i"), Map.entry('ј', "j"), Map.entry('к', "k"),
            Map.entry('л', "l"), Map.entry('љ', "lj"), Map.entry('м', "m"), Map.entry('н', "n"),
            Map.entry('њ', "nj"), Map.entry('о', "o"), Map.entry('п', "p"), Map.entry('р', "r"),
            Map.entry('с', "s"), Map.entry('т', "t"), Map.entry('ћ', "c"), Map.entry('у', "u"),
            Map.entry('ф', "f"), Map.entry('х', "h"), Map.entry('ц', "c"), Map.entry('ч', "c"),
            Map.entry('џ', "dz"), Map.entry('ш', "s"));

    /** Street-type words that people write or leave out. */
    private static final Set<String> DROP = Set.of("ul", "ulica");
    private static final Set<String> BOULEVARD = Set.of("bul", "blvd", "bulevar");
    private static final Set<String> NUMBER_WORDS = Set.of("br", "broj");
    private static final Set<String> ENTRANCE_WORDS = Set.of("ulaz", "ul");

    private AddressKey() {
    }

    public static String of(String street, String houseNumber, String entranceNumber, String city) {
        return String.join("|", words(city), streetName(street), number(houseNumber), entrance(entranceNumber));
    }

    static String streetName(String street) {
        return Arrays.stream(tokens(street))
                .filter(t -> !DROP.contains(t))
                .map(t -> BOULEVARD.contains(t) ? "bulevar" : t)
                .collect(Collectors.joining(" "));
    }

    static String words(String text) {
        return String.join(" ", tokens(text));
    }

    /** "12 A", "12-a", "br. 12a" -> "12a". */
    static String number(String number) {
        return Arrays.stream(tokens(number)).filter(t -> !NUMBER_WORDS.contains(t)).collect(Collectors.joining());
    }

    /** "Ulaz 03" -> "3"; empty -> "1". */
    static String entrance(String entrance) {
        String value = Arrays.stream(tokens(entrance)).filter(t -> !ENTRANCE_WORDS.contains(t))
                .collect(Collectors.joining()).replaceFirst("^0+(?=.)", "");
        return value.isEmpty() ? "1" : value;
    }

    private static String[] tokens(String text) {
        String latin = latin(text == null ? "" : text);
        String cleaned = latin.replaceAll("[^a-z0-9]+", " ").trim();
        return cleaned.isEmpty() ? new String[0] : cleaned.split(" ");
    }

    /** Lower-case ASCII: Serbian Cyrillic transliterated, đ -> dj, other accents removed. */
    static String latin(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (char c : lower.toCharArray()) {
            String mapped = CYRILLIC.get(c);
            if (mapped != null) {
                sb.append(mapped);
            } else if (c == 'đ') {
                sb.append("dj");
            } else {
                sb.append(c);
            }
        }
        return Normalizer.normalize(sb, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
