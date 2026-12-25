package ma.nqiya.org;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ma.nqiya.org.OrganizationService.RseReport;
import org.springframework.stereotype.Service;

/**
 * Minimal hand-written PDF writer for the RSE report, so no dependency is added.
 * Standard Type1 fonts only: the report is generated in French because WinAnsi cannot render Arabic.
 */
@Service
public class RsePdfService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withLocale(Locale.FRANCE).withZone(ZoneId.of("Africa/Casablanca"));

    public byte[] render(RseReport r) {
        List<String> lines = new ArrayList<>();
        lines.add("Rapport d'impact RSE");
        lines.add("");
        lines.add("Organisation : " + r.organizationName());
        lines.add("Ville : " + capitalise(r.organizationCity()));
        lines.add("Periode : du " + DATE.format(r.from()) + " au " + DATE.format(r.to()));
        lines.add("Genere le : " + DATE.format(r.generatedAt()));
        lines.add("");
        lines.add("Chiffres cles");
        lines.add("Membres de l'organisation : " + r.memberCount());
        lines.add("Missions sponsorisees : " + r.missions());
        lines.add("Cleanups verifies : " + r.cleanups());
        lines.add("Participations benevoles : " + r.volunteers());
        lines.add("Heures de benevolat (plafonnees) : " + decimal(r.volunteerHours()) + " h");
        lines.add("Dechets estimes (fourchette IA) : " + decimal(r.kgLow()) + " - " + decimal(r.kgHigh()) + " kg");
        lines.add("Quartiers touches : " + r.neighborhoods());
        lines.add("");
        lines.add("Methode");
        lines.add("- Chiffres calcules uniquement a partir des missions terminees et verifiees par photo.");
        lines.add("- Les poids sont une estimation de l'IA, affiches sous forme de fourchette : ce ne sont pas des mesures.");
        lines.add("- Les heures sont plafonnees a 8 h par mission pour eviter les valeurs aberrantes.");
        lines.add("- Les donnees de demonstration sont exclues de ce rapport.");
        lines.add("");
        lines.add("NQIYA - plateforme citoyenne de nettoyage au Maroc.");
        return pdf(lines);
    }

    private static String capitalise(String s) {
        return s == null || s.isBlank() ? "-" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String decimal(double value) {
        return String.format(Locale.FRANCE, "%.1f", value);
    }

    /** Builds a multi-page text-only PDF. */
    private byte[] pdf(List<String> lines) {
        int perPage = 34;
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += perPage) {
            pages.add(lines.subList(i, Math.min(lines.size(), i + perPage)));
        }
        if (pages.isEmpty()) {
            pages.add(List.of("Rapport d'impact RSE"));
        }

        // Object layout: 1 catalog, 2 pages, 3..(2+n) pages, 3+n font regular, 4+n font bold, then contents.
        int pageCount = pages.size();
        int fontRegular = 3 + pageCount;
        int fontBold = 4 + pageCount;
        int firstContent = 5 + pageCount;

        List<byte[]> objects = new ArrayList<>();
        objects.add(bytes("<< /Type /Catalog /Pages 2 0 R >>"));

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            kids.append(firstContent + i).append(" 0 R ");
        }
        objects.add(bytes("<< /Type /Pages /Kids [" + kids + "] /Count " + pageCount + " >>"));

        for (int i = 0; i < pageCount; i++) {
            objects.add(bytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 "
                    + fontRegular + " 0 R /F2 " + fontBold + " 0 R >> >> /Contents "
                    + (firstContent + i) + " 0 R >>"));
        }
        objects.add(bytes("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"));
        objects.add(bytes("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>"));

        for (int i = 0; i < pageCount; i++) {
            String stream = content(pages.get(i), i == 0);
            objects.add(bytes("<< /Length " + stream.getBytes(StandardCharsets.ISO_8859_1).length
                    + " >>\nstream\n" + stream + "\nendstream"));
        }

        StringBuilder out = new StringBuilder();
        out.append("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        int offset = out.toString().getBytes(StandardCharsets.ISO_8859_1).length;
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(offset);
            String obj = (i + 1) + " 0 obj\n" + new String(objects.get(i), StandardCharsets.ISO_8859_1)
                    + "\nendobj\n";
            out.append(obj);
            offset += obj.getBytes(StandardCharsets.ISO_8859_1).length;
        }
        int xref = offset;
        out.append("xref\n0 ").append(objects.size() + 1).append("\n");
        out.append("0000000000 65535 f \n");
        for (int off : offsets) {
            out.append(String.format(Locale.ROOT, "%010d 00000 n \n", off));
        }
        out.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        return out.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String content(List<String> lines, boolean firstPage) {
        StringBuilder sb = new StringBuilder();
        int y = 790;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isEmpty()) {
                y -= 12;
                continue;
            }
            boolean title = firstPage && i == 0;
            boolean heading = line.equals("Chiffres cles") || line.equals("Methode");
            String font = title || heading ? "F2" : "F1";
            int size = title ? 20 : heading ? 13 : 11;
            sb.append("BT /").append(font).append(' ').append(size).append(" Tf 50 ").append(y)
                    .append(" Td (").append(escape(line)).append(") Tj ET\n");
            y -= title ? 30 : 18;
            if (y < 60) {
                break;
            }
        }
        if (firstPage) {
            sb.append("BT /F1 8 Tf 50 40 Td (NQIYA - estimations, pas des mesures) Tj ET\n");
        }
        return sb.toString();
    }

    private static String escape(String text) {
        String latin = new String(text.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.ISO_8859_1);
        return latin.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                .replace("\r", " ").replace("\n", " ");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }
}
