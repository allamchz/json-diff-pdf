package cr.ac.una.diffpdf.service;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class PdfService {

    private final ObjectMapper mapper = new ObjectMapper();

    public byte[] renderDiffPdf(JsonNode a, JsonNode b, JsonNode patch) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 48, 48);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font h1 = new Font(Font.HELVETICA, 16, Font.BOLD);
            Font normal = new Font(Font.HELVETICA, 10);
            Font mono = new Font(Font.COURIER, 9);
            Font bold = new Font(Font.HELVETICA, 10, Font.BOLD);

            Paragraph title = new Paragraph("Diferencias entre JSON A y JSON B", h1);
            title.setSpacingAfter(10f);
            doc.add(title);

            doc.add(new Paragraph("Generado: " + LocalDateTime.now(), normal));
            doc.add(new Paragraph("Total de cambios: " + patch.size(), normal));
            doc.add(Chunk.NEWLINE);

            Map<String, Integer> counts = countOps(patch);
            doc.add(new Paragraph(
                    "add: " + counts.getOrDefault("add", 0) +
                    "   remove: " + counts.getOrDefault("remove", 0) +
                    "   replace: " + counts.getOrDefault("replace", 0) +
                    "   move: " + counts.getOrDefault("move", 0) +
                    "   copy: " + counts.getOrDefault("copy", 0),
                    normal));
            doc.add(Chunk.NEWLINE);

            PdfPTable table = new PdfPTable(new float[]{5, 10, 30, 25, 25});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            addHeader(table, "#");
            addHeader(table, "op");
            addHeader(table, "path");
            addHeader(table, "valor antiguo (A)");
            addHeader(table, "valor nuevo (B)");

            for (int i = 0; i < patch.size(); i++) {
                JsonNode opNode = patch.get(i);
                String type = opNode.path("op").asText();
                String path = opNode.path("path").asText();

                JsonNode oldVal = missingIfNull(a.at(safePointer(path)));
                JsonNode newVal = missingIfNull(b.at(safePointer(path)));

                // casos especiales según tipo de operación
                if ("move".equals(type) || "copy".equals(type)) {
                    String from = opNode.path("from").asText();
                    oldVal = missingIfNull(a.at(safePointer(from)));
                }
                if ("add".equals(type)) {
                    newVal = missingIfNull(opNode.get("value"));
                }
                if ("remove".equals(type)) {
                    oldVal = missingIfNull(a.at(safePointer(path)));
                    newVal = MissingNode.getInstance();
                }
                if ("replace".equals(type)) {
                    oldVal = missingIfNull(a.at(safePointer(path)));
                    JsonNode valueNode = opNode.get("value");
                    newVal = missingIfNull(valueNode != null ? valueNode : b.at(safePointer(path)));
                }

                // color por tipo de operacion
                Color rowColor = colorFor(type);

                addCell(table, String.valueOf(i + 1), normal, rowColor);
                addCell(table, type, bold, rowColor);
                addCell(table, path, mono, rowColor);
                addCell(table, pretty(oldVal), mono, rowColor);
                addCell(table, pretty(newVal), mono, rowColor);
            }

            doc.add(table);



            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("No se pudo generar el PDF", e);
        }
    }

    private String safePointer(String pointer) {
        try {
            JsonPointer.compile(pointer);
            return pointer;
        } catch (IllegalArgumentException ex) {
            return "/"; // fallback
        }
    }

    private Map<String, Integer> countOps(JsonNode patch) {
        Map<String, Integer> m = new HashMap<>();
        for (JsonNode n : patch) {
            String op = n.path("op").asText("?");
            m.put(op, m.getOrDefault(op, 0) + 1);
        }
        return m;
    }

    private void addHeader(PdfPTable t, String text) {
        Font f = new Font(Font.HELVETICA, 10, Font.BOLD);
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setGrayFill(0.92f);
        c.setPadding(6f);
        t.addCell(c);
    }

    private void addCell(PdfPTable t, String text, Font f, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, f));
        c.setPadding(5f);
        if (bg != null) {
            c.setBackgroundColor(bg);
        }
        t.addCell(c);
    }

    private String pretty(JsonNode n) {
        try {
            if (n == null || n.isMissingNode()) return "—";
            if (n.isValueNode()) return n.asText();
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(n);
        } catch (Exception e) {
            return String.valueOf(n);
        }
    }

    private JsonNode missingIfNull(JsonNode n) {
        return n == null ? MissingNode.getInstance() : n;
    }

    private Color colorFor(String op) {
        // Colores suaves para cada tipo de operación
        return switch (op) {
            case "add" -> new Color(198, 239, 206);      // verde claro
            case "remove" -> new Color(255, 199, 206);   // rojo claro
            case "replace" -> new Color(255, 235, 156);  // amarillo
            case "move" -> new Color(221, 235, 247);     // azul claro
            case "copy" -> new Color(226, 239, 218);     // verde azulado claro
            default -> null;
        };
    }
}
