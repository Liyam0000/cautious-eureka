package fr.arnisgps.perf;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/** Fuseaux horaires de l'horloge du HUD (pur Java). Paris par défaut ; toute valeur ZoneId valide est acceptée en config. */
public final class TimeZones {
    public static final String DEFAULT = "Europe/Paris";
    public static final String[] PRESETS = {
            "Europe/Paris", "Europe/London", "Atlantic/Reykjavik", "America/New_York", "America/Toronto",
            "America/Los_Angeles", "Africa/Casablanca", "Asia/Dubai", "Asia/Tokyo", "Australia/Sydney", "UTC"
    };
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    private TimeZones() {}

    public static ZoneId parse(String zone) {
        try {
            return ZoneId.of(zone == null ? DEFAULT : zone.trim());
        } catch (DateTimeException e) {
            return ZoneId.of(DEFAULT);
        }
    }

    /** Fuseau suivant dans la liste (si le fuseau courant n'y est pas, on repart de Paris). */
    public static String next(String current) {
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].equalsIgnoreCase(current)) return PRESETS[(i + 1) % PRESETS.length];
        }
        return PRESETS[0];
    }

    /** "Europe/Paris" -> "Paris", "America/New_York" -> "New York". */
    public static String label(String zone) {
        String z = zone == null ? DEFAULT : zone;
        int i = z.lastIndexOf('/');
        return (i >= 0 ? z.substring(i + 1) : z).replace('_', ' ');
    }

    public static String time(String zone, Instant now) {
        return ZonedDateTime.ofInstant(now, parse(zone)).format(FMT);
    }
}
