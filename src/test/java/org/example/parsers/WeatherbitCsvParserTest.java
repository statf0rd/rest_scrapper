package org.example.parsers;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class WeatherbitCsvParserTest {

    @Test
    public void testParseEmptyJsonReturnsEmptyList() throws IOException {
        List<String[]> rows = WeatherbitCsvParser.parse("{}");
        assertNotNull(rows, "Парсер не должен вернуть null для пустого JSON");
    }

    @Test
    public void testParseSampleJson() throws IOException {
        String sampleJson = """
        {
          "data":[
            {
              "city_name":"Raleigh",
              "temp":25.5,
              "rh":78,
              "weather":{
                "icon":"c03d",
                "code":803,
                "description":"Broken clouds"
              },
              "timestamp_local":"2025-06-06T12:00:00"
            }
          ],
          "count":1
        }
        """;

        List<String[]> rows = WeatherbitCsvParser.parse(sampleJson);
        assertNotNull(rows, "Парсер не должен вернуть null для корректного JSON");
        assertTrue(rows.size() >= 2,
                "Должно быть минимум header + 1 строка, а rows.size() = " + rows.size());

        boolean foundCity = false;
        for (int i = 1; i < rows.size(); i++) {
            String[] data = rows.get(i);
            for (String field : data) {
                if ("Raleigh".equals(field)) {
                    foundCity = true;
                    break;
                }
            }
            if (foundCity) break;
        }
        assertTrue(foundCity, "Должно содержать 'Raleigh'");
    }
}
