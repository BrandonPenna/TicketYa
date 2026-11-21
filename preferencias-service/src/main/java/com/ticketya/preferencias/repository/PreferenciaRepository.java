package com.ticketya.preferencias.repository;

import com.ticketya.preferencias.model.Preferencia;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PreferenciaRepository extends MongoRepository<Preferencia, String> {
}
