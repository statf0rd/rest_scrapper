package org.example.writer;

import org.example.model.ApiResponseRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FileWriterManagerTest {

    private final File testCsvFile = new File("test_output.csv");
    private final File testJsonFile = new File("test_output.json");

    @AfterEach
    public void tearDown() {
        if (testCsvFile.exists()) testCsvFile.delete();
        if (testJsonFile.exists()) testJsonFile.delete();
    }

    @Test
    public void testCsvWriting() throws Exception {
        // 1) Инициализируем FileWriterManager для CSV
        FileWriterManager writer = new FileWriterManager("csv", testCsvFile, null);

        // 2) Готовим данные: первый элемент – заголовок, остальные – строки
        String[][] data = {
                {"Header1", "Header2"},
                {"Row1Col1", "Row1Col2"},
                {"Row2Col1", "Row2Col2"}
        };
        List<String[]> rows = Arrays.asList(data);

        // 3) Пишем CSV
        writer.writeToCsv(rows);

        // 4) Считываем и проверяем содержимое
        String content = new String(Files.readAllBytes(testCsvFile.toPath())).trim();
        // Должны быть заголовок и две строки
        assertTrue(content.contains("Header1,Header2"), "CSV должен содержать заголовок");
        assertTrue(content.contains("Row1Col1,Row1Col2"), "CSV должен содержать первую строку");
        assertTrue(content.contains("Row2Col1,Row2Col2"), "CSV должен содержать вторую строку");
    }

    @Test
    public void testJsonWritingAndClose() throws Exception {
        // 1) Инициализируем FileWriterManager для JSON
        FileWriterManager writer = new FileWriterManager("json", null, testJsonFile);

        // 2) Создаём тестовый ApiResponseRecord (пусть response=null)
        ApiResponseRecord record1 = new ApiResponseRecord(
                "testService",
                LocalDateTime.now().toString(),
                null
        );

        // 3) Пишем первую запись и закрываем JSON
        writer.writeToJson(record1);
        writer.closeJson();

        // 4) Считываем содержимое и проверяем валидность JSON-массива
        String content = new String(Files.readAllBytes(testJsonFile.toPath())).trim();
        assertTrue(content.startsWith("["), "JSON должен начинаться с '['");
        assertTrue(content.endsWith("]"), "JSON должен заканчиваться на ']'");
        // Должны найти serviceName
        assertTrue(content.contains("\"serviceName\":\"testService\""),
                "JSON должен содержать поле serviceName");
    }

    @Test
    public void testCsvThenJsonCombination() throws Exception {
        // Проверим, что при формате "both" оба writer-а работают
        // Инициализируем CSV и JSON через один формат
        FileWriterManager writerCsv = new FileWriterManager("both", testCsvFile, testJsonFile);

        // Данные для CSV
        String[][] data = {
                {"A", "B"},
                {"1", "2"}
        };
        List<String[]> rows = Arrays.asList(data);

        // Запишем CSV и JSON
        writerCsv.writeToCsv(rows);
        ApiResponseRecord record = new ApiResponseRecord("svc", LocalDateTime.now().toString(), null);
        writerCsv.writeToJson(record);
        writerCsv.closeJson();

        // Проверяем CSV
        String csvContent = new String(Files.readAllBytes(testCsvFile.toPath()));
        assertTrue(csvContent.contains("A,B"));
        assertTrue(csvContent.contains("1,2"));

        // Проверяем JSON
        String jsonContent = new String(Files.readAllBytes(testJsonFile.toPath())).trim();
        assertTrue(jsonContent.startsWith("["));
        assertTrue(jsonContent.endsWith("]"));
        assertTrue(jsonContent.contains("\"serviceName\":\"svc\""));
    }
}