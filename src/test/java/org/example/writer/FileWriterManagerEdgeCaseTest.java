package org.example.writer;

import org.example.model.ApiResponseRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FileWriterManagerEdgeCaseTest {

    private final File testCsvFile = new File("edge_empty.csv");
    private final File testJsonFile = new File("edge_empty.json");

    @AfterEach
    public void tearDown() {
        if (testCsvFile.exists()) testCsvFile.delete();
        if (testJsonFile.exists()) testJsonFile.delete();
    }

    @Test
    public void testWriteEmptyCsv() throws Exception {
        // Формат CSV, но передаём пустой список строк → файл либо не создаётся, либо пуст
        FileWriterManager writer = new FileWriterManager("csv", testCsvFile, null);
        writer.writeToCsv(Collections.emptyList());

        if (testCsvFile.exists()) {
            String content = new String(Files.readAllBytes(testCsvFile.toPath()));
            assertTrue(content.isEmpty(), "При пустом списке CSV должен быть пустым");
        }
    }

    @Test
    public void testWriteMultipleJsonEntries() throws Exception {
        // Формат JSON, пишем две записи подряд, потом «закрываем» массив
        FileWriterManager writer = new FileWriterManager("json", null, testJsonFile);

        ObjectMapper mapper = new ObjectMapper();
        ObjectNode node1 = mapper.createObjectNode();
        node1.put("field", "value1");
        ApiResponseRecord r1 = new ApiResponseRecord("svc", LocalDateTime.now().toString(), node1);
        writer.writeToJson(r1);

        ObjectNode node2 = mapper.createObjectNode();
        node2.put("field", "value2");
        ApiResponseRecord r2 = new ApiResponseRecord("svc", LocalDateTime.now().toString(), node2);
        writer.writeToJson(r2);

        // Промежуточно файл должен начинаться с "[{"
        String interim = new String(Files.readAllBytes(testJsonFile.toPath()));
        assertTrue(interim.startsWith("[{"), "JSON должен начинаться с '[{'");

        writer.closeJson();
        String content = new String(Files.readAllBytes(testJsonFile.toPath())).trim();
        assertTrue(content.startsWith("["), "JSON должен начинаться с '['");
        assertTrue(content.endsWith("]"), "JSON должен заканчиваться ']'");

        assertTrue(content.contains("\"field\":\"value1\""), "Должен быть первый объект");
        assertTrue(content.contains("\"field\":\"value2\""), "Должен быть второй объект");
    }

    @Test
    public void testWriteJsonWithoutEntries() throws Exception {
        // Формат JSON, вызываем closeJson() сразу, без writeToJson
        FileWriterManager writer = new FileWriterManager("json", null, testJsonFile);
        writer.closeJson();
        String content = new String(Files.readAllBytes(testJsonFile.toPath())).trim();
        assertEquals("[]", content, "Если не было записей, JSON должен быть '[]'");
    }

    @Test
    public void testFormatBothWithNullFiles() {
        // Формат “both”, но оба файла null → IllegalArgumentException
        assertThrows(IllegalArgumentException.class, () -> {
            new FileWriterManager("both", null, null);
        });
    }
}