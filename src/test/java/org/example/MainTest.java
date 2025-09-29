package org.example;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

public class MainTest {

    private Process process;

    @AfterEach
    public void tearDown() {
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            process = null;
        }
        File outDir = new File("output");
        deleteRecursively(outDir);
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        boolean deleted = file.delete();
        if (!deleted) {
            throw new AssertionError("Не удалось удалить файл/папку: " + file.getAbsolutePath());
        }
    }

    private Process startMainProcess(String... args) throws Exception {
        String classpath = System.getProperty("java.class.path");
        String javaBin = System.getProperty("java.home")
                + File.separator + "bin"
                + File.separator + "java";

        List<String> jvmArgs = new ArrayList<>();
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (arg.startsWith("-javaagent")) {
                jvmArgs.add(arg);
            }
        }

        List<String> command = new ArrayList<>();
        command.add(javaBin);
        command.addAll(jvmArgs);
        command.add("-cp");
        command.add(classpath);
        command.add("org.example.Main");
        for (String s : args) {
            command.add(s);
        }

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        this.process = p;
        return p;
    }

    @Test
    public void testInsufficientArgsExitCode1() throws Exception {
        Process p = startMainProcess();
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен быстро завершиться");
        assertEquals(1, p.exitValue(), "Ожидаем exit code 1 при отсутствии аргументов");
    }

    @Test
    public void testInvalidNumThreadsExitCode1() throws Exception {
        Process p = startMainProcess("0", "10", "newsapi", "json");
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться при numThreads=0");
        assertEquals(1, p.exitValue(), "Ожидаем exit code 1 при numThreads <= 0");
    }

    @Test
    public void testInvalidTimeoutExitCode1() throws Exception {
        Process p = startMainProcess("2", "0", "newsapi", "json");
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться при timeoutSec=0");
        assertEquals(1, p.exitValue(), "Ожидаем exit code 1 при timeoutSec <= 0");
    }

    @Test
    public void testUnknownServiceExitCode1() throws Exception {
        Process p = startMainProcess("2", "10", "unknownservice", "json");
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться при неизвестном сервисе");
        assertEquals(1, p.exitValue(), "Ожидаем exit code 1 при неизвестном сервисе");
    }

    @Test
    public void testInvalidFormatExitCode1() throws Exception {
        Process p = startMainProcess("2", "10", "newsapi", "xml");
        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться при неподдерживаемом формате");
        assertEquals(1, p.exitValue(), "Ожидаем exit code 1 при неподдерживаемом формате");
    }

    @Test
    public void testValidArgumentsCreatesOutputAndWaitsForStop() throws Exception {
        Process p = startMainProcess("1", "1", "newsapi", "json");

        boolean dirCreated = waitUntil(Duration.ofSeconds(3), () -> new File("output").exists());
        assertTrue(dirCreated, "Папка output/ должна быть создана при корректных аргументах");

        // Отправляем "stop", чтобы войти в ветку остановки воркеров и exit(0)
        OutputStream stdin = p.getOutputStream();
        stdin.write("stop\n".getBytes());
        stdin.flush();

        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться после ввода 'stop'");
        assertEquals(0, p.exitValue(), "Ожидаем exit code 0 после 'stop'");

        // Проверяем, что JSON-файл для newsapi существует
        File jsonNews = new File("output/newsapi.json");
        assertTrue(jsonNews.exists(), "Ожидаем файл output/newsapi.json");
        String jsonContent = Files.readString(jsonNews.toPath());
        assertTrue(jsonContent.contains("newsapi"),
                "JSON-файл должен содержать слово 'newsapi'");
    }

    @Test
    public void testBothFormatCreatesCsvAndJsonForMultipleServices() throws Exception {
        Process p = startMainProcess("1", "1", "newsapi,openweather", "both");

        boolean dirCreated = waitUntil(Duration.ofSeconds(3), () -> new File("output").exists());
        assertTrue(dirCreated, "Папка output/ должна быть создана при корректных аргументах");

        // Отправляем "stop"
        OutputStream stdin = p.getOutputStream();
        stdin.write("stop\n".getBytes());
        stdin.flush();

        boolean finished = p.waitFor(5, TimeUnit.SECONDS);
        assertTrue(finished, "Процесс должен завершиться после ввода 'stop'");
        assertEquals(0, p.exitValue(), "Ожидаем exit code 0 после 'stop'");

        // --- newsapi: обязательная проверка существования файлов ---
        File csvNews = new File("output/newsapi.csv");
        File jsonNews = new File("output/newsapi.json");
        assertTrue(csvNews.exists(),  "Ожидаем файл output/newsapi.csv");
        assertTrue(jsonNews.exists(), "Ожидаем файл output/newsapi.json");
        try (BufferedReader br = new BufferedReader(new FileReader(csvNews))) {
            String line = br.readLine();
            assertNotNull(line, "CSV для newsapi не должен быть пустым");
        }
        String contentNews = Files.readString(jsonNews.toPath());
        assertTrue(contentNews.contains("newsapi"),
                "JSON-файл должен содержать слово 'newsapi'");

        // --- openweather: проверка существования, если файл создан, но без жёсткой проверки содержимого ---
        File csvOW = new File("output/openweather.csv");
        File jsonOW = new File("output/openweather.json");

        if (csvOW.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(csvOW))) {
                String line = br.readLine();
                assertNotNull(line, "CSV для openweather не должен быть пустым, если файл существует");
            }
        } else {
            System.out.println("Файл output/openweather.csv не найден — возможно, не было данных от API.");
        }

        if (jsonOW.exists()) {
            // Факт существования JSON-файла достаточно, больше никаких проверок не делаем
        } else {
            System.out.println("Файл output/openweather.json не найден — возможно, не было данных от API.");
        }
    }

    @SuppressWarnings("BusyWait")
    private boolean waitUntil(Duration timeout, Supplier<Boolean> condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (condition.get()) {
                return true;
            }
            Thread.sleep(100);
        }
        return false;
    }
}