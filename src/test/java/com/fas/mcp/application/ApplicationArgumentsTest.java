package com.company.fas.mcp.application;

import com.company.fas.mcp.config.ConfigException;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApplicationArgumentsTest {

    @Test
    void parsesConfigArgument() {
        assertEquals(Path.of("/tmp/app.yml"), Application.parseConfigArgument(new String[]{"--config", "/tmp/app.yml"}));
        assertEquals(Path.of("/tmp/app.yml"), Application.parseConfigArgument(new String[]{"--config=/tmp/app.yml"}));
        assertEquals(Path.of("/tmp/app.yml"), Application.parseConfigArgument(new String[]{"-c", "/tmp/app.yml"}));
    }

    @Test
    void returnsNullWithoutArguments() {
        assertNull(Application.parseConfigArgument(new String[]{}));
        assertNull(Application.parseConfigArgument(null));
    }

    @Test
    void rejectsConfigWithoutValue() {
        assertThrows(ConfigException.class, () -> Application.parseConfigArgument(new String[]{"--config"}));
    }
}
