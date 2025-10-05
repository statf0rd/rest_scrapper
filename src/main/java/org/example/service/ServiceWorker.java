package org.example.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.ApiResponseRecord;
import org.example.parsers.NewsApiCsvParser;
import org.example.parsers.OpenWeatherCsvParser;
import org.example.parsers.WeatherbitCsvParser;
import org.example.writer.FileWriterManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Для каждого источника данных (newsapi, openweather, weatherbit и т.д.) создаём свой поток ServiceWorker.
 * В бесконечном цикле (пока не остановлен) делаем:
 *    1) получить разрешение из semaphore (максимум n потоков одновременно могут быть «в работе»),
 *    2) выполнить GET → сохранить данные (CSV/JSON),
 *    3) освободить разрешение,
 *    4) подождать timeoutSec секунд,
 *    5) повторить, пока флаг running == true.
 * При остановке (worker.stop()) поток аккуратно прервётся и закроет JSON (если нужно).
 */
public class ServiceWorker implements Runnable {
    private static final Logger logger = LoggerFactory.getLogger(ServiceWorker.class);
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final String serviceName;
    private final URL apiUrl;
    private final FileWriterManager csvWriter;
    private final FileWriterManager jsonWriter;
    private final boolean writeCsv;
    private final boolean writeJson;
    private final Semaphore semaphore;
    private final long timeoutSec;

    // Флаг «работать/остановиться»
    private final AtomicBoolean running = new AtomicBoolean(true);

    /**
     * @param serviceName  имя сервиса (например, "newsapi", "openweather" или "weatherbit")
     * @param apiUrl       URL для GET-запросов
     * @param csvFile      файл для CSV (null, если не писать CSV)
     * @param jsonFile     файл для JSON (null, если не писать JSON)
     * @param semaphore    общий семафор с n разрешениями
     * @param timeoutSec   таймаут между итерациями (в секундах)
     * @throws Exception   если не удалось инициировать FileWriterManager
     */
    public ServiceWorker(String serviceName,
                         URL apiUrl,
                         File csvFile,
                         File jsonFile,
                         Semaphore semaphore,
                         long timeoutSec) throws Exception
    {
        this.serviceName = serviceName.toLowerCase();
        this.apiUrl = apiUrl;
        this.semaphore = semaphore;
        this.timeoutSec = timeoutSec;

        this.writeCsv = (csvFile != null);
        this.writeJson = (jsonFile != null);

        if (writeCsv) {
            this.csvWriter = new FileWriterManager("csv", csvFile, null);
        } else {
            this.csvWriter = null;
        }

        if (writeJson) {
            this.jsonWriter = new FileWriterManager("json", null, jsonFile);
        } else {
            this.jsonWriter = null;
        }

        if (!writeCsv && !writeJson) {
            throw new IllegalArgumentException(
                    "ServiceWorker: ни CSV, ни JSON не заданы для сервиса " + serviceName);
        }
    }

    /**
     * Вызывается из Main, чтобы остановить воркер.
     * Флаг running переводится в false, и воркер при первой же возможности выйдет из цикла.
     */
    public void stop() {
        running.set(false);
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();

        while (running.get()) {
            try {
                // 1) Получаем разрешение (максимум n активных потоков на все воркеры)
                semaphore.acquire();

                // 2) Выполняем API‐запрос
                logger.info("{} – ({}) – запускаем опрос API: {}", serviceName, threadName, apiUrl);

                String jsonString = fetchJson(apiUrl);
                if (jsonString == null || jsonString.isEmpty()) {
                    logger.warn("{} – ({}) – ответ пустой, пропускаем запись", serviceName, threadName);
                } else {
                    // 3) Парсим CSV-строки конкретным парсером
                    List<String[]> csvRows = null;
                    try {
                        switch (serviceName) {
                            case "newsapi":
                                csvRows = NewsApiCsvParser.parse(jsonString);
                                break;
                            case "openweather":
                                csvRows = OpenWeatherCsvParser.parse(jsonString);
                                break;
                            case "weatherbit":
                                csvRows = WeatherbitCsvParser.parse(jsonString);
                                break;
                            default:
                                logger.warn("{} – ({}) – Нет парсера CSV для сервиса", serviceName, threadName);
                        }
                    } catch (Exception e) {
                        logger.error("{} – ({}) – Ошибка при парсинге CSV: {}", serviceName, threadName, e.toString());
                    }

                    // 4) Записываем CSV (если требуется и есть данные)
                    if (writeCsv) {
                        if (csvRows != null && !csvRows.isEmpty()) {
                            try {
                                csvWriter.writeToCsv(csvRows);
                                logger.info("{} – ({}) – CSV записан, строк: {}", serviceName, threadName, csvRows.size());
                            } catch (Exception e) {
                                logger.error("{} – ({}) – Не удалось записать CSV: {}", serviceName, threadName, e.toString());
                            }
                        } else {
                            logger.warn("{} – ({}) – CSV пуст или null, пропускаем запись", serviceName, threadName);
                        }
                    }

                    // 5) Записываем JSON (если требуется)
                    if (writeJson) {
                        try {
                            ObjectMapper mapper = new ObjectMapper();
                            JsonNode rootNode = mapper.readTree(jsonString);
                            String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMAT);
                            ApiResponseRecord record = new ApiResponseRecord(serviceName, timestamp, rootNode);
                            jsonWriter.writeToJson(record);
                            logger.info("{} – ({}) – JSON добавлен", serviceName, threadName);
                        } catch (Exception e) {
                            logger.error("{} – ({}) – Не удалось записать JSON: {}", serviceName, threadName, e.toString());
                        }
                    }
                }
            } catch (InterruptedException ie) {
                // Если поток был прерван извне (t.interrupt()), выходим из цикла
                Thread.currentThread().interrupt();
                break;
            } finally {
                // 6) Обязательно освобождаем семафор в любом случае
                semaphore.release();
            }

            // 7) Ждём timeoutSec секунд, либо до interrupt()
            if (!sleepUninterruptibly(timeoutSec * 1000)) {
                // Если Interrupted во время sleep, и флаг running==false, выходим.
                break;
            }
        }

        // Когда цикл закончился – нужно «закрыть» JSON (если мы его писали)
        if (writeJson && jsonWriter != null) {
            try {
                jsonWriter.closeJson();
                logger.info("{} – ({}) – JSON-файл корректно закрыт", serviceName, threadName);
            } catch (Exception e) {
                logger.error("{} – ({}) – Ошибка при закрытии JSON: {}", serviceName, threadName, e.toString());
            }
        }

        logger.info("{} – ({}) – Воркер завершил работу", serviceName, threadName);
    }

    /**
     * Скачивает весь JSON по URL и возвращает как одну строку.
     * В случае ошибки возвращает null.
     */
    private String fetchJson(URL url) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(url.openStream(), StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = in.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            logger.error("{} – Ошибка при HTTP-запросе: {}", serviceName, e.toString());
            return null;
        }
    }

    /**
     * Спит указанное количество миллисекунд, если не прерывается.
     * @param millis миллисекунд сна
     * @return true, если спали весь период; false, если прервало (и флаг running может быть false)
     */
    @SuppressWarnings("BusyWait")
    private boolean sleepUninterruptibly(long millis) {
        long end = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < end) {
            long toSleep = end - System.currentTimeMillis();
            if (toSleep <= 0) break;
            try {
                Thread.sleep(toSleep);
            } catch (InterruptedException e) {
                // Если воркер уже помечен на остановку, прерываем сна окончательно
                if (!running.get()) {
                    return false;
                }
                // Иначе продолжаем, перерассчитывая оставшееся время
            }
        }
        return true;
    }
}