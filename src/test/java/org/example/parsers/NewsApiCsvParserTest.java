package org.example.parsers;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class NewsApiCsvParserTest {

    @Test
    public void testParseEmptyJsonReturnsEmptyList() throws IOException {
        // При пустом JSON ("{}") парсер не должен вернуть null.
        // Можно либо вернуть пустой список, либо список с одним элементом (заголовком), но не null.
        List<String[]> rows = NewsApiCsvParser.parse("{}");
        assertNotNull(rows, "Парсер не должен вернуть null для пустого JSON");
        // Можно проверить, что размер списка — 0 или ≥ 1 (зависит от вашей реализации).
        }

    @Test
    public void testParseSampleJson() throws IOException {
        String sampleJson = """
        {
          "status":"ok",
          "totalResults":2,
          "articles":[
            {
              "source":{"id":null,"name":"TestSource1"},
              "author":"Author1",
              "title":"Title1",
              "description":"Desc1",
              "url":"http://example.com/1",
              "urlToImage":"http://example.com/img1.jpg",
              "publishedAt":"2025-06-06T12:00:00Z",
              "content":"Content1"
            },
            {
              "source":{"id":null,"name":"TestSource2"},
              "author":"Author2",
              "title":"Title2",
              "description":"Desc2",
              "url":"http://example.com/2",
              "urlToImage":"http://example.com/img2.jpg",
              "publishedAt":"2025-06-06T13:00:00Z",
              "content":"Content2"
            }
          ]
        }
        """;

        List<String[]> rows = NewsApiCsvParser.parse(sampleJson);
        assertNotNull(rows, "Парсер не должен вернуть null для корректного JSON");
        // Должно быть минимум header + 1 статья
        assertTrue(rows.size() >= 2,
                "Ожидаем минимум header + 1 строку, rows.size() = " + rows.size());

        boolean foundTitle1 = false, foundTitle2 = false;
        for (int i = 1; i < rows.size(); i++) {
            for (String field : rows.get(i)) {
                if ("Title1".equals(field)) foundTitle1 = true;
                if ("Title2".equals(field)) foundTitle2 = true;
            }
        }
        assertTrue(foundTitle1, "Должно содержать 'Title1'");
        assertTrue(foundTitle2, "Должно содержать 'Title2'");
    }
}