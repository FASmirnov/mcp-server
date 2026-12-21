package com.company.fas.mcp.common.util;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Logback converter used in {@code logback.xml} as {@code %maskedMsg}.
 * Guarantees that registered secrets never appear in log output.
 */
public class MaskingMessageConverter extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return SecretMasker.mask(event.getFormattedMessage());
    }
}
