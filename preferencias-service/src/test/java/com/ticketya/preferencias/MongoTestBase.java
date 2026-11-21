package com.ticketya.preferencias;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Las pruebas usan un MongoDB real que Testcontainers levanta en Docker (no una base en memoria).
 * Si Docker no está corriendo, las pruebas se saltean en lugar de fallar.
 */
@Testcontainers(disabledWithoutDocker = true)
public abstract class MongoTestBase {

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");
}
