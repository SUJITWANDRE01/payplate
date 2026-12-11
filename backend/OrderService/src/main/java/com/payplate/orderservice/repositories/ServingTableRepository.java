package com.payplate.orderservice.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.payplate.orderservice.entities.ServingTable;

import jakarta.persistence.LockModeType;

public interface ServingTableRepository extends JpaRepository<ServingTable, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ServingTable t WHERE t.tableid = :tableid")
    Optional<ServingTable> findByIdForUpdate(@Param("tableid") int tableid);
}
