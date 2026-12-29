package com.equilytics.account;

import com.equilytics.strategy.StrategyService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/me/strategies")
class StrategyController {
    private final StrategyService service;
    private final boolean shared;
    StrategyController(StrategyService service,@Value("${equilytics.accounts.shared-market-data:false}") boolean shared){
        this.service=service;this.shared=shared;
    }
    private long owner(AccountPrincipal p){
        if(p==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Authentication required");
        if(!p.admin()&&!shared)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Shared market data disabled");
        return p.id();
    }
    record Monitor(Boolean enabled){}
    @GetMapping List<StrategyService.Saved> list(@AuthenticationPrincipal AccountPrincipal p){return service.list(owner(p));}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) StrategyService.Saved create(@AuthenticationPrincipal AccountPrincipal p,@RequestBody StrategyService.Draft body){return service.create(owner(p),body);}
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id){service.delete(owner(p),id);}
    @PutMapping("/{id}/monitor") StrategyService.Saved monitor(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@RequestBody Monitor body){
        if(body.enabled()==null)throw new IllegalArgumentException("Enabled required");
        return service.monitor(owner(p),id,body.enabled());
    }
    @GetMapping("/{id}/backtest") StrategyService.Backtest backtest(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@RequestParam(defaultValue="250") int limit){return service.backtest(owner(p),id,limit);}
    @PostMapping("/{id}/evaluate") StrategyService.Evaluation evaluate(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id){return service.evaluate(owner(p),id);}
    @GetMapping("/events") List<StrategyService.Event> events(@AuthenticationPrincipal AccountPrincipal p){return service.events(owner(p));}
}
