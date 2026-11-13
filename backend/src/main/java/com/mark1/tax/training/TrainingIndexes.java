package com.mark1.tax.training;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.stereotype.Component;

/**
 * Creates the {@link Form16Training} indexes (unique user and year, TTL on expiresAt) without
 * Spring's startup-time index creation, which stops the app from starting while MongoDB is down.
 */
@Component
class TrainingIndexes {

    private static final Logger log = LoggerFactory.getLogger(TrainingIndexes.class);

    private final MongoTemplate mongo;
    private final MongoMappingContext mapping;
    private volatile boolean created;

    TrainingIndexes(MongoTemplate mongo, MongoMappingContext mapping) {
        this.mongo = mongo;
        this.mapping = mapping;
    }

    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        ensure();
    }

    /** Returns false if MongoDB could not be reached; the next call tries again. */
    boolean ensure() {
        if (created) {
            return true;
        }
        try {
            IndexOperations indexes = mongo.indexOps(Form16Training.class);
            new MongoPersistentEntityIndexResolver(mapping).resolveIndexFor(Form16Training.class)
                    .forEach(indexes::createIndex);
            created = true;
        } catch (DataAccessException exception) {
            log.warn("MongoDB is unavailable, so Form 16 training copies cannot be stored yet: {}", exception.getMessage());
        }
        return created;
    }
}
