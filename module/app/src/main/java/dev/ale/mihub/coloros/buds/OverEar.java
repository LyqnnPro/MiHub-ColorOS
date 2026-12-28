package dev.ale.mihub.coloros.buds;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Headphones worn over the ears. Most of them give Android the same device class as earbuds, so only the name of the model tells them apart.
 * Unknown names are not guessed.
 */
public final class OverEar {
    private static final Pattern IN_EAR = Pattern.compile(".*(buds|earbud|earphone|in-ear|airdots|freeclip|true wireless|\\btws?\\b).*");
    private static final Pattern MODELS = Pattern.compile("(.*\\b)?("
            + "airpods max|headphones?|headset|neckband"
            + "|soundcore (life q|q|space (one|q)|vortex)[0-9]*i?|life q[0-9]+i?|space (one|q45)"
            + "|wh-[a-z0-9]+|(bose )?(qc ?|quietcomfort )[0-9]+|bose (nc )?700"
            + "|beats (studio|solo)( ?[0-9]+| pro)?|(jbl )?(tune ?|live ?)[4-7][0-9]{2}(bt|nc|btnc)?"
            + "|momentum [234]|accentum( plus)?|hd [0-9]{3} ?(bt|se)|(marshall )?(major|monitor) (ii|iii|iv|v)"
            + "|sonoflow|edifier w8[0-9]{2}(bt|nb)?"
            + ")\\b.*");

    private OverEar() { }

    public static boolean is(String name) {
        if (name == null) return false;
        String n = name.trim().toLowerCase(Locale.ROOT);
        // The one over-ear model of a family that is called buds.
        return n.contains("freebuds studio") || MODELS.matcher(n).matches() && !IN_EAR.matcher(n).matches();
    }
}
