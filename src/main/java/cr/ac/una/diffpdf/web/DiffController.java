package cr.ac.una.diffpdf.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flipkart.zjsonpatch.JsonDiff;
import cr.ac.una.diffpdf.service.PdfService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/diff")
public class DiffController {

    private final ObjectMapper mapper = new ObjectMapper();
    private final PdfService pdfService;

    public DiffController(PdfService pdfService) {
        this.pdfService = pdfService;
    }

    @PostMapping(
            value = "/pdf",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "application/pdf")
    public ResponseEntity<byte[]> diffToPdf(
            @RequestPart("a") MultipartFile fileA,
            @RequestPart("b") MultipartFile fileB
    ) throws IOException {

        JsonNode a = mapper.readTree(fileA.getInputStream());
        JsonNode b = mapper.readTree(fileB.getInputStream());
        JsonNode patch = JsonDiff.asJson(a, b);

        byte[] pdf = pdfService.renderDiffPdf(a, b, patch);

        String ts = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String filename = "json-diff-" + ts + ".pdf";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + filename)
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }


    @PostMapping(
            value = "/json",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonNode> diffToJson(
            @RequestPart("a") MultipartFile fileA,
            @RequestPart("b") MultipartFile fileB
    ) throws IOException {

        JsonNode a = mapper.readTree(fileA.getInputStream());
        JsonNode b = mapper.readTree(fileB.getInputStream());

        // patch RFC 6902 (array de operaciones add/remove/replace/move/copy)
        JsonNode patch = JsonDiff.asJson(a, b);

        // Opcional: envolver en un objeto con resumen
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("totalChanges", patch.size());
        response.put("patch", patch);

        JsonNode body = mapper.valueToTree(response);
        return ResponseEntity.ok(body);
    }
}