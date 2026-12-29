package com.equilytics.marketdata.jobs;

import com.equilytics.marketdata.service.MarketDataSyncService;
import com.equilytics.stock.entity.Stock;
import com.equilytics.stock.service.StockService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.time.Clock;
import java.util.Set;

@Configuration(proxyBeanMethods=false)
@Profile("!test")
@ConditionalOnProperty(name={"equilytics.engine.enabled","smartapi.enabled"},havingValue="true")
@EnableScheduling
public class EngineConfiguration {
    @Bean MarketDataEngine marketDataEngine(JdbcTemplate jdbc, StockService stocks, MarketDataSyncService sync, Clock clock, com.equilytics.smartapi.http.HistoricalRequestBudget budget,
            @Value("${equilytics.engine.daily-enabled:false}") boolean daily,
            @Value("${equilytics.engine.exchanges:NSE}") Set<Stock.Exchange> exchanges) {
        if (!exchanges.equals(Set.of(Stock.Exchange.NSE))) throw new IllegalArgumentException("Only NSE automation is validated for this release");
        return new MarketDataEngine(jdbc,stocks,sync,clock,daily,exchanges,budget);
    }
    @Bean
    @ConditionalOnProperty(name="equilytics.engine.master-enabled",havingValue="true")
    InstrumentSnapshotRefresh instrumentSnapshotRefresh(JdbcTemplate jdbc,StockService stocks,
            com.equilytics.instrument.StockImporter importer,
            @Value("${equilytics.instrument.scrip-master-path}") String path,
            @Value("${equilytics.engine.master-remote-enabled:false}") boolean remote,
            org.springframework.transaction.PlatformTransactionManager transactionManager) {
        return new InstrumentSnapshotRefresh(jdbc,stocks,importer,java.nio.file.Path.of(path),remote,new org.springframework.transaction.support.TransactionTemplate(transactionManager));
    }
}
