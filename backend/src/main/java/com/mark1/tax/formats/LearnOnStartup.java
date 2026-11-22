package com.mark1.tax.formats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Each time the backend starts, Case 3 uploads since the last start are checked for layouts to learn. */
@Component
class LearnOnStartup {

    private static final Logger log = LoggerFactory.getLogger(LearnOnStartup.class);

    private final Form16Formats formats;

    LearnOnStartup(Form16Formats formats) {
        this.formats = formats;
    }

    @EventListener(ApplicationReadyEvent.class)
    void learn() {
        try {
            formats.learn();
        } catch (RuntimeException exception) {
            log.warn("Could not learn Form 16 formats at startup: {}", exception.getMessage());
        }
    }
}
