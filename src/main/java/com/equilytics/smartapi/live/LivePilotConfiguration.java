package com.equilytics.smartapi.live;

import com.equilytics.marketdata.jobs.InstrumentIdentityGuard;
import com.equilytics.smartapi.auth.*;
import com.equilytics.stock.service.StockService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;

@Configuration(proxyBeanMethods=false)
@Profile("!test")
@ConditionalOnProperty(name={"smartapi.enabled","equilytics.live.enabled"},havingValue="true")
class LivePilotConfiguration {
    @Bean(initMethod="start",destroyMethod="close") SmartApiLivePilot pilot(StockService stocks,InstrumentIdentityGuard guard,JdbcTemplate jdbc,
            SmartApiCredentials credentials,SmartApiSessionManager sessions,Clock clock,
            @Value("${equilytics.live.stock-id:0}") long id,@Value("${equilytics.live.session-date:}") String date){
        return new SmartApiLivePilot(stocks,guard,jdbc,credentials,sessions,clock,id,LocalDate.parse(date));
    }
}
