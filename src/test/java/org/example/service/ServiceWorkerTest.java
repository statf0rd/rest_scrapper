package org.example.service;

import org.example.model.ApiResponseRecord;
import org.example.parsers.NewsApiCsvParser;
import org.example.parsers.OpenWeatherCsvParser;
import org.example.parsers.WeatherbitCsvParser;
import org.example.writer.FileWriterManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.net.URL;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Для тестирования ServiceWorker используем локальный JSON-файл через file:// протокол.
 * Парсер примет этот JSON, даже если он минимален, и в CSV/JSON-файл будет записан один ApiResponseRecord.
 */
public class ServiceWorkerTest {
    private final File tempJson = new File("test_dummy.json");
    private final File testCsv = new File("test_worker.csv");
    private final File testJsonOut = new File("test_worker.json");

    @AfterEach
    public void cleanup() {
        if (tempJson.exists()) tempJson.delete();
        if (testCsv.exists()) testCsv.delete();
        if (testJsonOut.exists()) testJsonOut.delete();
    }

    @Test
    public void testWorkerWritesJsonAndCsv() throws Exception {
        // 1) Создадим минимальный JSON-файл, который сможет "проглотить" парсер NewsApiCsvParser
        String dummyJson = """
            {
              "status":"ok",
              "totalResults":1,
              "articles":[
                {
                  "title":"DummyTitle",
                  "description":"DummyDesc",
                  "url":"http://example.com"
                }
              ]
            }
            """;
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(tempJson))) {
            bw.write(dummyJson);
        }

        URL fileUrl = tempJson.toURI().toURL();
        // Semaphore с 1 разрешением (параллельность не важна для одиночного воркера)
        Semaphore semaphore = new Semaphore(1);

        // 2) Запускаем ServiceWorker (NewsAPI) с timeoutSec=0 (чтобы он не ждал)
        ServiceWorker worker = new ServiceWorker(
                "newsapi",
                fileUrl,
                testCsv,
                testJsonOut,
                semaphore,
                0
        );
        Thread thread = new Thread(worker, "TestWorker-newsapi");
        thread.start();

        // Дадим воркеру время на выполнение одной итерации
        Thread.sleep(1000);

        // 3) Останавливаем воркера
        worker.stop();
        thread.interrupt();
        thread.join(2000);

        // 4) Проверяем, что CSV-файл был создан и содержит "DummyTitle"
        assertTrue(testCsv.exists(), "CSV-файл должен существовать");
        String csvContent = new String(Files.readAllBytes(testCsv.toPath()));
        assertTrue(csvContent.contains("DummyTitle"), "CSV должен содержать 'DummyTitle'");

        // 5) Проверяем, что JSON-файл существует и содержит serviceName + корректные скобки
        assertTrue(testJsonOut.exists(), "JSON-файл должен существовать");
        String jsonContent = new String(Files.readAllBytes(testJsonOut.toPath())).trim();
        assertTrue(jsonContent.startsWith("["), "JSON должен начинаться с '['");
        assertTrue(jsonContent.endsWith("]"), "JSON должен заканчиваться ']'");
        assertTrue(jsonContent.contains("\"serviceName\":\"newsapi\""),
                "JSON должен содержать \"serviceName\":\"newsapi\"");
    }

    @Test
    public void testWorkerHandlesInvalidUrlGracefully() throws Exception {
        // 1) Дадим неверный URL
        URL badUrl = new URL("file:///nonexistent_file.json");
        Semaphore semaphore = new Semaphore(1);

        ServiceWorker worker = new ServiceWorker(
                "newsapi",
                badUrl,
                null,             // писатель CSV не нужен
                testJsonOut,      // будем проверять, создал ли JSON файл?
                semaphore,
                0
        );
        Thread thread = new Thread(worker, "TestWorker-badurl");
        thread.start();

        // Дадим время на попытку чтения (она провалится)
        Thread.sleep(1000);

        // 2) Останавливаем и ждем завершения
        worker.stop();
        thread.interrupt();
        thread.join(2000);

        // В случае ошибки при открытии URL CSV не писался, JSON-файл мог остаться пустым (либо "[" без данных)
        assertTrue(testJsonOut.exists(), "JSON-файл должен быть создан (хотя и «неполный»)");
        String content = new String(Files.readAllBytes(testJsonOut.toPath())).trim();
        // Если JSONWriter успел записать «[» – он есть
        assertTrue(content.startsWith("["), "JSON должен начинаться с '['");
    }
}