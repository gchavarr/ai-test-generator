package com.example.aitester.util;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class DocumentExtractor {

    public static String extractText(MultipartFile file) throws IOException {
        String fileName = file.getOriginalFilename();
        String extension = "";
        if (fileName != null && fileName.contains(".")) {
            extension = fileName.substring(fileName.lastIndexOf(".")).toLowerCase();
        }

        try (InputStream input = file.getInputStream()) {
            return switch (extension) {
                case ".pdf" -> extractPdfText(input);
                case ".docx" -> extractDocxText(input);
                case ".xlsx" -> extractXlsxText(input);
                default -> throw new IllegalArgumentException("Formato no soportado: " + extension);
            };
        }
    }

    private static String extractPdfText(InputStream input) throws IOException {
        StringBuilder text = new StringBuilder();
        try (PDDocument doc = PDDocument.load(input)) {
            PDFTextStripper stripper = new PDFTextStripper();
            text.append(stripper.getText(doc));
        }
        return text.toString();
    }

    private static String extractDocxText(InputStream input) throws IOException {
        StringBuilder text = new StringBuilder();
        try (XWPFDocument doc = new XWPFDocument(input)) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                text.append(p.getText()).append("\\n");
            }
            doc.getTables().forEach(table -> {
                table.getRows().forEach(row -> {
                    row.getTableCells().forEach(cell -> {
                        text.append(cell.getText()).append("\\t");
                    });
                    text.append("\\n");
                });
            });
        }
        return text.toString();
    }

    private static String extractXlsxText(InputStream input) throws IOException {
        StringBuilder text = new StringBuilder();
        try (XSSFWorkbook workbook = new XSSFWorkbook(input)) {
            for (Sheet sheet : workbook) {
                for (Row row : sheet) {
                    for (Cell cell : row) {
                        text.append(cell.toString()).append("\\t");
                    }
                    text.append("\\n");
                }
            }
        }
        return text.toString();
    }
}