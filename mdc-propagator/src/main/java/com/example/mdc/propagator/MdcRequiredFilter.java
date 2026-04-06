package com.example.mdc.propagator;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;

/**
 * Logback filter that suppresses log events without a requestId in MDC.
 * When MDC propagation is disabled, logs from boundedElastic threads
 * will be completely invisible - demonstrating the real impact of lost context.
 */
public class MdcRequiredFilter extends Filter<ILoggingEvent> {

    @Override
    public FilterReply decide(ILoggingEvent event) {
        String requestId = event.getMDCPropertyMap().get(MdcKeys.REQUEST_ID);
        if (requestId == null || requestId.isEmpty()) {
            return FilterReply.DENY;
        }
        return FilterReply.NEUTRAL;
    }
}
