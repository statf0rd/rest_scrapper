package org.example;

import org.example.service.ServiceWorker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

/**
 * Main: создаёт воркеры для каждого сервиса, но ограничивает число одновременно активных
 * API-запросов до n (через Semaphore), ждёт команду «stop» и завершает работу.
 *
 * Аргументы при запуске (в том же порядке):
 *   1) numThreads   – максимальное число одновременных потоков (n > 0)
 *   2) timeoutSec   – таймаут между запросами одного и того же сервиса (в секундах, t > 0)
 *   3) serviceList  – названия сервисов через запятую (например: newsapi,openweather,weatherbit)
 *   4) format       – "csv", "json" или "both"
 *
 * Пример:
 *   java -cp target/rest-scrapperr-1.0-SNAPSHOT.jar org.example.Main 2 10 newsapi,openweather both
 */
public class Main {
    private static final Logger logger = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        // 0) Проверяем количество аргументов
        if (args.length < 4) {
            System.err.println("Использование: <numThreads> <timeoutSec> <serviceList> <format>");
            System.err.println("  <numThreads>   – целое > 0 (макс. число одновременных потоков)");
            System.err.println("  <timeoutSec>   – целое > 0 (таймаут между итерациями одного сервиса)");
            System.err.println("  <serviceList>  – через запятую (например: newsapi,openweather,weatherbit)");
            System.err.println("  <format>       – csv, json или both");
            System.exit(1);
        }

        try {
            // 1) Парсим numThreads и timeoutSec
            int numThreads = Integer.parseInt(args[0].trim());
            long timeoutSec = Long.parseLong(args[1].trim());
            if (numThreads <= 0 || timeoutSec <= 0) {
                throw new NumberFormatException("numThreads и timeoutSec должны быть > 0");
            }

            // 2) Парсим список сервисов
            String[] arr = args[2].split(",");
            List<String> serviceNames = Arrays.stream(arr)
                    .map(s -> s.trim().toLowerCase(Locale.ROOT))
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());
            if (serviceNames.isEmpty()) {
                throw new IllegalArgumentException("Список сервисов пуст.");
            }

            // 3) Проверяем формат вывода (csv/json/both)
            String format = args[3].trim().toLowerCase(Locale.ROOT);
            boolean writeCsv;
            boolean writeJson;
            switch (format) {
                case "csv" -> {
                    writeCsv = true;
                    writeJson = false;
                }
                case "json" -> {
                    writeCsv = false;
                    writeJson = true;
                }
                case "both" -> {
                    writeCsv = true;
                    writeJson = true;
                }
                default -> throw new IllegalArgumentException("Неподдерживаемый формат: " + format);
            }

            logger.info("Main – numThreads={}, timeoutSec={}, services={}, format={}",
                    numThreads, timeoutSec, serviceNames, format);

            // 4) Создаём папку output/ (если её нет)
            File outputDir = new File("output");
            if (!outputDir.exists() && !outputDir.mkdirs()) {
                logger.error("Main – Не удалось создать папку 'output'");
                System.exit(1);
            }

            // 5) Готовим маппу «имя сервиса → URL»
            Map<String, String> defaultUrlMap = new HashMap<>();
            defaultUrlMap.put("newsapi",
                    "https://newsapi.org/v2/top-headlines?country=us&apiKey=94642603b98c44d78f197a120e78159c");
            defaultUrlMap.put("openweather",
                    "https://api.openweathermap.org/data/2.5/weather?q=London&appid=711268755e0247db071c50f3a3879acf");
            defaultUrlMap.put("weatherbit",
                    "https://api.weatherbit.io/v2.0/current?city=London&key=b7c297cf0d304b2aaa8e8a2fa1283921");

            // 6) Проверяем, что все указанные сервисы известны
            for (String svc : serviceNames) {
                if (!defaultUrlMap.containsKey(svc)) {
                    logger.error("Main – Неизвестный сервис '{}'. Допустимые: {}", svc, defaultUrlMap.keySet());
                    System.exit(1);
                }
            }

            // 7) Создаём общий Semaphore с numThreads разрешениями
            Semaphore semaphore = new Semaphore(numThreads);

            // 8) Запускаем для каждого сервиса ServiceWorker в отдельном потоке
            List<Thread> threads = new ArrayList<>();
            List<ServiceWorker> workers = new ArrayList<>();

            for (String svc : serviceNames) {
                // 8.1) Конструируем URL
                URL apiUrl;
                try {
                    apiUrl = new URL(defaultUrlMap.get(svc));
                } catch (MalformedURLException e) {
                    logger.error("Main – Некорректный URL для сервиса '{}': {}", svc, e.toString());
                    continue;
                }

                // 8.2) Готовим файлы CSV/JSON
                File csvFile = writeCsv ? new File(outputDir, svc + ".csv") : null;
                File jsonFile = writeJson ? new File(outputDir, svc + ".json") : null;

                // 8.3) Создаём воркер
                ServiceWorker worker;
                try {
                    worker = new ServiceWorker(svc, apiUrl, csvFile, jsonFile, semaphore, timeoutSec);
                } catch (Exception e) {
                    logger.error("Main – Не удалось создать воркер для '{}': {}", svc, e.toString());
                    continue;
                }

                // 8.4) Запускаем поток
                Thread thread = new Thread(worker, "Worker-" + svc);
                thread.start();

                workers.add(worker);
                threads.add(thread);
                logger.info("Main – Запущен воркер для '{}' в потоке '{}'", svc, thread.getName());
            }

            // 9) Главный поток ждёт «stop»
            Scanner scanner = new Scanner(System.in);
            logger.info("Main – Введите 'stop' и нажмите ENTER, чтобы завершить приложение.");
            while (true) {
                String line = scanner.nextLine().trim().toLowerCase(Locale.ROOT);
                if ("stop".equals(line)) {
                    break;
                }
                logger.info("Main – Неизвестная команда: '{}'. Введите 'stop' для завершения.", line);
            }

            logger.info("Main – Получена команда 'stop'. Останавливаем воркеры...");

            // 10) Останавливаем воркеры и прерываем потоки
            for (int i = 0; i < workers.size(); i++) {
                ServiceWorker w = workers.get(i);
                Thread t = threads.get(i);
                w.stop();
                t.interrupt();
            }

            // 11) Ждём завершения всех потоков
            for (Thread t : threads) {
                try {
                    t.join();
                } catch (InterruptedException ignore) {
                }
            }

            logger.info("Main – Все воркеры завершены. Приложение корректно останавливается.");
            System.exit(0);

        } catch (NumberFormatException nfe) {
            System.err.println("Main – <numThreads> и <timeoutSec> должны быть целыми > 0.");
            System.exit(1);
        } catch (IllegalArgumentException iae) {
            System.err.println("Main – Ошибка: " + iae.getMessage());
            System.exit(1);
        } catch (Exception e) {
            logger.error("Main – Критическая ошибка при инициализации: ", e);
            System.exit(1);
        }
    }
}
