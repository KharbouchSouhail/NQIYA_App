package ma.nqiya.ai;

import java.util.Locale;

/**
 * Photo understanding used as a trust gate. Verdicts are always computed on the server;
 * anything the client claims about a photo is ignored.
 */
public interface AiVisionService {

    /** Checks that a BEFORE photo really shows a mess, and drafts a title/description for it. */
    BeforeAnalysis analyzeBefore(byte[] image, String mimeType, String language);

    /** Checks that the AFTER photo shows the same place as the BEFORE photo and that it is now clean. */
    AfterVerdict verifyAfter(byte[] before, String beforeMime, byte[] after, String afterMime, String language);

    default BeforeAnalysis analyzeBefore(byte[] image, String mimeType) {
        return analyzeBefore(image, mimeType, "fr");
    }

    default AfterVerdict verifyAfter(byte[] before, String beforeMime, byte[] after, String afterMime) {
        return verifyAfter(before, beforeMime, after, afterMime, "fr");
    }

    /** Below this the model is guessing, and a guess must not pay out coins. */
    double MIN_CONFIDENCE = 0.6;

    /** Model output is untrusted: free text is cleaned and bounded, enums are forced to known values. */
    record BeforeAnalysis(boolean isMess, String title, String description, String dirtLevel, String wasteType,
                          String reason, boolean anomalySuspected, String anomalyReason, double anomalyConfidence,
                          Integer kgLow, Integer kgHigh) {

        /** Convenience for providers that do not report anomalies or weights. */
        public BeforeAnalysis(boolean isMess, String title, String description, String dirtLevel, String wasteType,
                              String reason) {
            this(isMess, title, description, dirtLevel, wasteType, reason, false, null, 0, null, null);
        }

        public BeforeAnalysis {
            title = sanitizeText(title, 80);
            description = sanitizeText(description, 400);
            dirtLevel = dirtLevel != null && dirtLevel.matches("LOW|MEDIUM|HIGH") ? dirtLevel : "MEDIUM";
            wasteType = sanitizeText(wasteType, 60);
            reason = sanitizeText(reason, 300);
            anomalyReason = sanitizeText(anomalyReason, 200);
            anomalyConfidence = Double.isFinite(anomalyConfidence) ? Math.clamp(anomalyConfidence, 0, 1) : 0;
            kgLow = clampKg(kgLow);
            kgHigh = clampKg(kgHigh);
            if (kgLow != null && kgHigh != null && kgLow > kgHigh) {
                int swap = kgLow;
                kgLow = kgHigh;
                kgHigh = swap;
            }
        }

        private static Integer clampKg(Integer kg) {
            return kg == null ? null : Math.clamp(kg, 0, 5000);
        }
    }

    record AfterVerdict(boolean samePlace, boolean clean, double confidence, String reason) {

        public AfterVerdict {
            confidence = Double.isFinite(confidence) ? Math.clamp(confidence, 0, 1) : 0;
            reason = sanitizeText(reason, 300);
        }

        public boolean passed() {
            return samePlace && clean && confidence >= MIN_CONFIDENCE;
        }
    }

    /** Strips control and formatting characters (incl. bidi overrides) and truncates. */
    static String sanitizeText(String s, int max) {
        if (s == null) {
            return "";
        }
        String c = s.replaceAll("[\\p{Cc}\\p{Cf}]", " ").replaceAll("\\s+", " ").trim();
        return c.length() <= max ? c : c.substring(0, max);
    }

    /** Maps a UI language code to the language name used in prompts. Unknown codes fall back to French. */
    static String languageName(String code) {
        String c = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
        return switch (c) {
            case "ar", "arabic" -> "Arabic";
            case "en", "english" -> "English";
            default -> "French";
        };
    }
}
