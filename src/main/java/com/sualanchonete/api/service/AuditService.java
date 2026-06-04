package com.sualanchonete.api.service;

import com.sualanchonete.api.domain.AuditLog;
import com.sualanchonete.api.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repository;
    private final TransactionTemplate transactionTemplate;

    public AuditService(AuditLogRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void log(String action, String entityName, Object entityId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                AuditLog auditLog = new AuditLog();
                auditLog.setActor(actor());
                auditLog.setAction(action);
                auditLog.setEntityName(entityName);
                auditLog.setEntityId(entityId == null ? null : String.valueOf(entityId));
                repository.saveAndFlush(auditLog);
            });
        } catch (RuntimeException ex) {
            log.warn("Falha ao gravar auditoria {} {} {}. A operacao principal foi mantida.",
                    action, entityName, entityId, ex);
        }
    }

    private String actor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? "system" : auth.getName();
    }
}
