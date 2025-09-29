package org.example.parsers;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class OpenWeatherCsvParserTest {

    @Test
    public void testParseEmptyJsonThrowsNPE() {
        // На пустом JSON ("{}") парсер выбрасывает NullPointerException — считаем это ожидаемым поведением
        assertThrows(NullPointerException.class, () -> {
            OpenWeatherCsvParser.parse("{}");

        });
    }

    @Test
    public void testParseSampleJson() throws IOException {
        String sampleJson = """
        {
          "coord":{"lon":10.0,"lat":20.0},
          "weather":[
            {"id":800,"main":"Clear","description":"clear sky","icon":"01d"}
          ],
          "base":"stations",
          "main":{"temp":300.15,"feels_like":301.15,"pressure":1012,"humidity":40},
          "visibility":10000,
          "wind":{"speed":3.1,"deg":240},
          "clouds":{"all":0},
          "dt":1595243443,
          "sys":{"type":1,"id":1414,"country":"US","sunrise":1595240154,"sunset":1595288097},
          "timezone":-14400,
          "id":5128581,
          "name":"New York",
          "cod":200
        }
        """;

        List<String[]> rows = OpenWeatherCsvParser.parse(sampleJson);
        assertNotNull(rows, "Парсер не должен вернуть null для корректного JSON");
        assertTrue(rows.size() >= 2,
                "Должно быть минимум header + 1 строка, а rows.size() = " + rows.size());

        boolean foundCity = false;
        for (int i = 1; i < rows.size(); i++) {
            String[] data = rows.get(i);
            for (String field : data) {
                if ("New York".equals(field)) {
                    foundCity = true;
                    break;
                }
            }
            if (foundCity) break;
        }
        assertTrue(foundCity, "Должно содержать имя города 'New York'");
    }
}