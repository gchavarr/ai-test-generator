package com.example.aitester.controller;

import com.example.aitester.service.AiTestGenerationService;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/test")
public class FileUploadController {

    private final AiTestGenerationService testGenerationService;

    public FileUploadController(AiTestGenerationService testGenerationService) {
        this.testGenerationService = testGenerationService;
    }

    @PostMapping("/generate")
    public ResponseEntity<Resource> generateTests(@RequestParam("file") MultipartFile file) {
        try {
            byte[] fileBytes = file.getBytes();
            var zipResource = testGenerationService.generateTestsFromDocument(fileBytes, file.getOriginalFilename());

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=generated_tests.zip");
            headers.add(HttpHeaders.CONTENT_TYPE, "application/zip");

            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(zipResource);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).build();
        }
    }
}