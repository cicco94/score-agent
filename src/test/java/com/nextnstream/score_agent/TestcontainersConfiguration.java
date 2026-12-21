package com.nextnstream.score_agent;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mongodb.MongoDBAtlasLocalContainer;

/**
 * Containers shared by the integration tests.
 *
 * <p>{@link ServiceConnection} replaces the MongoDB connection configured in {@code application.yaml}
 * with the one of the container, so tests never reach a real cluster.</p>
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /**
     * MongoDB Atlas local: plain MongoDB plus Atlas Search, needed by the vector store.
     *
     * @return the container, started by Spring before the application context
     */
    @Bean
    @ServiceConnection
    MongoDBAtlasLocalContainer mongoDbAtlasLocal() {
        return new MongoDBAtlasLocalContainer("mongodb/mongodb-atlas-local:8.3.11");
    }
}
