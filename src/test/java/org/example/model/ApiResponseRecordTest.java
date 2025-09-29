package org.example.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.security.Permission;

import static org.junit.jupiter.api.Assertions.*;

public class ApiResponseRecordTest {

    @Test
    public void testGettersAndJsonSerialization() throws Exception {
        String serviceName = "testService";
        String timestamp = "2025-06-06T12:00:00";
        // Соберём простой JsonNode { "key": "value" }
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode node = mapper.createObjectNode();
        node.put("key", "value");

        ApiResponseRecord record = new ApiResponseRecord(serviceName, timestamp, node);

        // Проверяем геттеры
        assertEquals(serviceName, record.getServiceName());
        assertEquals(timestamp, record.getTimestamp());
        assertEquals(node, record.getResponse());

        // Проверяем, что Jackson правильно сериализует объект
        String json = mapper.writeValueAsString(record);
        assertTrue(json.contains("\"serviceName\":\"testService\""));
        assertTrue(json.contains("\"timestamp\":\"2025-06-06T12:00:00\""));
        assertTrue(json.contains("\"key\":\"value\""));
    }
}
/**
 * ExitException будет выбрасываться вместо реального System.exit(status).
 */
class ExitException extends SecurityException {
    public final int status;
    public ExitException(int status) {
        super("System.exit(" + status + ") trapped");
        this.status = status;
    }
}

/**
 * NoExitSecurityManager перехватывает System.exit(...) и бросает ExitException.
 */
class NoExitSecurityManager extends SecurityManager {
    private final SecurityManager original;

    public NoExitSecurityManager(SecurityManager original) {
        this.original = original;
    }

    @Override
    public void checkPermission(Permission perm) {
        // Разрешаем всё, кроме выхода из JVM
    }

    @Override
    public void checkPermission(Permission perm, Object context) {
        // Разрешаем всё
    }

    @Override
    public void checkExit(int status) {
        // Вместо реального выхода кидаем наше исключение
        throw new ExitException(status);
    }
}