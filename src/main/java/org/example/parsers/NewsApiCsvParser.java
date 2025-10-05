package org.example.parsers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Класс для парсинга JSON-ответа от NewsAPI в список строк (для CSV).
 */
public class NewsApiCsvParser {
    private static final Logger logger = LoggerFactory.getLogger(NewsApiCsvParser.class);
    // вверху класса:
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static List<String[]> parse(String json) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] { "source", "author", "title", "description", "url", "publishedAt" });

        if (json == null || json.isBlank()) {
            logger.error("NewsApiCsvParser - empty input");
            return rows;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            String status = root.path("status").asText("");
            if (!"ok".equalsIgnoreCase(status)) {
                logger.error("NewsApiCsvParser - status='{}'", status);
                return rows;
            }
            JsonNode articles = root.path("articles");
            if (!articles.isArray() || articles.isEmpty()) {
                logger.error("NewsApiCsvParser - No data available from newsapi");
                return rows;
            }
            for (JsonNode a : articles) {
                String source      = a.path("source").path("name").asText("");
                String author      = a.path("author").asText("");
                String title       = a.path("title").asText("");
                String description = a.path("description").asText("");
                String url         = a.path("url").asText("");
                String publishedAt = a.path("publishedAt").asText("");
                rows.add(new String[] { source, author, title, description, url, publishedAt });
            }
        } catch (Exception e) {
            logger.error("NewsApiCsvParser - parse error: {}", e.toString());
        }
        return rows;
    }
}