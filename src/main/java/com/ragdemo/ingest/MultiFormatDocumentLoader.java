package com.ragdemo.ingest;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 多格式文档解析入口：扩展名与 Python loaders 对齐（txt/md/html/pdf/docx/xls/xlsx）。
 * <p>表格类内容（如 Excel）进入 {@link ParsedDocument#tables()}，由 {@link IngestService} 单独建块并写入 {@code rag_tables}。</p>
 */
@Component
public class MultiFormatDocumentLoader {

    private static final Set<String> TEXT = Set.of("txt");
    private static final Set<String> MARKDOWN = Set.of("md", "markdown");
    private static final Set<String> HTML = Set.of("html", "htm");
    private static final Set<String> PDF = Set.of("pdf");
    private static final Set<String> DOCX = Set.of("docx");
    private static final Set<String> XLSX = Set.of("xlsx", "xls");

    public record ParsedDocument(String mainText, List<TableText> tables) {}

    public record TableText(String markdownLikeRows) {}

    public boolean supports(Path path) {
        String ext = extension(path);
        return TEXT.contains(ext) || MARKDOWN.contains(ext) || HTML.contains(ext)
                || PDF.contains(ext) || DOCX.contains(ext) || XLSX.contains(ext);
    }

    public ParsedDocument load(Path path) throws Exception {
        String ext = extension(path);
        if (TEXT.contains(ext)) {
            return new ParsedDocument(TextClean.cleanDocumentBody(Files.readString(path)), List.of());
        }
        if (MARKDOWN.contains(ext)) {
            return new ParsedDocument(TextClean.cleanDocumentBody(Files.readString(path)), List.of());
        }
        if (HTML.contains(ext)) {
            var doc = Jsoup.parse(path.toFile(), "UTF-8");
            return new ParsedDocument(TextClean.cleanDocumentBody(doc.text()), List.of());
        }
        if (PDF.contains(ext)) {
            try (PDDocument doc = Loader.loadPDF(path.toFile())) {
                var stripper = new PDFTextStripper();
                String t = stripper.getText(doc);
                return new ParsedDocument(TextClean.cleanDocumentBody(t), List.of());
            }
        }
        if (DOCX.contains(ext)) {
            try (InputStream in = Files.newInputStream(path); XWPFDocument doc = new XWPFDocument(in)) {
                StringBuilder sb = new StringBuilder();
                for (XWPFParagraph p : doc.getParagraphs()) {
                    sb.append(p.getText()).append('\n');
                }
                return new ParsedDocument(TextClean.cleanDocumentBody(sb.toString()), List.of());
            }
        }
        if (XLSX.contains(ext)) {
            try (InputStream in = Files.newInputStream(path); Workbook wb = WorkbookFactory.create(in)) {
                List<TableText> tables = new ArrayList<>();
                StringBuilder all = new StringBuilder();
                DataFormatter fmt = new DataFormatter();
                for (int si = 0; si < wb.getNumberOfSheets(); si++) {
                    Sheet sheet = wb.getSheetAt(si);
                    StringBuilder md = new StringBuilder();
                    md.append("## Sheet: ").append(sheet.getSheetName()).append('\n');
                    for (Row row : sheet) {
                        List<String> cells = new ArrayList<>();
                        if (row == null) {
                            continue;
                        }
                        for (Cell cell : row) {
                            cells.add(fmt.formatCellValue(cell).trim());
                        }
                        if (cells.stream().anyMatch(s -> !s.isEmpty())) {
                            md.append(String.join("\t", cells)).append('\n');
                        }
                    }
                    String block = md.toString().trim();
                    if (!block.isBlank()) {
                        tables.add(new TableText(block));
                        all.append(block).append("\n\n");
                    }
                }
                return new ParsedDocument(TextClean.cleanDocumentBody(all.toString()), tables);
            }
        }
        throw new IllegalArgumentException("unsupported: " + path);
    }

    private static String extension(Path path) {
        String n = path.getFileName().toString();
        int dot = n.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
