package com.equilytics.smartapi.config;

import com.equilytics.smartapi.auth.SmartApiAuthClient;
import com.equilytics.smartapi.auth.SmartApiCredentials;
import com.equilytics.smartapi.auth.SmartApiSessionManager;
import com.equilytics.smartapi.auth.TotpGenerator;

import com.equilytics.smartapi.http.SmartApiConfig;
import com.equilytics.smartapi.http.SmartApiHttpClient;
import com.equilytics.smartapi.http.RequestThrottle;

import com.equilytics.smartapi.historical.SmartApiHistoricalClient;
import com.equilytics.smartapi.historical.SmartApiCandleProvider;
import com.equilytics.smartapi.quote.SmartApiQuoteClient;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import com.equilytics.marketdata.provider.CandleProvider;
import com.equilytics.marketdata.service.MarketDataService;
import com.equilytics.marketdata.service.MarketDataSyncService;
import com.equilytics.stock.service.StockService;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SmartApiProperties.class)
@ConditionalOnProperty(
        prefix = "smartapi",
        name = "enabled",
        havingValue = "true"
)
public class SmartApiConfiguration {

    // Credentials

    @Bean
    public SmartApiCredentials smartApiCredentials(
            SmartApiProperties properties) {

        return new SmartApiCredentials(
                properties.apiKey(),
                properties.clientCode(),
                properties.pin(),
                properties.totpSecret()
        );
    }

    // Connection configuration

    @Bean
    public SmartApiConfig smartApiConfig(
            SmartApiProperties properties) {

        java.net.URI uri = java.net.URI.create(properties.baseUrl());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !"apiconnect.angelone.in".equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo()!=null || (uri.getPort()!=-1 && uri.getPort()!=443)
                || uri.getQuery()!=null || uri.getFragment()!=null || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("SmartAPI base URL must use the approved HTTPS provider origin");
        }
        return new SmartApiConfig(
                properties.baseUrl(),
                properties.localIp(),
                properties.publicIp(),
                properties.macAddress(),
                properties.timeout()
        );
    }

    // HTTP client

    @Bean
    public SmartApiHttpClient smartApiHttpClient(
            SmartApiConfig config,
            SmartApiCredentials credentials) {

        return new SmartApiHttpClient(
                config,
                credentials.apiKey()
        );
    }

    // Authentication

    @Bean
    public TotpGenerator totpGenerator(Clock clock) {

        return new TotpGenerator(clock);
    }

    @Bean
    public SmartApiAuthClient smartApiAuthClient(
            SmartApiHttpClient httpClient,
            SmartApiCredentials credentials,
            TotpGenerator totpGenerator,
            Clock clock) {

        return new SmartApiAuthClient(
                httpClient,
                credentials,
                totpGenerator,
                clock
        );
    }

    @Bean
    public SmartApiSessionManager smartApiSessionManager(
            SmartApiAuthClient authClient,
            Clock clock) {

        return new SmartApiSessionManager(
                authClient::login,
                clock
        );
    }

    // Historical market data

    @Bean
    public SmartApiHistoricalClient smartApiHistoricalClient(
            SmartApiHttpClient httpClient,
            SmartApiSessionManager sessionManager) {

        return new SmartApiHistoricalClient(
                httpClient,
                sessionManager
        );
    }

    // Real-time quotes

    @Bean
    public SmartApiQuoteClient smartApiQuoteClient(
            SmartApiHttpClient httpClient,
            SmartApiSessionManager sessionManager) {

        return new SmartApiQuoteClient(
                httpClient,
                sessionManager
        );
    }

    // Historical request rate limiting

    @Bean
    public com.equilytics.smartapi.http.HistoricalRequestBudget historicalRequestBudget(
            org.springframework.jdbc.core.JdbcTemplate jdbc, Clock clock,
            @org.springframework.beans.factory.annotation.Value("${equilytics.engine.history-request-budget:100}") int max,
            @org.springframework.beans.factory.annotation.Value("${equilytics.engine.enabled:false}") boolean enabled) {
        return new com.equilytics.smartapi.http.HistoricalRequestBudget(jdbc,clock,max,enabled);
    }

    @Bean
    public RequestThrottle requestThrottle(com.equilytics.smartapi.http.HistoricalRequestBudget budget) {
        return new RequestThrottle(Duration.ofMillis(1500),budget::reserve);
    }

    // Candle provider

    @Bean
    public SmartApiCandleProvider smartApiCandleProvider(
            SmartApiHistoricalClient historicalClient,
            RequestThrottle throttle) {

        return new SmartApiCandleProvider(
                historicalClient,
                throttle,
                List.of(
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(4)
                )
        );
    }

    @Bean
    public MarketDataSyncService marketDataSyncService(
            StockService stockService,
            MarketDataService marketDataService,
            CandleProvider candleProvider,
            Clock clock,
            org.springframework.beans.factory.ObjectProvider<com.equilytics.marketdata.jobs.InstrumentIdentityGuard> identityGuard) {

        return new MarketDataSyncService(
                stockService,
                marketDataService,
                candleProvider,
                clock,
                stock -> identityGuard.ifAvailable(guard -> guard.requireVerified(stock))
        );
    }
}