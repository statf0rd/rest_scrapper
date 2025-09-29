package org.example.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.net.URL;
import java.nio.file.Files;
import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.*;

public class ServiceWorkerCsvOnlyTest {
    private final File tempJson = new File("dummy_csv.json");
    private final File testCsv = new File("out_only.csv");

    @AfterEach
    public void cleanup() {
        if (tempJson.exists()) tempJson.delete();
        if (testCsv.exists()) testCsv.delete();
    }

    @Test
    public void testWorkerCsvOnly() throws Exception {
        // Создаём локальный JSON для “weatherbit” с полем city_name
        String dummyJson = "{ \"data\":[{ \"city_name\": \"Xyz\" }], \"count\":1 }";
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(tempJson))) {
            bw.write(dummyJson);
        }
        URL fileUrl = tempJson.toURI().toURL();
        Semaphore semaphore = new Semaphore(1);

        // Передаём: CSV=testCsv, JSON=null
        ServiceWorker worker = new ServiceWorker(
                "weatherbit",
                fileUrl,
                testCsv,
                null,
                semaphore,
                0
        );
        Thread thread = new Thread(worker, "TestWorker-csvOnly");
        thread.start();

        Thread.sleep(1000);

        worker.stop();
        thread.interrupt();
        thread.join(2000);

        assertTrue(testCsv.exists(), "CSV-файл должен существовать");
        String content = new String(Files.readAllBytes(testCsv.toPath()));
        assertTrue(content.contains("Xyz"), "CSV должен содержать 'Xyz'");
    }
}