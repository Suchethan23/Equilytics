package com.equilytics.account;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api")
class AccountController {
    private final AccountService accounts; private final WorkspaceService workspace;
    private final boolean shared, registration;
    AccountController(AccountService accounts,WorkspaceService workspace,
            @Value("${equilytics.accounts.shared-market-data:false}") boolean shared,
            @Value("${equilytics.accounts.registration-enabled:false}") boolean registration) {
        this.accounts=accounts;this.workspace=workspace;this.shared=shared;this.registration=registration;
    }
    record Session(AccountService.Profile user,boolean registrationEnabled,boolean marketAccess) {}
    record Csrf(String headerName,String token) {}
    record NewAccount(String email,String displayName,String password) { @Override public String toString(){return "NewAccount[redacted]";} }
    record Name(String name) {}
    record PasswordChange(String currentPassword,String newPassword) { @Override public String toString(){return "PasswordChange[redacted]";} }
    record Enabled(Boolean enabled) {}
    @GetMapping("/auth/csrf") Csrf csrf(CsrfToken token){return new Csrf(token.getHeaderName(),token.getToken());}
    @GetMapping("/auth/session") Session session(@AuthenticationPrincipal AccountPrincipal p){return new Session(p==null?null:accounts.profile(p.id()),registration,p!=null&&(p.admin()||shared));}
    @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED) AccountService.Profile register(@RequestBody NewAccount body){
        if(!registration) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Registration disabled");
        return accounts.createUser(null,body.email(),body.displayName(),body.password());
    }
    @PutMapping("/me/profile") AccountService.Profile rename(@AuthenticationPrincipal AccountPrincipal p,@RequestBody Name body){return accounts.rename(p.id(),body.name());}
    @PostMapping("/me/password") @ResponseStatus(HttpStatus.NO_CONTENT) void password(@AuthenticationPrincipal AccountPrincipal p,@RequestBody PasswordChange body,HttpServletRequest req){
        accounts.changePassword(p,body.currentPassword(),body.newPassword());SecurityContextHolder.clearContext();var session=req.getSession(false);if(session!=null)session.invalidate();
    }
    @GetMapping("/admin/users") List<AccountService.Profile> users(@RequestParam(defaultValue="0") long after){return accounts.profiles(Math.max(0,after));}
    @PostMapping("/admin/users") @ResponseStatus(HttpStatus.CREATED) AccountService.Profile create(@AuthenticationPrincipal AccountPrincipal p,@RequestBody NewAccount body){return accounts.createUser(p.id(),body.email(),body.displayName(),body.password());}
    @PatchMapping("/admin/users/{id}/enabled") AccountService.Profile enabled(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@RequestBody Enabled body){if(body.enabled()==null)throw new IllegalArgumentException("Enabled status required");return accounts.setEnabled(p.id(),id,body.enabled());}
    @GetMapping("/me/watchlists") List<WorkspaceService.Watchlist> lists(@AuthenticationPrincipal AccountPrincipal p){return workspace.lists(p.id());}
    @PostMapping("/me/watchlists") @ResponseStatus(HttpStatus.CREATED) WorkspaceService.Watchlist createList(@AuthenticationPrincipal AccountPrincipal p,@RequestBody Name body){return workspace.create(p.id(),body.name());}
    @PutMapping("/me/watchlists/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void renameList(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@RequestBody Name body){workspace.rename(p.id(),id,body.name());}
    @DeleteMapping("/me/watchlists/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void deleteList(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id){workspace.delete(p.id(),id);}
    @PutMapping("/me/watchlists/{id}/stocks/{stock}") @ResponseStatus(HttpStatus.NO_CONTENT) void add(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@PathVariable long stock){if(!p.admin()&&!shared)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Shared market data disabled");workspace.add(p.id(),id,stock);}
    @DeleteMapping("/me/watchlists/{id}/stocks/{stock}") @ResponseStatus(HttpStatus.NO_CONTENT) void remove(@AuthenticationPrincipal AccountPrincipal p,@PathVariable long id,@PathVariable long stock){workspace.remove(p.id(),id,stock);}
    @GetMapping("/me/preferences") WorkspaceService.Preferences preferences(@AuthenticationPrincipal AccountPrincipal p){return workspace.preferences(p.id());}
    @PutMapping("/me/preferences") WorkspaceService.Preferences save(@AuthenticationPrincipal AccountPrincipal p,@RequestBody WorkspaceService.Preferences body){return workspace.save(p.id(),body);}
}
