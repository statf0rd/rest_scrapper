package org.example.parsers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;

public class OpenWeatherCsvParser {
    private static final Logger logger = LoggerFactory.getLogger(OpenWeatherCsvParser.class);
    public static List<String[]> parse(String data) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<String[]> records = new ArrayList<>();

        records.add(new String[] { "City Name", "Temperature", "Feels Like", "Weather Description", "Pressure", "Humidity", "Wind Speed" });

        try {
            JsonNode root = mapper.readTree(data);
            String cityName = root.path("name").asText();
            String temp = root.path("main").path("temp").asText();
            String feelsLike = root.path("main").path("feels_like").asText();
            String weatherDescription = root.path("weather").get(0).path("description").asText();
            String pressure = root.path("main").path("pressure").asText();
            String humidity = root.path("main").path("humidity").asText();
            String windSpeed = root.path("wind").path("speed").asText();

            records.add(new String[] { cityName, temp, feelsLike, weatherDescription, pressure, humidity, windSpeed});
            records.add(new String[]{"\n"});
        } catch (IOException e) {
            logger.error("Error parsing OpenWeather data: {}", e.getMessage(), e);
            throw new IOException(e);
        }
        return records;
    }
}
