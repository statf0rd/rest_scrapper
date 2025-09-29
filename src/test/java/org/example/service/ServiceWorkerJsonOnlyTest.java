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

public class ServiceWorkerJsonOnlyTest {
    private final File tempJson = new File("dummy_only.json");
    private final File testJsonOut = new File("out_only.json");

    @AfterEach
    public void cleanup() {
        if (tempJson.exists()) tempJson.delete();
        if (testJsonOut.exists()) testJsonOut.delete();
    }

    @Test
    public void testWorkerJsonOnly() throws Exception {
        // Создаём локальный JSON-файл, который парсер “поглотит”
        String dummyJson = "{ \"data\":[{ \"key\": \"val\" }], \"count\":1 }";
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(tempJson))) {
            bw.write(dummyJson);
        }
        URL fileUrl = tempJson.toURI().toURL();
        Semaphore semaphore = new Semaphore(1);

        // Передаём: CSV=null, JSON=testJsonOut
        ServiceWorker worker = new ServiceWorker(
                "weatherbit",
                fileUrl,
                null,
                testJsonOut,
                semaphore,
                0
        );
        Thread thread = new Thread(worker, "TestWorker-jsonOnly");
        thread.start();

        // Дадим время на выполнение одной итерации
        Thread.sleep(1000);

        worker.stop();
        thread.interrupt();
        thread.join(2000);

        assertTrue(testJsonOut.exists(), "JSON-файл должен существовать");
        String content = new String(Files.readAllBytes(testJsonOut.toPath())).trim();
        assertTrue(content.startsWith("["), "JSON должен начинаться с '['");
        assertTrue(content.endsWith("]"), "JSON должен заканчиваться на ']'");
    }
}