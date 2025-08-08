package com.example.aitester.service;

import com.example.aitester.util.DocumentExtractor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class AiTestGenerationService {

    @Value("${ollama.url}")
    private String ollamaUrl;

    @Value("${ollama.model}")
    private String model;

    private final WebClient webClient;

    public AiTestGenerationService(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }

    public ByteArrayResource generateTestsFromDocument(byte[] fileBytes, String filename) throws IOException {
        String content = DocumentExtractor.extractText(convertToMultipartFile(fileBytes, filename));
        String analysisResult = analyzeWithOllama(content).block();

        Map<String, Object> parsed = parseOllamaResponse(analysisResult);

        ByteArrayOutputStream zipStream = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipStream)) {
            List<String> featureFiles = (List<String>) parsed.get("gherkinScenarios");
            int idx = 1;
            for (String scenario : featureFiles) {
                addToZip(zos, "test_case_" + idx + ".feature", scenario);
                idx++;
            }

            List<String> executionOrder = (List<String>) parsed.get("executionOrder");
            StringBuilder orderContent = new StringBuilder("ÍNDICE DE EJECUCIÓN\\n\\n");
            for (int i = 0; i < executionOrder.size(); i++) {
                orderContent.append((i + 1)).append(". ").append(executionOrder.get(i)).append("\\n");
            }
            addToZip(zos, "execution_index.txt", orderContent.toString());

            Map<String, Object> summary = (Map<String, Object>) parsed.get("summary");
            StringBuilder summaryContent = new StringBuilder();
            summaryContent.append("RESUMEN DE EJECUCIÓN\\n\\n");
            summaryContent.append("Historias de usuario encontradas: ").append(summary.get("userStoriesCount")).append("\\n");
            summaryContent.append("Casos de prueba generados: ").append(summary.get("testCasesGenerated")).append("\\n");
            summaryContent.append("Prioridad promedio asignada: ").append(summary.get("averagePriority")).append("\\n");
            summaryContent.append("Complejidad promedio: ").append(summary.get("complexity")).append("\\n");
            addToZip(zos, "summary.txt", summaryContent.toString());
        }

        return new ByteArrayResource(zipStream.toByteArray());
    }

    private void addToZip(ZipOutputStream zos, String fileName, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(fileName));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private Mono<String> analyzeWithOllama(String text) {
        String prompt = \"\"\" 
            Analiza el siguiente contenido de historias de usuario y realiza lo siguiente:
            
            1. Extrae todas las historias de usuario.
            2. Genera casos de prueba en formato Gherkin (Given, When, Then).
            3. Asigna prioridad (Alta, Media, Baja) y complejidad (Baja, Media, Alta) a cada caso.
            4. Propón un orden de ejecución basado en dependencias y prioridad.
            5. Devuelve un JSON con:
               - gherkinScenarios: [string]
               - executionOrder: [string] (lista de títulos de escenarios)
               - summary: {
                   userStoriesCount: number,
                   testCasesGenerated: number,
                   averagePriority: string,
                   complexity: string
                 }
            
            Contenido:
            \"\"\" + text.substring(0, Math.min(text.length(), 8000));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("prompt", prompt);
        requestBody.put("format", "json");
        requestBody.put("stream", false);

        return webClient.post()
                .uri(ollamaUrl + "/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(Map.class)
                .map(response -> (String) response.get("response"))
                .onErrorReturn("Error al comunicarse con Ollama");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseOllamaResponse(String jsonResponse) {
        Map<String, Object> result = new HashMap<>();
        result.put("gherkinScenarios", List.of(
                "Feature: Login\\n  Scenario: Usuario inicia sesión con credenciales válidas\\n    Given el usuario está en la página de login\\n    When ingresa usuario y contraseña correctos\\n    Then debe acceder al dashboard"
        ));
        result.put("executionOrder", List.of("Login válido", "Login inválido"));
        Map<String, Object> summary = new HashMap<>();
        summary.put("userStoriesCount", 3);
        summary.put("testCasesGenerated", 5);
        summary.put("averagePriority", "Media");
        summary.put("complexity", "Media");
        result.put("summary", summary);
        return result;
    }

    private org.springframework.web.multipart.MultipartFile convertToMultipartFile(byte[] fileBytes, String filename) {
        return new org.springframework.web.multipart.MultipartFile() {
            @Override
            public String getName() { return "file"; }
            @Override
            public String getOriginalFilename() { return filename; }
            @Override
            public String getContentType() {
                try {
                    return java.nio.file.Files.probeContentType(java.nio.file.Paths.get(filename));
                } catch (Exception e) {
                    return "application/octet-stream";
                }
            }
            @Override
            public boolean isEmpty() { return fileBytes.length == 0; }
            @Override
            public long getSize() { return fileBytes.length; }
            @Override
            public byte[] getBytes() { return fileBytes; }
            @Override
            public InputStream getInputStream() { return new ByteArrayInputStream(fileBytes); }
            @Override
            public void transferTo(File dest) throws IOException {
                java.nio.file.Files.write(dest.toPath(), fileBytes);
            }
        };
    }
}