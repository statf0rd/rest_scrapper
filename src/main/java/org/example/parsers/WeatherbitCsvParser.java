package org.example.parsers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
public class WeatherbitCsvParser {
    private static final Logger logger = LoggerFactory.getLogger(WeatherbitCsvParser.class);
    public static List<String[]> parse(String data) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        List<String[]> records = new ArrayList<>();

        records.add(new String[] { "City Name", "Datetime", "Temperature", "Wind Speed", "Clouds", "Country Code" });
        try {
            JsonNode root = mapper.readTree(data);
            JsonNode dataArray = root.path("data");
            if (dataArray.isArray() && !dataArray.isEmpty()) {
                JsonNode firstRecord = dataArray.get(0);
                String cityName = firstRecord.path("city_name").asText();
                String datetime = firstRecord.path("datetime").asText();
                String temp = firstRecord.path("temp").asText();
                String windSpd = firstRecord.path("wind_spd").asText();
                String clouds = firstRecord.path("clouds").asText();
                String countryCode = firstRecord.path("country_code").asText();

                records.add(new String[] { cityName, datetime, temp, windSpd, clouds, countryCode});
                records.add(new String[]{"\n"});
            } else {
                logger.error("No data available from weatherbit");
            }
        } catch (IOException e) {
            logger.error("Error parsing Weatherbit data: {}", e.getMessage(), e);
            throw new IOException(e);
        }
        return records;
    }
}
