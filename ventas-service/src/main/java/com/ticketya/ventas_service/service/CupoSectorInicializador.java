package com.ticketya.ventas_service.service;

import com.ticketya.ventas_service.model.CupoSector;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Crea (una sola vez) la fila de cupo de un sector no numerado.
 *
 * VentasServices la llama ANTES de abrir la transacción de la reserva, así cada pedido usa una sola conexión
 * a la vez (si no, con muchos compradores simultáneos se agota el pool).
 *
 * Usa un EntityManager propio, que se cierra al terminar, por dos motivos:
 *  - Si dos pedidos la quieren crear a la vez, UNIQUE(evento_id, sector_id) deja pasar a uno y el otro recibe
 *    un error. Ese error se descarta acá mismo con un rollback de esta transacción, sin afectar al pedido.
 *  - La fila recién creada NO queda cargada en el EntityManager del request (open-in-view). Si quedara, el
 *    SELECT ... FOR UPDATE posterior devolvería esa copia vieja (ocupados = 0) aunque otro comprador ya la
 *    haya actualizado, y se venderían más lugares que la capacidad.
 */
@Component
@RequiredArgsConstructor
public class CupoSectorInicializador {

    private final EntityManagerFactory entityManagerFactory;

    public void crearSiNoExiste(Long eventoId, Long sectorId, Integer capacidad) {
        EntityManager em = entityManagerFactory.createEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            tx.begin();
            Long existentes = em.createQuery(
                            "SELECT COUNT(c) FROM CupoSector c WHERE c.eventoId = :eventoId AND c.sectorId = :sectorId",
                            Long.class)
                    .setParameter("eventoId", eventoId)
                    .setParameter("sectorId", sectorId)
                    .getSingleResult();
            if (existentes == 0) {
                em.persist(CupoSector.builder()
                        .eventoId(eventoId)
                        .sectorId(sectorId)
                        .capacidad(capacidad)
                        .ocupados(0)
                        .build());
                em.flush();
            }
            tx.commit();
        } catch (PersistenceException otroPedidoLaCreo) {
            // Otro pedido la creó al mismo tiempo: no es un error, la fila ya existe.
            if (tx.isActive()) {
                tx.rollback();
            }
        } finally {
            em.close();
        }
    }
}
