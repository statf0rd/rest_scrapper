package org.example.writer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import org.example.model.ApiResponseRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.util.List;

/**
 * Менеджер для записи в CSV и/или JSON.
 * Передаём в конструктор либо csvFile, либо jsonFile, либо оба.
 * – writeToCsv(List<String[]>) дозаписывает CSV (OpenCSV).
 * – writeToJson(ApiResponseRecord) дозаписывает JSON (поток в формате массива: '[', ..., ',', ..., ']').

 * При создании (в конструкторе) JSON-файл сразу затирается и в нём пишется '['.
 * Практика:
 *    FileWriterManager csvWriter = new FileWriterManager("csv", csvFile, null);
 *    csvWriter.writeToCsv(rows);

 *    FileWriterManager jsonWriter = new FileWriterManager("json", null, jsonFile);
 *    jsonWriter.writeToJson(record);
 *    ...
 *    jsonWriter.closeJson(); // в конце, чтобы закрыть ']' у JSON-массива
 */
public class FileWriterManager {
    private static final Logger logger = LoggerFactory.getLogger(FileWriterManager.class);

    private final boolean writeCsv;
    private final boolean writeJson;
    private final File csvFile;
    private final File jsonFile;
    private final ObjectWriter jsonWriter;

    /**
     * @param format   "csv" или "json" или "both" (для both создаются оба writer-а).
     * @param csvFile  файл для CSV (null, если не нужен).
     * @param jsonFile файл для JSON (null, если не нужен).
     * @throws IOException при ошибке инициализации JSON-файла.
     */
    public FileWriterManager(String format, File csvFile, File jsonFile) throws IOException {
        this.writeCsv = "csv".equals(format) || "both".equals(format);
        this.writeJson = "json".equals(format) || "both".equals(format);
        this.csvFile = csvFile;
        this.jsonFile = jsonFile;

        if (writeJson) {
            if (this.jsonFile == null) {
                throw new IllegalArgumentException("Формат JSON указан, но jsonFile == null");
            }
            // При инициализации на старый JSON-файл кладём '[' (начало массива).
            try (FileWriter fw = new FileWriter(this.jsonFile);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                out.print("[");
            } catch (IOException e) {
                logger.error("Ошибка при инициализации JSON '{}': {}", this.jsonFile.getPath(), e.getMessage());
                throw e;
            }
            // Компактный writer (без pretty-printer)
            this.jsonWriter = new ObjectMapper().writer();
        } else {
            this.jsonWriter = null;
        }
    }

    /**
     * Записать список строк в CSV. Первый элемент rows.get(0) – заголовок. Если файл новый, пишем его.
     *
     * @param rows список массивов String[], rows.get(0) – header,
     *             остальные – данные.
     */
    public synchronized void writeToCsv(List<String[]> rows) {
        if (!writeCsv) {
            logger.warn("writeToCsv вызван, но writeCsv=false. Пропуск.");
            return;
        }
        if (csvFile == null) {
            logger.error("writeToCsv: csvFile == null. Пропуск.");
            return;
        }

        boolean exists = csvFile.exists();
        try (com.opencsv.CSVWriter writer = new com.opencsv.CSVWriter(
                new BufferedWriter(new FileWriter(csvFile, true)),
                com.opencsv.CSVWriter.DEFAULT_SEPARATOR,
                com.opencsv.CSVWriter.NO_QUOTE_CHARACTER,
                com.opencsv.CSVWriter.DEFAULT_ESCAPE_CHARACTER,
                com.opencsv.CSVWriter.DEFAULT_LINE_END)) {

            if (!exists && !rows.isEmpty()) {
                writer.writeNext(rows.get(0), false);  // header
            }
            for (int i = 1; i < rows.size(); i++) {
                writer.writeNext(rows.get(i), false);
            }
            writer.flush();
        } catch (IOException e) {
            logger.error("Ошибка записи в CSV '{}': {}", csvFile.getPath(), e.getMessage());
        }
    }

    /**
     * Записать одну запись в JSON (дописать элемент массива). Если уже есть элемент(ы),
     * перед новым объектом пишем ','. После всех вызовов нужно вызвать closeJson().
     *
     * @param record ApiResponseRecord, конвертируется Jackson-ом в JSON.
     */
    public synchronized void writeToJson(ApiResponseRecord record) {
        if (!writeJson) {
            logger.warn("writeToJson вызван, но writeJson=false.");
            return;
        }
        if (jsonFile == null || jsonWriter == null) {
            logger.error("writeToJson: jsonFile == null или jsonWriter == null. Пропуск.");
            return;
        }

        try {
            boolean needComma = jsonFile.length() > 1; // >1, потому что сначала был '['
            try (FileWriter fw = new FileWriter(jsonFile, true);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                if (needComma) {
                    out.print(",");
                }
                String jsonLine = jsonWriter.writeValueAsString(record);
                out.print(jsonLine);
            }
        } catch (IOException e) {
            logger.error("Ошибка записи в JSON '{}': {}", jsonFile.getPath(), e.getMessage());
        }
    }

    /**
     * Закрыть JSON-массив, дописав ']' в конец файла. Вызывать после завершения всех JSON-записей.
     */
    public synchronized void closeJson() {
        if (!writeJson || jsonFile == null) return;

        if (jsonFile.exists()) {
            try (FileWriter fw = new FileWriter(jsonFile, true);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                out.print("]");
            } catch (IOException e) {
                logger.error("Ошибка при закрытии JSON-массива '{}': {}", jsonFile.getPath(), e.getMessage());
            }
        }
    }
}