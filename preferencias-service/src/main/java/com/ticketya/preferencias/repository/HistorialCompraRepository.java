package com.ticketya.preferencias.repository;

import com.ticketya.preferencias.model.HistorialCompra;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface HistorialCompraRepository extends MongoRepository<HistorialCompra, String> {

    List<HistorialCompra> findByClienteId(String clienteId);

    boolean existsByClienteIdAndEventoId(String clienteId, Long eventoId);
}
