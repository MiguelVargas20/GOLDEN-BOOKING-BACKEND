package com.sena.goldenbooking.auditoria;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AuditoriaRepository extends MongoRepository<RegistroAuditoria, String> {
}
