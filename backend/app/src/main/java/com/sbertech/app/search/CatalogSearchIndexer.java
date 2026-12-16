package com.sbertech.app.search;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

@Slf4j
@Component
@EnableScheduling
class CatalogSearchIndexer {
    private final ElasticsearchCatalogIndex index;
    private final CatalogSearchRepository repository;
    private final TransactionTemplate transactions;
    private boolean available = true;

    CatalogSearchIndexer(ElasticsearchCatalogIndex index, CatalogSearchRepository repository,
                         PlatformTransactionManager transactionManager) {
        this.index = index;
        this.repository = repository;
        transactions = new TransactionTemplate(transactionManager);
        transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Bean
    static ThreadPoolTaskScheduler catalogSearchScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("catalog-search-");
        return scheduler;
    }

    @Scheduled(fixedDelayString = "${search.index-delay-ms:2000}", scheduler = "catalogSearchScheduler")
    void sync() {
        try {
            transactions.executeWithoutResult(status -> syncBatch());
            if (!available) {
                log.info("Catalog search indexing has resumed");
                available = true;
            }
        } catch (RestClientException ex) {
            if (available) {
                log.warn("Catalog search indexing will retry: {}", ex.getMessage());
                available = false;
            }
        }
    }

    private void syncBatch() {
        if (!repository.tryLockIndexer()) {
            return;
        }
        String uuid = index.uuid();
        if (uuid == null) {
            index.create();
            uuid = index.uuid();
            if (uuid == null) {
                throw new RestClientException("Elasticsearch index is not available after creation");
            }
        }
        repository.seedCatalog(uuid);

        var keys = repository.lockBatch();
        if (!keys.isEmpty()) {
            var changes = repository.readChanges(keys);
            index.apply(changes);
            repository.acknowledge(changes);
        }

        if (!repository.hasPendingChanges() && !index.isReady()) {
            index.publish();
        }
    }
}
